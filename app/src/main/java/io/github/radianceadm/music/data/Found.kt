package io.github.radianceadm.music.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.model.fold
import io.github.radianceadm.music.source.YouTube
import kotlin.math.abs

/**
 * Songs already saved on this phone (Music/Radiance Music) back into Liked Songs: the app was uninstalled and
 * its list went with it, but the songs stayed (owner, 2026-11-06: "bakit
 * nawala yung mga liked music ko? inuninstall ko"). Each file is matched to
 * its song on YouTube Music by its name ("Artist - Title", as Saver names it)
 * and its length, so it gets its cover and lyrics again; it keeps playing its
 * own file. It runs by itself each time the app opens (owner, 2026-11-06: "ayaw
 * ko na ipagawa yang mga ganyang bagay sa mga user"): a song already in Liked
 * Songs (by its file or its name) or one you unliked is left alone, and a file
 * with no match is looked up again a day later, not at every start.
 */
object Found {
    /** A saved song file: its address, its name without the extension, the extension, its length (0: unknown). */
    data class File(val uri: String, val name: String, val ext: String, val seconds: Int, val addedMs: Long = 0)

    private fun saved(context: Context) = files(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Music/Radiance Music")

    /** When each saved song was saved, by its address and by its file's name (a like from before times were kept is from then). */
    fun dates(context: Context): Map<String, Long> =
        saved(context).filter { it.addedMs > 0 }.flatMap { listOf(it.uri to it.addedMs, android.net.Uri.encode("${it.name}.${it.ext}") to it.addedMs, "${it.name}.${it.ext}" to it.addedMs) }.toMap()

    /** Liked songs without a file whose file is here (named as Saver names it): that one's theirs. How many. */
    fun link(context: Context, library: Library): Int {
        val without = library.liked.value.filter { it.file == null }
        if (without.isEmpty()) return 0
        val taken = library.liked.value.mapNotNull { it.file }.toSet()
        val byName = saved(context).filter { it.uri !in taken }.associateBy { it.name.lowercase() }.toMutableMap()
        var n = 0
        for (t in without) {
            val f = byName[Saver.name(t).lowercase()] ?: continue
            if (f.seconds > 0 && t.seconds > 0 && abs(f.seconds - t.seconds) > 5) continue // another version, under the same name
            byName.remove(f.name.lowercase())
            library.update(t.copy(file = f.uri, format = if (f.ext.equals("flac", true)) "FLAC" else t.format))
            n++
            if (!Saver.coverFile(context, t).exists()) runCatching { Saver.cover(context, t) }
            if (!Saver.lyricsFile(context, t).exists()) runCatching { Saver.lyrics(context, t) }
        }
        return n
    }

    /**
     * The songs saved here that aren't in Liked Songs, matched and liked ([everything]: those
     * that had no match lately too, as from Settings). [say]: how many done of how many.
     * How many came back of how many there were.
     */
    fun run(context: Context, library: Library, everything: Boolean = false, say: (Int, Int) -> Unit): Pair<Int, Int> {
        val songs = saved(context)
        val liked = library.liked.value
        val skip = library.unlikedFiles()
        val tried = Tried(context)
        val missing = waiting(songs, liked, skip).filter { everything || tried.due(it.name) }
        var back = 0
        missing.forEachIndexed { i, f ->
            say(i, missing.size)
            // it came from your account meanwhile
            if (waiting(listOf(f), library.liked.value, library.unlikedFiles()).isEmpty()) return@forEachIndexed
            val (artist, title) = split(f.name)
            val found = runCatching { YouTube.search(listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")) }
                .onFailure { Log.w(TAG, "couldn't look up “${f.name}”", it) }
                .getOrNull()?.let { pick(f, it) }
            if (found == null) {
                Log.i(TAG, "no match for “${f.name}”")
                tried.missed(f.name)
                return@forEachIndexed
            }
            val t = found.copy(
                file = f.uri,
                format = if (f.ext.equals("flac", true)) "FLAC" else found.format,
            )
            // liked when it was saved, not now: one you unliked since then on another device stays out
            if (library.isLiked(t.key)) library.update(t)
            else if (!library.like(t, at = f.addedMs.takeIf { it > 0 }, guess = f.name)) return@forEachIndexed
            runCatching { Saver.cover(context, t) }
            runCatching { Saver.lyrics(context, t) }
            back++
        }
        say(missing.size, missing.size)
        Log.i(TAG, "brought back $back of ${missing.size} saved songs")
        return back to missing.size
    }

    /**
     * The saved song files that aren't in Liked Songs: not linked from a liked song (by
     * its address, or a file:// one from the computer's library by its file name), not
     * named as a liked song is saved ("Artist - Title"), and not unliked ([skip]).
     */
    fun waiting(songs: List<File>, liked: List<Track>, skip: Set<String>): List<File> {
        val links = liked.mapNotNull { it.file }.toSet()
        val fileNames = links.filter { it.startsWith("file://") }.map { it.substringAfterLast('/') }.toSet()
        val names = liked.map { Saver.name(it) }.toSet()
        return songs.filter { f -> f.uri !in links && f.uri !in skip && "${f.name}.${f.ext}" !in fileNames && f.name !in names }
    }

    /** Files that had no match: looked up again a day later, not each time the app opens. */
    private class Tried(context: Context) {
        private val prefs = context.getSharedPreferences("found", Context.MODE_PRIVATE)
        private val missed = prefs.getStringSet("missed", emptySet()).orEmpty().toMutableSet()
        private var fresh = System.currentTimeMillis() - prefs.getLong("missedAt", 0) < 24 * 3600_000L

        fun due(name: String) = !(fresh && name in missed)

        fun missed(name: String) {
            if (!fresh) {
                // a new day's list
                missed.clear()
                fresh = true
                prefs.edit().putLong("missedAt", System.currentTimeMillis()).apply()
            }
            missed += name
            prefs.edit().putStringSet("missed", missed.toSet()).apply()
        }
    }

    /** The files saved in [folder] (a MediaStore relative path). */
    private fun files(context: Context, collection: android.net.Uri, folder: String): List<File> {
        val out = mutableListOf<File>()
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DURATION, MediaStore.MediaColumns.DATE_ADDED),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$folder%"), null,
        )?.use { c ->
            while (c.moveToNext()) {
                val display = c.getString(1) ?: continue
                val dot = display.lastIndexOf('.')
                out += File(
                    uri = ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
                    name = if (dot > 0) display.substring(0, dot) else display,
                    ext = if (dot > 0) display.substring(dot + 1) else "",
                    seconds = (c.getLong(2) / 1000).toInt(),
                    addedMs = c.getLong(3) * 1000,
                )
            }
        }
        return out
    }

    /** "Artist - Title" (as Saver names a song) as its artist and title; no " - ": the title alone. */
    fun split(name: String): Pair<String, String> {
        val at = name.indexOf(" - ")
        return if (at > 0) name.substring(0, at).trim() to name.substring(at + 3).trim() else "" to name.trim()
    }

    /**
     * The search result that is [f]'s song: its name like the file's and its
     * length within a few seconds; else one of the same length whose name
     * shares a word; else none (a wrong cover and lyrics are worse than none).
     */
    fun pick(f: File, results: List<Track>): Track? {
        val want = words(f.name)
        fun sameLength(t: Track, within: Int) = f.seconds <= 0 || t.seconds <= 0 || abs(t.seconds - f.seconds) <= within
        fun named(t: Track): Boolean {
            val (artist, title) = split(f.name)
            val a = norm(artist)
            val ti = norm(title)
            val rt = norm(t.title)
            return ti.isNotEmpty() && (rt == ti || rt.contains(ti) || ti.contains(rt)) && (a.isEmpty() || norm(t.artist).let { it.contains(a) || a.contains(it) })
        }
        return results.firstOrNull { named(it) && sameLength(it, 5) }
            ?: results.firstOrNull { sameLength(it, 3) && f.seconds > 0 && it.seconds > 0 && words("${it.artist} ${it.title}").any { w -> w in want } }
    }

    private fun norm(s: String) = fold(s).lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun words(s: String) = norm(s).split(' ').filter { it.length > 2 }.toSet()

    private const val TAG = "radiance-found"
}
