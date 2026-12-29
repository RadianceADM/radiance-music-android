package io.github.radianceadm.music.sync

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Another phone: its own files and preferences. */
class Phone(base: Context, private val name: String) : ContextWrapper(base) {
    override fun getApplicationContext(): Context = this
    override fun getFilesDir(): File = File(super.getFilesDir(), "phone-$name").apply { mkdirs() }
    override fun getSharedPreferences(n: String, mode: Int): SharedPreferences = super.getSharedPreferences("$name-$n", mode)
}

/**
 * The admin's library API as radianceph has it (ApplyLibraryChanges, LibrarySince, LibraryChangesDTO), in memory:
 * the later change wins, times past its clock + 1 minute are held back, empty words are kept as null.
 */
class PretendAccount(var pageLikes: Int = 1000, var pagePlaylists: Int = 3, var longestKey: Int = 80) : Dispatcher() {
    var nowMs = System.currentTimeMillis()
    var rev = 0L
    val likes = LinkedHashMap<String, JSONObject>()
    val playlists = LinkedHashMap<String, JSONObject>()
    var posts = 0
    /** Answer this many requests, then drop the connection's worth: 503. */
    var stopAfter = Int.MAX_VALUE
    var signedOut = false
    var mostLikes = 20_000

    fun forget() {
        likes.clear(); playlists.clear(); rev = 0
    }

    private fun answer(code: Int, o: JSONObject) = MockResponse(code, headersOf("Content-Type", "application/json", "Date", DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(nowMs).atOffset(ZoneOffset.UTC))), o.toString())

    @Synchronized
    override fun dispatch(request: RecordedRequest): MockResponse {
        if (signedOut) return answer(401, JSONObject().put("message", "Unauthenticated."))
        if (stopAfter-- <= 0) return answer(503, JSONObject())
        if (request.method == "GET") return since(request.url.queryParameter("since")!!.toLong(), request.url.queryParameter("page"))
        posts++
        val text = request.body!!.utf8()
        if (text.toByteArray().size > 1_048_576) return tooBig()
        return apply(JSONObject(text))
    }

    private fun tooBig() = answer(413, JSONObject().put("error", "too_big").put("message", "Your library is bigger than Radiance Music keeps."))

    private fun since(since: Long, page: String?): MockResponse {
        val at = page?.split('.')?.map { it.toLong() }
        val upTo = at?.get(0) ?: rev
        val skip = at?.get(1)?.toInt() ?: 0
        val songs = likes.values.filter { it.getLong("rev") in (since + 1)..upTo }
        val lists = playlists.values.filter { it.getLong("rev") in (since + 1)..upTo }
        val all = songs.map { "likes" to it } + lists.map { "playlists" to it }
        val now = all.drop(skip).let { rest ->
            if (rest.firstOrNull()?.first == "likes") rest.takeWhile { it.first == "likes" }.take(pageLikes) else rest.take(pagePlaylists)
        }
        val next = (skip + now.size).takeIf { it < all.size }?.let { "$upTo.$it" }
        return answer(200, JSONObject().put("rev", upTo).put("next", next ?: JSONObject.NULL)
            .put("likes", JSONArray(now.filter { it.first == "likes" }.map { it.second }))
            .put("playlists", JSONArray(now.filter { it.first == "playlists" }.map { it.second })))
    }

    private fun apply(body: JSONObject): MockResponse {
        val errors = JSONObject()
        val newLikes = body.getJSONArray("likes").objects()
        val newLists = body.getJSONArray("playlists").objects()
        newLikes.forEachIndexed { i, o ->
            if (o.getString("key").length > longestKey) errors.put("likes.$i.key", JSONArray(listOf("too long")))
            if (Details.size(o.getJSONObject("track")) > 2048) errors.put("likes.$i.track", JSONArray(listOf("A song’s details are too long.")))
        }
        if (errors.length() > 0) return answer(422, JSONObject().put("message", "no").put("errors", errors))
        if (likes.size + newLikes.count { it.getString("key") !in likes } > mostLikes) return tooBig()
        val next = rev + 1
        var changed = false
        for (o in newLikes) changed = put(likes, o.getString("key"), o, "liked_at_ms", next, "track") || changed
        for (o in newLists) changed = put(playlists, o.getString("uid"), o, "changed_at_ms", next, "name", "songs") || changed
        if (changed) rev = next
        return answer(200, JSONObject().put("rev", rev)
            .put("likes", JSONArray(newLikes.map { likes.getValue(it.getString("key")) }))
            .put("playlists", JSONArray(newLists.map { playlists.getValue(it.getString("uid")) })))
    }

    private fun put(into: MutableMap<String, JSONObject>, key: String, sent: JSONObject, at: String, next: Long, vararg values: String): Boolean {
        val o = nulls(JSONObject(sent.toString()))
        val latest = nowMs + 60_000
        o.put(at, minOf(o.getLong(at), latest))
        if (!o.isNull("gone_at_ms")) o.put("gone_at_ms", minOf(o.getLong("gone_at_ms"), latest))
        val row = into[key] ?: run { into[key] = o.put("rev", next); return true }
        var changed = false
        if (o.getLong(at) > row.getLong(at)) {
            values.forEach { row.put(it, o.get(it)) }
            row.put(at, o.getLong(at))
            changed = true
        }
        if (!o.isNull("gone_at_ms") && (row.isNull("gone_at_ms") || o.getLong("gone_at_ms") > row.getLong("gone_at_ms"))) {
            row.put("gone_at_ms", o.getLong("gone_at_ms"))
            changed = true
        }
        if (changed) row.put("rev", next)
        return changed
    }

    /** Laravel's ConvertEmptyStringsToNull. */
    private fun nulls(o: JSONObject): JSONObject {
        for (k in o.keys().asSequence().toList()) when (val v = o.get(k)) {
            "" -> o.put(k, JSONObject.NULL)
            is JSONObject -> nulls(v)
            is JSONArray -> v.objects().forEach(::nulls)
        }
        return o
    }

    private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
}
