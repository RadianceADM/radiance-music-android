package io.github.radianceadm.music.data

import android.content.Context
import android.util.Log
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.sync.Details
import io.github.radianceadm.music.sync.Memory
import io.github.radianceadm.music.sync.PlaylistRow
import io.github.radianceadm.music.sync.PlaylistSong
import io.github.radianceadm.music.sync.Times
import io.github.radianceadm.music.sync.moved
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Your playlists (playlists.json in the app's own folder), as the computer app has them: made, renamed, deleted,
 * songs added, taken out and put in order. Each keeps the time it last changed and whether your account has it yet;
 * its name and songs are one value, so of two edits the later one stays (sync/LibrarySync.kt).
 */
class Playlists(context: Context, private val memory: Memory, private val details: (Track) -> JSONObject = { Details.of(it) }) {
    private val dir = context.filesDir

    private class Kept(val row: PlaylistRow, val sent: Boolean)

    private val kept = LinkedHashMap<String, Kept>().apply {
        runCatching {
            val a = JSONArray(File(dir, FILE).readText())
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                PlaylistRow.from(o)?.let { put(it.uid, Kept(it, o.optBoolean("sent"))) }
            }
        }
    }

    private val _all = MutableStateFlow(shown())
    /** Your playlists, A to Z. */
    val all: StateFlow<List<PlaylistRow>> = _all

    /** Something here changed that the account should hear about. */
    @Volatile var changed: () -> Unit = {}

    private fun shown() = kept.values.map { it.row }.filter { it.times.isIn }.sortedWith(compareBy({ Library.fileKey(it.name).first }, { Library.fileKey(it.name).second }, { it.uid }))

    /** A new playlist called [name], with [first] in it if there's one; null: no name, or there are [MOST] already. */
    @Synchronized
    fun create(name: String, first: Track? = null): PlaylistRow? {
        val called = tidy(name)
        if (called.isEmpty() || _all.value.size >= MOST) return null
        val row = PlaylistRow(UUID.randomUUID().toString(), called, listOfNotNull(first?.let(::song)), Times(memory.now()))
        kept[row.uid] = Kept(row, sent = false)
        save()
        changed()
        return row
    }

    fun rename(uid: String, name: String) = edit(uid) { r -> tidy(name).takeIf { it.isNotEmpty() && it != r.name }?.let { PlaylistRow(r.uid, it, r.songs, r.times) } }

    /** Adds [t] at the end. False: it's there already (or the playlist is full). */
    fun add(uid: String, t: Track): Boolean = edit(uid) { r ->
        if (r.songs.any { it.key == t.key } || r.songs.size >= MOST_SONGS) null else PlaylistRow(r.uid, r.name, r.songs + song(t), r.times)
    }

    fun remove(uid: String, key: String) = edit(uid) { r -> r.songs.filterNot { it.key == key }.takeIf { it.size < r.songs.size }?.let { PlaylistRow(r.uid, r.name, it, r.times) } }

    /** The songs in this order ([keys]); one that isn't named (it came meanwhile, or isn't shown) keeps to the end. */
    fun order(uid: String, keys: List<String>) = edit(uid) { r ->
        val place = keys.withIndex().associate { it.value to it.index }
        val now = r.songs.sortedBy { place[it.key] ?: Int.MAX_VALUE }
        if (now.map { it.key } == r.songs.map { it.key }) null else PlaylistRow(r.uid, r.name, now, r.times)
    }

    @Synchronized
    fun delete(uid: String) {
        val r = kept[uid]?.row ?: return
        // no account yet: nobody to tell
        if (memory.account == null) kept.remove(uid)
        else kept[uid] = Kept(PlaylistRow(uid, r.name, emptyList(), r.times.copy(gone = maxOf(memory.now(), r.times.at + 1, (r.times.gone ?: 0) + 1))), sent = false)
        save()
        changed()
    }

    /** [how] changes it (null: nothing to change), now. */
    @Synchronized
    private fun edit(uid: String, how: (PlaylistRow) -> PlaylistRow?): Boolean {
        val r = kept[uid]?.row?.takeIf { it.times.isIn } ?: return false
        val now = how(r) ?: return false
        kept[uid] = Kept(PlaylistRow(uid, now.name, now.songs, r.times.copy(at = maxOf(memory.now(), r.times.at + 1))), sent = false)
        save()
        changed()
        return true
    }

    private fun song(t: Track) = PlaylistSong(t.key, details(t))

    // ---- with your account ----

    @Synchronized
    fun unsent(): List<PlaylistRow> = kept.values.filter { !it.sent }.map { it.row }

    /** As [Library.shift]. */
    @Synchronized
    fun shift(by: Long) {
        kept.entries.forEach { e -> if (!e.value.sent) e.setValue(Kept(e.value.row.let { PlaylistRow(it.uid, it.name, it.songs, it.times.moved(by)) }, false)) }
        save()
    }

    /** As [Library.resend]. */
    @Synchronized
    fun resend(other: Boolean) {
        if (other) kept.values.removeAll { !it.row.times.isIn }
        kept.entries.forEach { it.setValue(Kept(it.value.row, false)) }
        save()
    }

    /** The account's [rows], put in: the later change to each playlist wins, whole. [sent]: as [Library.apply]. */
    @Synchronized
    fun apply(rows: List<PlaylistRow>, sent: List<PlaylistRow> = emptyList()) {
        if (rows.isEmpty()) return
        val asked = sent.associate { it.uid to it.times }
        for (r in rows) {
            val mine = kept[r.uid]?.row
            if (mine == null || mine.times == asked[r.uid]) {
                kept[r.uid] = Kept(r, sent = true)
                continue
            }
            val times = mine.times.with(r.times)
            val from = if (r.times.at >= mine.times.at) r else mine
            kept[r.uid] = Kept(PlaylistRow(r.uid, from.name, from.songs, times), sent = times == r.times)
        }
        save()
    }

    private fun save() {
        _all.value = shown()
        runCatching {
            val f = File(dir, "$FILE.new")
            f.writeText(JSONArray(kept.values.map { it.row.toJson().put("sent", it.sent) }).toString())
            f.renameTo(File(dir, FILE))
        }.onFailure { Log.w("radiance-library", "couldn't keep the playlists", it) }
    }

    companion object {
        private const val FILE = "playlists.json"
        /** What an account keeps (ApplyLibraryChanges). */
        const val MOST = 500
        const val MOST_SONGS = 5_000
        const val LONGEST_NAME = 100

        /** A name as the account keeps it: single spaces, no more than 100 characters. */
        fun tidy(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(LONGEST_NAME).trimEnd { it.isHighSurrogate() || it == ' ' }
    }
}
