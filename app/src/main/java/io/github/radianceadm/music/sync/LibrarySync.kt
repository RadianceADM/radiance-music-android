package io.github.radianceadm.music.sync

import io.github.radianceadm.music.data.Library
import io.github.radianceadm.music.data.Playlists
import io.github.radianceadm.music.feedback.Api
import io.github.radianceadm.music.feedback.Refused
import io.github.radianceadm.music.model.Track
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * One go at making this phone's lists and the account's the same: what changed there comes in, then what changed
 * here goes up. Nothing is ever taken out because it's missing: only an unlike or a delete, with its time, does
 * that. Stopped anywhere, the next go carries on: each change stays "not sent" until the account answers for it.
 */
class LibrarySync(
    private val library: Library,
    private val playlists: Playlists,
    private val api: Api,
    private val details: (Track) -> JSONObject = { Details.of(it) },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val memory = library.memory

    /** How it went: what changed here, how many changes the account wouldn't take ([left]), and [problem], in plain words. */
    class Done(val added: List<Track>, val removed: List<Track>, val linked: List<Track>, val left: Int, val problem: String?)

    /** Changes the account wouldn't take, by what they were: not sent again until they change (or [forgive]). */
    private val refused = HashSet<String>()

    fun forgive() = refused.clear()

    /** The account [digest] is who's signed in now: another one than before starts over, with this phone's lists added to theirs (the clock is the same one: what was put right stays). */
    fun account(digest: String) {
        if (memory.account == digest) return
        val other = memory.account != null
        memory.rev = 0
        memory.syncedAt = 0
        library.resend(other)
        playlists.resend(other)
        forgive()
        memory.account = digest
    }

    /** One go (worker thread). Throws what stopped it: no connection, signed out ([Refused.SignedOut])… */
    fun run(token: String): Done {
        val added = LinkedHashMap<String, Track>()
        val removed = LinkedHashMap<String, Track>()
        val linked = mutableListOf<Track>()
        fun came(c: Library.Came) {
            c.added.forEach { added[it.key] = it; removed.remove(it.key) }
            c.removed.forEach { removed[it.key] = it; added.remove(it.key) }
            linked += c.linked
        }
        pull(token, ::came)
        val (left, problem) = push(token, ::came)
        return Done(added.values.toList(), removed.values.toList(), linked, left, problem)
    }

    private fun pull(token: String, came: (Library.Came) -> Unit) {
        var first = api.library(token, memory.rev, null)
        first.atMs?.let(::learn)
        if (first.rev < memory.rev) {
            // the account knows less than it told us before (removed and made again, or put back from a backup): all of it, both ways
            library.resend(other = false)
            playlists.resend(other = false)
            memory.rev = 0
            first = api.library(token, 0, null)
        }
        var p = first
        while (true) {
            take(p, came)
            p = api.library(token, memory.rev, p.next ?: break)
        }
        memory.rev = first.rev // only now: stopped halfway, the same pages come again
    }

    private fun take(p: Api.Page, came: (Library.Came) -> Unit) {
        val likes = p.body.rows("likes", LikeRow::from)
        if (likes.isNotEmpty()) came(library.apply(likes))
        playlists.apply(p.body.rows("playlists", PlaylistRow::from))
    }

    /** The account's clock, from its answer: this phone's own may be off, and the later change wins. */
    private fun learn(atMs: Long) {
        val by = (atMs + 500 - clock()).let { if (abs(it) <= CLOSE_MS) 0 else it } // (its time comes in whole seconds)
        val first = memory.offset == null
        memory.offset = by
        if (first && by != 0L) {
            library.shift(by)
            playlists.shift(by)
        }
    }

    private fun push(token: String, came: (Library.Came) -> Unit): Pair<Int, String?> {
        var problem: String? = null
        var left = 0
        val likes = library.unsent(details).filter { id(it) !in refused || run { left++; false } }
        for (some in parts(likes, MOST_LIKES) { it.toJson() }) {
            val r = send(token, some, "likes", { it.toJson() }, ::id) { sent, body -> came(library.apply(body.rows("likes", LikeRow::from), sent)) }
            left += r.first
            r.second?.let { problem = it }
        }
        val lists = playlists.unsent().filter { id(it) !in refused || run { left++; false } }
        val (fits, long) = lists.partition { bytes(it.toJson()) <= MOST_BYTES }
        long.forEach {
            refused += id(it)
            left++
            problem = "“${it.name}” is too long to keep on your account. It stays on this phone."
        }
        for (some in parts(fits, MOST_PLAYLISTS) { it.toJson() }) {
            val r = send(token, some, "playlists", { it.toJson() }, ::id) { sent, body -> playlists.apply(body.rows("playlists", PlaylistRow::from), sent) }
            left += r.first
            r.second?.let { problem = it }
        }
        return left to problem
    }

    /**
     * Sends [rows] ([kind]: "likes" or "playlists"); [kept] gets the answer. One row the account won't take (422)
     * doesn't hold up the others: it's left out and the rest go again. How many were left out, and why.
     */
    private fun <T> send(token: String, rows: List<T>, kind: String, json: (T) -> JSONObject, id: (T) -> String, kept: (List<T>, JSONObject) -> Unit): Pair<Int, String?> {
        if (rows.isEmpty()) return 0 to null
        val body = JSONObject().put("likes", JSONArray()).put("playlists", JSONArray()).put(kind, JSONArray(rows.map(json)))
        return try {
            kept(rows, api.putLibrary(token, body))
            0 to null
        } catch (e: Refused.TooBig) {
            rows.size to e.words // (not marked: there's room again once some are taken out)
        } catch (e: Refused.Check) {
            // which ones: "likes.12.key"
            val bad = e.errors.keys.mapNotNull { k -> k.split('.').takeIf { it.size > 1 && it[0] == kind }?.get(1)?.toIntOrNull() }.filter { it in rows.indices }.toSet()
            when {
                bad.isNotEmpty() -> {
                    bad.forEach { refused += id(rows[it]) }
                    val rest = send(token, rows.filterIndexed { i, _ -> i !in bad }, kind, json, id, kept)
                    bad.size + rest.first to rest.second
                }
                rows.size == 1 -> {
                    refused += id(rows[0])
                    1 to null
                }
                // it didn't say which: each half on its own
                else -> {
                    val a = send(token, rows.take(rows.size / 2), kind, json, id, kept)
                    val b = send(token, rows.drop(rows.size / 2), kind, json, id, kept)
                    a.first + b.first to (b.second ?: a.second)
                }
            }
        }
    }

    private fun id(r: LikeRow) = "${r.key}@${r.times}"
    private fun id(r: PlaylistRow) = "${r.uid}@${r.times}"

    internal companion object {
        const val MOST_LIKES = 500
        const val MOST_PLAYLISTS = 20
        /** The account takes 1 MB a request; a little room for what's around the rows. */
        const val MOST_BYTES = 1_000_000
        /** A clock this close is right enough. */
        const val CLOSE_MS = 2_000L

        fun bytes(o: JSONObject) = o.toString().toByteArray().size + 1

        /** [rows] in requests of at most [most] rows and [bytes] bytes. */
        fun <T> parts(rows: List<T>, most: Int, bytes: Int = MOST_BYTES, json: (T) -> JSONObject): List<List<T>> {
            val out = mutableListOf<List<T>>()
            var now = mutableListOf<T>()
            var size = 0
            for (r in rows) {
                val n = bytes(json(r))
                if (now.isNotEmpty() && (now.size >= most || size + n > bytes)) {
                    out += now
                    now = mutableListOf()
                    size = 0
                }
                now += r
                size += n
            }
            if (now.isNotEmpty()) out += now
            return out
        }

        fun <T : Any> JSONObject.rows(kind: String, from: (JSONObject) -> T?): List<T> {
            val a = optJSONArray(kind) ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let(from) }
        }
    }
}
