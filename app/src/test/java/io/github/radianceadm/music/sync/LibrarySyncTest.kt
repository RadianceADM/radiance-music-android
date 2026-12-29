package io.github.radianceadm.music.sync

import io.github.radianceadm.music.data.Library
import io.github.radianceadm.music.data.Playlists
import io.github.radianceadm.music.data.Saver
import io.github.radianceadm.music.feedback.Api
import io.github.radianceadm.music.feedback.Refused
import io.github.radianceadm.music.model.OnServer
import io.github.radianceadm.music.model.Source
import io.github.radianceadm.music.model.Track
import mockwebserver3.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Liked Songs and playlists on two phones of one person, through a pretend account (radiance-music#1757). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LibrarySyncTest {
    private val account = PretendAccount()
    private val server = MockWebServer().apply { dispatcher = account }

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private inner class Device(val name: String) {
        val context = Phone(RuntimeEnvironment.getApplication(), name)
        var library = Library(context)
        var playlists = Playlists(context, library.memory)
        var sync = LibrarySync(library, playlists, Api(server.url("/").toString()))

        /** Closed and opened again: only what's in its files. */
        fun reopen() {
            library = Library(context)
            playlists = Playlists(context, library.memory)
            sync = LibrarySync(library, playlists, Api(server.url("/").toString()))
        }

        fun go(who: String = "ana"): LibrarySync.Done {
            sync.account(who)
            return sync.run("rmu_$who")
        }

        val liked get() = library.liked.value.map { it.id }
        val newest get() = library.newest(100).map { it.id }
        val lists get() = playlists.all.value.associate { p -> p.name to p.tracks.map { it.id } }
        /** Its likes, made at these times. */
        fun likes(vararg at: Pair<Track, Long>) = at.forEach { (t, ms) -> assertTrue(library.like(t, at = ms)) }
    }

    private fun song(id: String, title: String = "Song $id", file: String? = null) = Track(Source.YOUTUBE, id, title, "Artist", seconds = 200, art = "https://img.example/$id", file = file)

    private fun same(a: Device, b: Device) {
        assertEquals(a.liked, b.liked)
        assertEquals(a.newest, b.newest)
        assertEquals(a.lists, b.lists)
    }

    @Test fun aNewPhoneGetsTheSameLists() {
        val a = Device("a")
        a.likes(song("1") to 1000, song("2") to 3000, song("3") to 2000)
        val p = a.playlists.create("Road trip", song("9"))!!
        a.playlists.add(p.uid, song("1"))
        a.go()
        val b = Device("b")
        val done = b.go()
        assertEquals(listOf("2", "3", "1"), b.newest)
        assertEquals(mapOf("Road trip" to listOf("9", "1")), b.lists)
        assertEquals(setOf("1", "2", "3"), done.added.map { it.id }.toSet())
        assertTrue(b.library.isAway("yt:1")) // saved on Wi-Fi
        assertFalse(a.library.isAway("yt:1"))
        same(a, b)
        b.reopen()
        same(a, b)
        assertTrue(b.library.isAway("yt:1"))
    }

    @Test fun signingInAddsTheListsTogether() {
        val a = Device("a"); val b = Device("b")
        a.likes(song("1") to 1000, song("2") to 2000)
        b.likes(song("2") to 1500, song("3") to 3000)
        a.playlists.create("Mix"); b.playlists.create("Mix")
        a.go(); b.go(); a.go()
        assertEquals(listOf("3", "2", "1"), a.newest)
        assertEquals(2, a.playlists.all.value.size) // two called the same stay two
        same(a, b)
    }

    @Test fun anUnlikeBeforeSigningInDoesntReachTheAccount() {
        val a = Device("a"); val b = Device("b")
        a.likes(song("1") to 1000)
        a.go()
        b.likes(song("1") to 1000)
        b.library.unlike(song("1"))
        b.go(); a.go()
        assertEquals(listOf("1"), a.liked)
        assertEquals(listOf("1"), b.liked)
    }

    @Test fun offlineChangesOnBothSidesEndUpTheSame() {
        val a = Device("a"); val b = Device("b")
        a.likes(song("1") to 1000, song("2") to 2000, song("3") to 3000)
        val p = a.playlists.create("Mix", song("1"))!!
        a.go(); b.go()
        // both offline
        a.library.unlike(song("1"))
        a.library.like(song("4"))
        a.playlists.add(p.uid, song("4"))
        Thread.sleep(5)
        b.library.unlike(song("2"))
        b.library.like(song("5"))
        b.playlists.rename(p.uid, "Mix 2") // later: this edit of the playlist stays, whole
        a.reopen(); b.reopen() // closed meanwhile
        a.go(); b.go(); a.go()
        assertEquals(setOf("3", "4", "5"), a.liked.toSet())
        assertEquals(mapOf("Mix 2" to listOf("1")), a.lists)
        same(a, b)
    }

    @Test fun likedAgainBeatsAnOlderUnlike() {
        val a = Device("a"); val b = Device("b")
        a.likes(song("1") to 1000)
        a.go(); b.go()
        a.library.unlike(song("1"))
        a.go()
        val gone = b.go()
        assertEquals(listOf("1"), gone.removed.map { it.id })
        assertEquals(emptyList<String>(), b.liked)
        b.library.like(song("1"))
        b.go(); a.go()
        assertEquals(listOf("1"), a.liked)
        same(a, b)
    }

    @Test fun nothingNewSendsNothing() {
        val a = Device("a")
        a.likes(song("1") to 1000)
        a.playlists.create("Mix", song("1"))
        a.go()
        val posts = account.posts
        val rev = account.rev
        a.go(); a.reopen(); a.go()
        assertEquals(posts, account.posts)
        assertEquals(rev, account.rev)
    }

    @Test fun aDeletedPlaylistGoesEverywhere() {
        val a = Device("a"); val b = Device("b")
        val p = a.playlists.create("Mix", song("1"))!!
        a.go(); b.go()
        b.playlists.delete(p.uid)
        b.go(); a.go()
        assertEquals(emptyMap<String, List<String>>(), a.lists)
        same(a, b)
    }

    @Test fun manyPages() {
        account.pageLikes = 7; account.pagePlaylists = 2
        val a = Device("a"); val b = Device("b")
        a.likes(*(1..50).map { song("$it") to it * 1000L }.toTypedArray())
        repeat(5) { a.playlists.create("List $it", song("$it")) }
        a.go(); b.go()
        assertEquals(50, b.liked.size)
        same(a, b)
    }

    @Test fun stoppedHalfwayGoesOnNextTime() {
        account.pageLikes = 7
        val a = Device("a"); val b = Device("b")
        a.likes(*(1..30).map { song("$it") to it * 1000L }.toTypedArray())
        a.go()
        account.stopAfter = 2
        try { b.go(); fail() } catch (_: Refused.Down) {}
        assertEquals(0, b.library.memory.rev)
        account.stopAfter = Int.MAX_VALUE
        b.reopen()
        b.go()
        same(a, b)
    }

    @Test fun oneSongTheAccountWontTakeDoesntHoldUpTheRest() {
        val a = Device("a"); val b = Device("b")
        val long = Track(Source.ARCHIVE, "https://archive.org/download/" + "x".repeat(90) + ".flac", "Old", "Artist")
        a.likes(song("1") to 1000, long to 2000, song("2") to 3000)
        val done = a.go()
        assertEquals(1, done.left)
        assertNull(done.problem)
        b.go()
        assertEquals(setOf("1", "2"), b.liked.toSet())
        assertEquals(3, a.liked.size) // it stays here
        // not asked again each time, until told to
        val posts = account.posts
        assertEquals(1, a.go().left)
        assertEquals(posts, account.posts)
        account.longestKey = 700
        a.sync.forgive()
        assertEquals(0, a.go().left)
        b.go()
        same(a, b)
    }

    @Test fun pastWhatTheAccountKeepsIsSaidAndNothingIsLost() {
        account.mostLikes = 1
        val a = Device("a")
        a.likes(song("1") to 1000, song("2") to 2000)
        val done = a.go()
        assertEquals("Your library is bigger than Radiance Music keeps.", done.problem)
        assertEquals(2, a.liked.size)
        account.mostLikes = 10
        assertNull(a.go().problem)
        assertEquals(2, account.likes.size)
    }

    @Test fun signedOutElsewhereKeepsTheLists() {
        val a = Device("a")
        a.likes(song("1") to 1000)
        a.go()
        a.library.like(song("2"))
        account.signedOut = true
        try { a.go(); fail() } catch (_: Refused.SignedOut) {}
        assertEquals(setOf("1", "2"), a.liked.toSet())
        account.signedOut = false
        a.go()
        assertEquals(2, account.likes.size)
    }

    @Test fun anotherPersonsAccountDoesntHearOldUnlikes() {
        val a = Device("a")
        a.likes(song("1") to 1000, song("2") to 1000)
        a.go("ana")
        a.library.unlike(song("1"))
        // Ben signs in on this phone; his account has song 1
        account.forget()
        val ben = Device("ben").apply { likes(song("1") to 500); go("ben") }
        a.go("ben"); ben.go("ben")
        assertEquals(setOf("1", "2"), ben.liked.toSet())
        same(a, ben)
    }

    @Test fun anAccountStartedOverGetsEverythingAgain() {
        val a = Device("a")
        a.likes(song("1") to 1000)
        a.go(); a.library.like(song("2")); a.go()
        account.forget()
        a.go()
        assertEquals(setOf("yt:1", "yt:2"), account.likes.keys)
        assertEquals(2, a.liked.size)
    }

    @Test fun aWrongClockDoesntWinOrLose() {
        // the account's clock is an hour behind this phone's: a change now isn't in the future there
        account.nowMs = System.currentTimeMillis() - 3_600_000
        val a = Device("a"); val b = Device("b")
        a.library.like(song("1"))
        a.go(); b.go()
        assertTrue(account.likes.getValue("yt:1").getLong("liked_at_ms") <= account.nowMs + 2_000)
        b.library.unlike(song("1"))
        b.go(); a.go()
        assertEquals(emptyList<String>(), a.liked)
        same(a, b)
        assertEquals(0, a.go().left)
        val posts = account.posts
        a.go()
        assertEquals(posts, account.posts) // settled: nothing sent over and over
    }

    @Test fun aWrongClockIsPutRightOnceWhenAnotherPersonSignsIn() {
        account.nowMs = System.currentTimeMillis() - 3_600_000
        val a = Device("a")
        a.library.like(song("1"))
        a.playlists.create("Mix", song("1"))
        a.go("ana")
        val then = account.likes.getValue("yt:1").getLong("liked_at_ms")
        account.forget()
        a.go("ben") // already by the account's clock: not moved an hour again
        assertEquals(then, account.likes.getValue("yt:1").getLong("liked_at_ms"))
        assertTrue(kotlin.math.abs(account.playlists.values.single().getLong("changed_at_ms") - then) < 60_000)
    }

    @Test fun aSongFoundAgainFromItsFileGivesWayToTheAccounts() {
        val a = Device("a")
        a.likes(song("right", "Dilaw") to 5000)
        a.go()
        // installed again: the saved file came back by a search for its name, as another upload of the song
        val b = Device("b")
        b.library.like(song("other", "Dilaw (Lyrics)", file = "content://media/7"), at = 4000, guess = "Artist - Dilaw")
        val done = b.go()
        assertEquals(listOf("right"), b.liked)
        assertEquals("content://media/7", b.library.liked.value.single().file)
        assertEquals(listOf("right"), done.linked.map { it.id })
        assertFalse(b.library.isAway("yt:right"))
        a.go()
        assertEquals(listOf("right"), a.liked)
    }

    @Test fun aFileOfASongUnlikedElsewhereStaysOut() {
        val a = Device("a"); val b = Device("b")
        val saved = song("1", file = "content://media/1")
        a.likes(song("1") to 1000); b.likes(saved to 1000)
        a.go(); b.go()
        a.library.unlike(song("1"))
        a.go(); b.go()
        assertTrue("content://media/1" in b.library.unlikedFiles())
        assertFalse(b.library.like(saved, at = 1000, guess = "Artist - Song 1"))
        assertTrue(b.library.like(saved)) // you like it again yourself
    }

    @Test fun likesFromBeforeTimesWereKept() {
        val c = Phone(RuntimeEnvironment.getApplication(), "old")
        File(c.filesDir, "liked.json").writeText(JSONArray(listOf(song("a", "A", "content://1"), song("b", "B"), song("c", "C", "file:///sdcard/Music/Radiance%20Music/C.m4a"), song("d", "D")).map { it.toJson() }).toString())
        val lib = Library(c)
        assertTrue(lib.undated())
        assertEquals(0, lib.unsent().size)
        lib.date(mapOf("content://1" to 5000L, "C.m4a" to 9000L))
        assertFalse(lib.undated())
        assertEquals(listOf("c", "a", "b", "d"), lib.newest(4).map { it.id })
        assertEquals(4, Library(c).unsent().size)
    }

    @Test fun onlyWhatOthersNeedGoesUp() {
        val a = Device("a")
        a.likes(song("1", file = "content://media/external/audio/1").copy(genres = listOf("Pop")) to 1000)
        a.go()
        val t = account.likes.getValue("yt:1").getJSONObject("track")
        assertFalse(t.has("file"))
        assertEquals("yt:1", Track.fromJson(t)!!.key)
        assertEquals("", Track.fromJson(t)!!.album) // kept as null there, not "null" here
        assertEquals("content://media/external/audio/1", a.library.liked.value.single().file)
    }

    @Test fun longDetailsAreCutAsPhpCountsThem() {
        val t = Track(Source.YOUTUBE, "x", "ñ".repeat(150), "あ".repeat(150), album = "é".repeat(120), art = "https://img.example/" + "a/".repeat(300), genres = List(20) { "Genre $it" })
        val o = Details.of(t)
        assertTrue(Details.size(o) <= Details.MOST)
        assertEquals("yt:x", Track.fromJson(o)!!.key)
        assertEquals("""{"a":"\/\u00e9"}""".length, Details.size(JSONObject().put("a", "/é")))
    }

    @Test fun aServersSongSaysWhereItIs() {
        val t = Track(Source.SERVER, "https://music.example.com/files/a.opus", "A", "B", server = null)
        val back = Track.fromJson(Details.of(t, OnServer("s1", "Bassi's server")))!!
        assertEquals("Bassi's server", back.server?.name)
        assertEquals(t.key, back.key)
        assertNull(Track.fromJson(Details.of(song("1"), OnServer("s1", "x")))!!.server)
    }

    @Test fun playlistsOrderNamesAndUnknownSongs() {
        val a = Device("a")
        val p = a.playlists.create("  Road   trip ", song("1"))!!
        assertEquals("Road trip", p.name)
        assertNull(a.playlists.create("   "))
        assertTrue(a.playlists.add(p.uid, song("2")))
        assertFalse(a.playlists.add(p.uid, song("2")))
        a.playlists.add(p.uid, song("3"))
        a.playlists.order(p.uid, listOf("yt:3", "yt:1", "yt:2"))
        assertEquals(listOf("3", "1", "2"), a.lists.values.single())
        a.playlists.remove(p.uid, "yt:1")
        // a song from a source only a newer app knows: kept through an edit here, not shown
        val row = a.playlists.all.value.single()
        val odd = PlaylistSong("new:1", JSONObject().put("source", "new").put("id", "1"))
        a.playlists.apply(listOf(PlaylistRow(row.uid, row.name, row.songs + odd, row.times.copy(at = row.times.at + 10))))
        a.playlists.rename(p.uid, "Trip")
        assertEquals(mapOf("Trip" to listOf("3", "2")), a.lists)
        assertEquals("new:1", a.playlists.unsent().single().songs.last().key)
        assertNotNull(Playlists.tidy("x".repeat(300)).takeIf { it.length == 100 })
    }

    @Test fun bigLibrariesGoInParts() {
        val rows = (1..1200).toList()
        assertEquals(listOf(500, 500, 200), LibrarySync.parts(rows, 500) { JSONObject().put("n", it) }.map { it.size })
        assertEquals(3, LibrarySync.parts(listOf("a", "b", "c"), 500, bytes = 1000) { JSONObject().put("n", it.repeat(700)) }.size)
        assertEquals("Artist - Song 1", Saver.name(song("1")))
    }
}
