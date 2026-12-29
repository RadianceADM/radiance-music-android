package io.github.radianceadm.music.data

import android.content.Context
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.model.fold
import io.github.radianceadm.music.sync.Details
import io.github.radianceadm.music.sync.LikeRow
import io.github.radianceadm.music.sync.Memory
import io.github.radianceadm.music.sync.Times
import io.github.radianceadm.music.sync.moved
import io.github.radianceadm.music.sync.text
import io.github.radianceadm.music.sync.time
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What's yours on this phone: Liked Songs (always A to Z), the songs played
 * (newest first) and where you left off. Kept as small JSON files in the
 * app's own folder; the songs themselves are in Music/Radiance Music.
 *
 * Each like and unlike keeps its time and whether your account has it yet, so
 * the list can follow you to your other devices (sync/Sync.kt).
 */
class Library(context: Context) {
    private val dir = context.filesDir
    /** What syncing remembers (the account's clock; whether there's an account at all). */
    val memory = Memory(context)

    /**
     * A liked song's place in time. [sent]: the account has it as it is here. [away]: it came from another device
     * and isn't saved here yet (it's downloaded on Wi-Fi). [guess]: brought back from a saved file by a search for
     * its name (that file's name), so the account's own copy of the song takes its place.
     */
    private data class Mark(val times: Times, val sent: Boolean = false, val away: Boolean = false, val guess: String? = null)

    /** An unliked song the account must hear about, or did ([details]: kept until it's sent). */
    private class Gone(val times: Times, val details: JSONObject?, val sent: Boolean)

    private val marks = HashMap<String, Mark>()
    private val gone = HashMap<String, Gone>()

    private val _liked = MutableStateFlow(loadLiked())
    val liked: StateFlow<List<Track>> = _liked

    /** Something here changed that the account should hear about. */
    @Volatile var changed: () -> Unit = {}

    private val _history = MutableStateFlow(load("history.json"))
    val history: StateFlow<List<Track>> = _history

    fun isLiked(key: String) = _liked.value.any { it.key == key }

    /**
     * Saved songs you unliked (their files, which stay in Music/Radiance Music): the
     * songs saved on the phone come back by themselves (Found), but not these.
     */
    private var unliked: Set<String> = runCatching {
        val a = JSONArray(File(dir, "unliked.json").readText())
        (0 until a.length()).map { a.getString(it) }.toSet()
    }.getOrDefault(emptySet())

    fun unlikedFiles(): Set<String> = unliked

    /**
     * Likes [t], now. [at] (its saved file's date): a song coming back by itself, liked back then; one unliked since
     * then, here or on another device, stays out. [guess]: see [Mark]. Whether it's in Liked Songs now.
     */
    @Synchronized
    fun like(t: Track, at: Long? = null, guess: String? = null): Boolean {
        if (isLiked(t.key)) return true
        val before = gone[t.key]
        val last = before?.times?.let { maxOf(it.at, it.gone ?: 0) } ?: 0
        if (at != null && before != null && at <= last) {
            t.file?.let { f -> keepUnliked(unliked + f) }
            return false
        }
        marks[t.key] = Mark(Times(at ?: maxOf(memory.now(), last + 1), before?.times?.gone), guess = guess)
        _liked.value = (_liked.value + t).sortedWith(byTitle)
        saveLiked()
        if (gone.remove(t.key) != null) saveGone()
        t.file?.let { f -> if (f in unliked) keepUnliked(unliked - f) }
        changed()
        return true
    }

    @Synchronized
    fun unlike(t: Track) {
        val had = _liked.value.firstOrNull { it.key == t.key } ?: return
        val times = marks.remove(t.key)?.times ?: Times(0)
        // no account yet: nobody to tell (and signing in later adds the lists together)
        if (memory.account != null) {
            gone[t.key] = Gone(times.copy(gone = maxOf(memory.now(), times.at + 1, (times.gone ?: 0) + 1)), Details.of(had), sent = false)
            saveGone() // first: stopped between the two files, the later time still says it's out
        }
        _liked.value = _liked.value.filterNot { it.key == t.key }
        saveLiked()
        had.file?.let { f -> keepUnliked(unliked + f) }
        changed()
    }

    private fun keepUnliked(files: Set<String>) {
        if (files == unliked) return
        unliked = files
        write("unliked.json", JSONArray(files.toList()))
    }

    /**
     * A liked song again, now with its saved copy, or its genres and album (Genres): what one side found isn't lost to
     * the other (a save finishing while its genres come keeps them, and the other way round), and a copy that came
     * without a cover's address keeps the one it had (android#41: an import from the computer blanked them).
     */
    @Synchronized
    fun update(t: Track) {
        if (!isLiked(t.key)) return
        _liked.value = _liked.value.map { if (it.key == t.key) t.copy(genres = t.genres ?: it.genres, album = t.album.ifEmpty { it.album }, art = t.art.ifEmpty { it.art }, file = t.file ?: it.file, server = t.server ?: it.server) else it }
        saveLiked()
    }

    /** The songs liked last, the newest first. */
    @Synchronized
    fun newest(n: Int): List<Track> = _liked.value.sortedByDescending { marks[it.key]?.times?.at ?: 0 }.take(n)

    /** It came from another device and isn't saved here yet: it's downloaded on Wi-Fi. */
    @Synchronized
    fun isAway(key: String): Boolean = marks[key]?.away == true

    // ---- with your account (sync/LibrarySync.kt) ----

    /** What the account's changes did here: songs that came in, that went, and those given a file saved here before. */
    class Came(val added: List<Track>, val removed: List<Track>, val linked: List<Track>)

    /** The likes from before times were kept: is there any without one? */
    @Synchronized
    fun undated(): Boolean = marks.values.any { it.times.at == 0L }

    /**
     * Gives the likes from before times were kept one: its saved file's date ([saved], from Found.dates); without a
     * file, just before all the others, in the order they show.
     */
    @Synchronized
    fun date(saved: Map<String, Long>) {
        val old = _liked.value.filter { marks[it.key]?.times?.at == 0L }
        if (old.isEmpty()) return
        val now = memory.now()
        val known = old.mapNotNull { t -> t.file?.let { saved[it] ?: saved[it.substringAfterLast('/')] }?.takeIf { it in 1..now }?.let { t.key to it } }.toMap()
        var before = (marks.values.map { it.times.at }.filter { it > 0 } + known.values).minOrNull() ?: now
        for (t in old) {
            val m = marks.getValue(t.key)
            marks[t.key] = m.copy(times = m.times.copy(at = known[t.key] ?: (--before).coerceAtLeast(1)))
        }
        saveLiked()
    }

    /** The changes the account doesn't have yet. */
    @Synchronized
    fun unsent(details: (Track) -> JSONObject = { Details.of(it) }): List<LikeRow> =
        _liked.value.mapNotNull { t -> marks[t.key]?.takeIf { !it.sent && it.times.at > 0 }?.let { LikeRow(t.key, details(t), it.times) } } +
            gone.mapNotNull { (k, g) -> g.details?.takeIf { !g.sent }?.let { LikeRow(k, it, g.times) } }

    /** The account's clock heard for the first time, [by] ms off this phone's: the changes made before that are put right. */
    @Synchronized
    fun shift(by: Long) {
        marks.entries.forEach { e -> if (!e.value.sent && e.value.times.at > 0) e.setValue(e.value.copy(times = e.value.times.moved(by))) }
        gone.entries.forEach { e -> if (!e.value.sent) e.setValue(Gone(e.value.times.moved(by), e.value.details, false)) }
        saveLiked()
        saveGone()
    }

    /** Everything goes to the account again ([other]: another person's account, which mustn't hear what was unliked before it). */
    @Synchronized
    fun resend(other: Boolean) {
        marks.entries.forEach { it.setValue(it.value.copy(sent = false)) }
        if (other) gone.clear()
        saveLiked()
        saveGone()
    }

    /**
     * The account's [rows], put in: for each song the later change wins. [sent]: these are the answer to rows just
     * sent, so a song not changed here since then is as the account says.
     */
    @Synchronized
    fun apply(rows: List<LikeRow>, sent: List<LikeRow> = emptyList()): Came {
        val asked = sent.associate { it.key to it.times }
        val list = LinkedHashMap<String, Track>()
        _liked.value.forEach { list[it.key] = it }
        val added = LinkedHashMap<String, Track>()
        val removed = mutableListOf<Track>()
        val linked = mutableListOf<Track>()
        val guesses = marks.filterValues { it.guess != null && !it.sent }.map { (k, m) -> m.guess!!.lowercase() to k }.toMap(HashMap())
        var files = unliked
        var goneToo = false
        for (r in rows) {
            val theirs = Track.fromJson(r.track)?.takeIf { it.key == r.key }
            val mine = list[r.key]
            val was = marks[r.key]?.times ?: gone[r.key]?.times
            val settled = was != null && was == asked[r.key]
            val times = if (was == null || settled) r.times else was.with(r.times)
            val done = settled || times == r.times
            if (!times.isIn) {
                if (mine != null) {
                    removed += mine
                    mine.file?.let { files = files + it }
                    list.remove(r.key)
                    marks.remove(r.key)
                }
                gone[r.key] = Gone(times, if (done) null else gone[r.key]?.details ?: r.track, done)
                goneToo = true
                continue
            }
            if (theirs == null && mine == null) continue // from a source this version doesn't know
            if (gone.remove(r.key) != null) goneToo = true
            if (mine != null) {
                if (theirs != null && was != null && r.times.at > was.at) list[r.key] = theirs.copy(
                    file = mine.file, genres = theirs.genres ?: mine.genres, album = theirs.album.ifEmpty { mine.album }, art = theirs.art.ifEmpty { mine.art },
                )
                marks[r.key] = marks.getValue(r.key).copy(times = times, sent = done, guess = null)
                continue
            }
            var t = theirs!!.copy(file = null)
            // the same song brought back here from its saved file, perhaps under another address: this one, with that file
            val twin = guesses.remove(Saver.name(t).lowercase())?.takeIf { it != r.key }
            twin?.let { list.remove(it) }?.let { old ->
                marks.remove(old.key)
                added.remove(old.key)
                t = t.copy(file = old.file, genres = t.genres ?: old.genres)
                linked += t
            }
            list[r.key] = t
            marks[r.key] = Mark(times, sent = done, away = t.file == null)
            added[r.key] = t
        }
        keepUnliked(files)
        if (goneToo) saveGone()
        _liked.value = list.values.sortedWith(byTitle)
        saveLiked()
        return Came(added.values.toList(), removed, linked)
    }

    private fun loadLiked(): List<Track> {
        read("gone.json").forEach { o ->
            val key = o.text("key") ?: return@forEach
            gone[key] = Gone(Times(o.optLong("liked_at_ms"), o.time("gone_at_ms")), o.optJSONObject("track"), o.optBoolean("sent"))
        }
        val out = LinkedHashMap<String, Track>()
        for (o in read("liked.json")) {
            val t = Track.fromJson(o) ?: continue
            val times = Times(o.optLong("liked_at_ms"), o.time("gone_at_ms"))
            // in both files (stopped between the two): the later change
            val g = gone[t.key]
            if (g != null && (g.times.gone ?: 0) >= times.at) continue
            gone.remove(t.key)
            out[t.key] = t
            marks[t.key] = Mark(times, o.optBoolean("sent"), o.optBoolean("away"), o.text("guess"))
        }
        return out.values.sortedWith(byTitle)
    }

    private fun saveLiked() = write("liked.json", JSONArray(_liked.value.map { t ->
        val m = marks[t.key]
        t.toJson().apply {
            if (m == null) return@apply
            put("liked_at_ms", m.times.at).put("gone_at_ms", m.times.gone ?: JSONObject.NULL).put("sent", m.sent)
            if (m.away && t.file == null) put("away", true)
            m.guess?.let { put("guess", it) }
        }
    }))

    private fun saveGone() = write("gone.json", JSONArray(gone.map { (k, g) ->
        JSONObject().put("key", k).put("track", g.details ?: JSONObject.NULL).put("liked_at_ms", g.times.at).put("gone_at_ms", g.times.gone ?: JSONObject.NULL).put("sent", g.sent)
    }))

    /** The liked copy of a song when there is one (it has the saved file). */
    fun best(t: Track): Track = _liked.value.firstOrNull { it.key == t.key } ?: t

    fun played(t: Track) {
        val before = _history.value
        if (before.firstOrNull()?.key == t.key) return
        _history.value = (listOf(t) + before).take(300)
        save("history.json", _history.value)
    }

    /** The queue, the song playing and where in it: kept when the app closes. */
    fun saveSession(queue: List<Track>, index: Int, positionMs: Long) {
        val o = JSONObject().put("queue", JSONArray(queue.map { it.toJson() })).put("index", index).put("position", positionMs)
        runCatching { File(dir, "session.json").writeText(o.toString()) }
    }

    fun session(): Triple<List<Track>, Int, Long>? = runCatching {
        val o = JSONObject(File(dir, "session.json").readText())
        val q = o.getJSONArray("queue")
        val tracks = (0 until q.length()).mapNotNull { Track.fromJson(q.getJSONObject(it)) }.map { best(it) }
        Triple(tracks, o.optInt("index"), o.optLong("position"))
    }.getOrNull()?.takeIf { it.first.isNotEmpty() }

    private fun load(name: String): List<Track> = read(name).mapNotNull { Track.fromJson(it) }

    private fun save(name: String, tracks: List<Track>) = write(name, JSONArray(tracks.map { it.toJson() }))

    private fun read(name: String): List<JSONObject> = runCatching {
        val a = JSONArray(File(dir, name).readText())
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }.getOrDefault(emptyList())

    /** Written beside, then put in its place: never half a file. */
    private fun write(name: String, a: JSONArray) {
        runCatching {
            val f = File(dir, "$name.new")
            f.writeText(a.toString())
            f.renameTo(File(dir, name))
        }.onFailure { android.util.Log.w("radiance-library", "couldn't keep $name", it) }
    }

    companion object {
        /** A to Z as filed: accents, case and leading quotes or symbols aside; letters first. */
        val byTitle: Comparator<Track> = compareBy({ fileKey(it.title).first }, { fileKey(it.title).second })

        fun fileKey(title: String): Pair<Int, String> {
            val key = fold(title).lowercase().trimStart { !it.isLetterOrDigit() }
            return (if (key.firstOrNull()?.let { it in 'a'..'z' } == true) 0 else 1) to key
        }
    }
}
