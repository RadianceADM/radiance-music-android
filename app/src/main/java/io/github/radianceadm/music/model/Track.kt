package io.github.radianceadm.music.model

import org.json.JSONObject
import java.security.MessageDigest
import java.text.Normalizer

/** Where a song comes from: the Internet Archive, YouTube Music, or a Radiance Music Server you joined. */
enum class Source { ARCHIVE, YOUTUBE, SERVER }

/** The Radiance Music Server a song is on, by name: said on a device that hasn't joined it ("On Bassi's server"). */
data class OnServer(val id: String?, val name: String)

/** A song, wherever it comes from (as the desktop app's track.rs). */
data class Track(
    val source: Source,
    /** YouTube: the video id. Archive: the file's download URL. Server: the song's file there (https://HOST/files/NAME, no key in it). */
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val seconds: Int = 0,
    val art: String = "",
    /** "FLAC", "24-bit FLAC", "Opus"… */
    val format: String = "",
    /** The saved copy (a content:// address in Music/Radiance Music), once liked and saved. */
    val file: String? = null,
    /** Its genres, looked up once for a liked song (Deezer, as the computer app: android#38); null: not looked up yet. */
    val genres: List<String>? = null,
    // no music video: phones have none (owner, 2026-11-08, android#32); an old library's "video" is left unread
    /** A server's song that came from another of your devices: which server it's on. */
    val server: OnServer? = null,
) {
    val key: String get() = when (source) {
        Source.ARCHIVE -> "ia:$id"
        Source.YOUTUBE -> "yt:$id"
        // a server's file address can be long (its name, escaped): its key is short, and the same on every phone
        Source.SERVER -> "rms:" + digest(id)
    }
    val lossless: Boolean get() = source == Source.ARCHIVE

    /** What the player opens: the saved copy, the Archive's file, or "yt:ID" (found when it starts). */
    val playUri: String get() = file ?: if (source == Source.YOUTUBE) "yt:$id" else id

    fun byline(): String = listOf(artist, album).filter { it.isNotBlank() }.joinToString(" · ")

    /**
     * Everyone on the song, one by one, as the computer app has them: the credit split ("A & B, C"), then whoever
     * the title has featured ("Tamaraw (feat. KKRAM)"), each once.
     */
    fun artists(): List<String> {
        val all = splitCredit(artist).toMutableList()
        val low = title.lowercase()
        for (tag in listOf("feat.", "ft.", "featuring ")) {
            val at = low.indexOf(tag).takeIf { it >= 0 } ?: continue
            val rest = title.substring(at + tag.length)
            val end = rest.indexOfFirst { it == ')' || it == ']' }.takeIf { it >= 0 } ?: rest.length
            all += splitCredit(rest.substring(0, end))
            break
        }
        val seen = HashSet<String>()
        return all.filter { seen.add(plain(it)) }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("source", when (source) { Source.ARCHIVE -> "archive"; Source.YOUTUBE -> "youtube"; Source.SERVER -> "server" })
        .put("id", id).put("title", title).put("artist", artist).put("album", album)
        .put("seconds", seconds).put("art", art).put("format", format)
        .put("file", file ?: JSONObject.NULL)
        .put("genres", genres?.let { org.json.JSONArray(it) } ?: JSONObject.NULL)
        .apply { server?.let { put("server", JSONObject().put("id", it.id ?: JSONObject.NULL).put("name", it.name)) } }

    companion object {
        fun fromJson(o: JSONObject): Track? {
            val source = when (o.optString("source")) {
                "archive" -> Source.ARCHIVE
                "youtube" -> Source.YOUTUBE
                "server" -> Source.SERVER
                else -> return null
            }
            // null is "none" too: the account keeps an empty album as null (and optString would say "null")
            fun opt(k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
            fun str(k: String) = opt(k).orEmpty()
            val id = opt("id") ?: return null
            val genres = o.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() } }
            val on = o.optJSONObject("server")?.let { s ->
                val name = if (s.isNull("name")) "" else s.optString("name")
                if (name.isEmpty()) null else OnServer(if (s.isNull("id")) null else s.optString("id"), name)
            }
            return Track(source, id, str("title"), str("artist"), str("album"), o.optInt("seconds"), str("art"), str("format"), opt("file"), genres, on)
        }
    }
}

/** The first 16 hex digits of [text]'s SHA-256 (a short name that stays the same). */
private fun digest(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

/** Lowercase letters and digits only, without bracketed extras ("(Remastered)"). */
fun plain(text: String): String {
    var depth = 0
    val out = StringBuilder()
    for (c in fold(text)) {
        when {
            c == '(' || c == '[' -> depth++
            c == ')' || c == ']' -> depth = maxOf(depth - 1, 0)
            depth == 0 && c.isLetterOrDigit() -> out.append(c.lowercaseChar())
        }
    }
    return out.toString()
}

/** Accents aside: "Ñino" -> "Nino". */
fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Every word typed is in the song's title, artist or album (accents, case and spaces aside). */
fun matches(t: Track, query: String): Boolean {
    val hay = fold("${t.title} ${t.artist} ${t.album}").lowercase()
    val joined = hay.filter { it.isLetterOrDigit() }
    return fold(query).lowercase().split(Regex("\\s+")).all { w ->
        val word = w.filter { it.isLetterOrDigit() }
        word.isEmpty() || hay.contains(word) || joined.contains(word)
    }
}

/** 245 -> "4:05". */
fun clock(seconds: Long): String {
    val s = maxOf(seconds, 0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** "A feat. B & C, D" -> [A, B, C, D]. */
fun splitCredit(credit: String): List<String> {
    var parts = listOf(credit)
    for (sep in listOf(" feat. ", " ft. ", " featuring ", " with ", " x ", " X ", " & ", ", ", " and ")) {
        parts = parts.flatMap { it.split(sep) }
    }
    return parts.map { it.trim() }.filter { it.isNotEmpty() }
}
