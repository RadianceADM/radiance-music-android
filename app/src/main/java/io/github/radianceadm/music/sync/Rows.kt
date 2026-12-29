package io.github.radianceadm.music.sync

import io.github.radianceadm.music.model.OnServer
import io.github.radianceadm.music.model.Source
import io.github.radianceadm.music.model.Track
import org.json.JSONArray
import org.json.JSONObject

/*
 * Liked Songs and playlists as your Radiance account keeps them (radiance-music#1757; the design:
 * radiance-music docs/superpowers/specs/2026-12-17-account-sync-design.md). Every change has its time, in the
 * account's clock, and the later change wins, the same way on every device and on the account (ApplyLibraryChanges).
 */

/** When something was last put in ([at]) and last taken out ([gone]): in, unless it was taken out later. */
data class Times(val at: Long, val gone: Long? = null) {
    val isIn: Boolean get() = gone == null || at > gone

    /** Both devices' changes: the latest of each. */
    fun with(other: Times) = Times(maxOf(at, other.at), listOfNotNull(gone, other.gone).maxOrNull())
}

/** A song liked or unliked, as sent and received. */
class LikeRow(val key: String, val track: JSONObject, val times: Times) {
    fun toJson(): JSONObject = JSONObject().put("key", key).put("track", track)
        .put("liked_at_ms", times.at).put("gone_at_ms", times.gone ?: JSONObject.NULL)

    companion object {
        fun from(o: JSONObject): LikeRow? = LikeRow(
            o.text("key") ?: return null, o.optJSONObject("track") ?: return null, Times(o.optLong("liked_at_ms"), o.time("gone_at_ms")),
        )
    }
}

/** A song in a playlist. Its details stay as they came ([json]), so what another app wrote there isn't lost by an edit here. */
class PlaylistSong(val key: String, val json: JSONObject) {
    /** As this app reads it; null: from a source it doesn't know (a newer app's): kept, not shown. */
    val track: Track? by lazy { Track.fromJson(json)?.takeIf { it.key == key } }

    fun toJson(): JSONObject = JSONObject().put("key", key).put("track", json)
}

/** A playlist, as kept, sent and received: its name and songs are one value (the later edit wins whole). */
class PlaylistRow(val uid: String, val name: String, val songs: List<PlaylistSong>, val times: Times) {
    val tracks: List<Track> by lazy { songs.mapNotNull { it.track } }

    fun toJson(): JSONObject = JSONObject().put("uid", uid).put("name", name).put("songs", JSONArray(songs.map { it.toJson() }))
        .put("changed_at_ms", times.at).put("gone_at_ms", times.gone ?: JSONObject.NULL)

    companion object {
        fun from(o: JSONObject): PlaylistRow? {
            val songs = o.optJSONArray("songs") ?: JSONArray()
            return PlaylistRow(
                o.text("uid")?.lowercase() ?: return null, o.text("name") ?: return null,
                (0 until songs.length()).mapNotNull { i ->
                    val s = songs.optJSONObject(i) ?: return@mapNotNull null
                    PlaylistSong(s.text("key") ?: return@mapNotNull null, s.optJSONObject("track") ?: return@mapNotNull null)
                }.distinctBy { it.key },
                Times(o.optLong("changed_at_ms"), o.time("gone_at_ms")),
            )
        }
    }
}

/** A song's details as they go to the account: enough to show it and find it, never this phone's file. */
object Details {
    /** What the account takes for one song (measured as PHP writes it: [size]). */
    const val MOST = 2048

    fun of(t: Track, on: OnServer? = t.server): JSONObject {
        var slim = t.copy(file = null, server = if (t.source == Source.SERVER) on else null)
        // a picture kept on the phone isn't an address elsewhere
        if (!slim.art.startsWith("http")) slim = slim.copy(art = "")
        // too long: what other devices can look up again goes first
        val shorter = listOf<(Track) -> Track>(
            { it.copy(genres = null) },
            { it.copy(art = "") },
            { it.copy(album = "") },
            { it.copy(title = it.title.short(), artist = it.artist.short()) },
        )
        for (cut in shorter) {
            if (size(json(slim)) <= MOST) break
            slim = cut(slim)
        }
        return json(slim)
    }

    private fun json(t: Track) = t.toJson().apply { remove("file") }

    private fun String.short() = if (length <= 80) this else take(79).trimEnd { it.isHighSurrogate() } + "…"

    /** [o]'s length as PHP's json_encode writes it: anything beyond ASCII is \uXXXX (6), a slash is \/ (2). */
    fun size(o: JSONObject): Int {
        val s = o.toString()
        var n = 0
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' && s.getOrNull(i + 1) == 'u' -> { n += 6; i += 6 }
                c == '\\' -> { n += 2; i += 2 }
                c == '/' -> { n += 2; i++ }
                c.code > 127 -> { n += 6; i++ }
                else -> { n++; i++ }
            }
        }
        return n
    }
}

/** The same change by another clock. */
internal fun Times.moved(by: Long) = Times((at + by).coerceAtLeast(1), gone?.let { (it + by).coerceAtLeast(1) })

internal fun JSONObject.text(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
internal fun JSONObject.time(k: String): Long? = if (isNull(k)) null else optLong(k)
