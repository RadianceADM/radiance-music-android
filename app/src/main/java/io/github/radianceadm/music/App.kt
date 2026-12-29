package io.github.radianceadm.music

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.radianceadm.music.data.Found
import io.github.radianceadm.music.data.Import
import io.github.radianceadm.music.data.Library
import io.github.radianceadm.music.data.Playlists
import io.github.radianceadm.music.data.Saver
import io.github.radianceadm.music.data.Videos
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.net.Connectivity
import io.github.radianceadm.music.net.Errors
import io.github.radianceadm.music.net.Http
import io.github.radianceadm.music.server.Party
import io.github.radianceadm.music.server.Servers
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import io.github.radianceadm.music.net.NewPipeDownloader
import io.github.radianceadm.music.play.Effects
import io.github.radianceadm.music.play.Mixer
import io.github.radianceadm.music.play.PlayerHub
import io.github.radianceadm.music.share.Session
import io.github.radianceadm.music.split.Setup
import io.github.radianceadm.music.split.Splits
import io.github.radianceadm.music.sync.LibrarySync
import io.github.radianceadm.music.sync.Sync
import io.github.radianceadm.music.ui.Notice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.Localization

class App : Application(), SingletonImageLoader.Factory {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var library: Library
    lateinit var playlists: Playlists
    lateinit var player: PlayerHub
    lateinit var mixer: Mixer
    lateinit var splits: Splits
    lateinit var share: Session
    /** The listening party this phone is in (on a server you joined), or none. */
    lateinit var party: Party
    /** The Share songs sheet, open (for these songs; null: Liked Songs), or not. */
    val shareOpen = MutableStateFlow<ShareAsk?>(null)
    /** The song to put in a playlist (the sheet asking which is open), or none. */
    val addTo = MutableStateFlow<Track?>(null)

    /** The start's splash has shown (once a process: a cold start). Notices wait for it. */
    var splashed by mutableStateOf(false)

    private val saving = Mutex()
    private val _status = MutableStateFlow<String?>(null)
    /** What's being saved now ("Saving “Song”…"), or null. */
    val status: StateFlow<String?> = _status

    // notices waiting for the screen (kept while the app is away; the oldest go past a few)
    private val _notices = Channel<Notice>(8, BufferOverflow.DROP_OLDEST)
    /** What to tell you, one at a time (the screen shows them: Notices). */
    val notices: Flow<Notice> = _notices.receiveAsFlow()

    /** Tells you [n] (a notice at the top of the screen, in place of a toast). */
    fun tell(n: Notice) {
        _notices.trySend(n)
    }

    /** "You're offline" said once while it lasts (not once a song). */
    @Volatile private var toldOffline = false
    private var missing: Job? = null
    @Volatile private var again = false
    /** When the songs not saved yet were last gone through (elapsedRealtime). */
    @Volatile private var triedAt = 0L

    override fun onCreate() {
        super.onCreate()
        instance = this
        NewPipe.init(NewPipeDownloader(), Localization("en", "US"))
        Connectivity.start(this) // online or not, watched from now
        Servers.load(this) // the Radiance Music Servers you joined (their keys go with what's asked of them)
        Effects.load(this)
        io.github.radianceadm.music.ui.Looks.load(this) // True Black or Stone
        library = Library(this)
        playlists = Playlists(this, library.memory, Sync::details)
        player = PlayerHub(this)
        mixer = Mixer(this)
        splits = Splits(this)
        io.github.radianceadm.music.split.Ahead(this).start() // karaoke on: the song playing and the next one get split (android#20)
        io.github.radianceadm.music.split.SplitLiked(this).start() // every liked song split by itself once it's saved
        io.github.radianceadm.music.server.ServerUploads.start(this) // songs split here go up to the servers you joined (they wait while away)
        share = Session(this)
        party = Party(this)
        saveMissing()
        sharpenCovers()
        fillGenres()
        Sync.start(this) // Liked Songs and playlists on your account, once you ask for it (Settings)
        // on Wi-Fi: the songs liked on your other devices are saved now
        scope.launch { Connectivity.unmetered.drop(1).filter { it }.collect { saveMissing() } }
        // no music videos on the phone (owner, 2026-11-08, android#32): the ones kept before go by themselves
        scope.launch(Dispatchers.IO) { runCatching { Videos.forget(this@App) }.onFailure { android.util.Log.w("radiance-videos", "couldn't delete the kept videos", it) } }
        // back online: liked songs that couldn't be saved meanwhile are saved now
        scope.launch {
            Connectivity.online.drop(1).filter { it }.collect {
                toldOffline = false
                saveMissing()
                sharpenCovers()
                fillGenres()
            }
        }
        Setup.check(this) // the splitter's model here or not (it downloads once the app opens: MainActivity)
        io.github.radianceadm.music.update.Updates.atStart(this) // a newer version out? (over the air)
    }

    /** Like it, save it: liked now, saved in the background (one song at a time). */
    fun like(t: Track) {
        library.like(t)
        scope.launch { saveOne(t) }
        fillGenres()
    }

    fun unlike(t: Track) {
        library.unlike(t)
        // not split by itself any more (the song playing with karaoke on still is: Ahead)
        if (player.current.value?.key != t.key) splits.remove(t.key)
    }

    /**
     * What your other devices changed, here now (Sync): the songs liked there are saved (on Wi-Fi), the ones unliked
     * there aren't split by themselves any more. Their files stay in Music/Radiance Music, as when you unlike here.
     */
    suspend fun synced(done: LibrarySync.Done) {
        for (t in done.removed) if (player.current.value?.key != t.key) splits.remove(t.key)
        if (done.linked.isNotEmpty()) scope.launch {
            for (t in done.linked) {
                runCatching { Saver.cover(this@App, t) }
                runCatching { Saver.lyrics(this@App, t) }
            }
        }
        if (done.added.isNotEmpty()) {
            saveMissing()
            fillGenres()
        } else if (SystemClock.elapsedRealtime() - triedAt > TRY_AGAIN_MS) {
            saveMissing() // one that couldn't be saved then (it didn't answer, say): tried again, not at every sync
        }
    }

    /** Like it and wait for it to be saved (a server's song, Save): saved or not (why: told). */
    suspend fun saveLiked(t: Track): Boolean {
        library.like(t)
        return saveOne(t)
    }

    private suspend fun saveOne(t: Track): Boolean = saving.withLock {
        val now = library.best(t)
        if (!library.isLiked(t.key)) return@withLock false
        // the song is in the library as soon as it's here (a split waiting for it starts then, not after its cover and lyrics)
        val done = runCatching { Saver.save(this, now, { _status.value = it }, { song -> library.update(song) }) }
            .onSuccess { saved ->
                library.update(saved)
                withContext(Dispatchers.Main) { player.refresh(saved) }
            }
            // (one liked on another device: nobody's waiting for it here, and it's tried again)
            .onFailure { e -> if (library.isAway(t.key)) android.util.Log.w("radiance-save", "couldn't save a synced song yet", e) else couldntSave(t, e) }
        _status.value = null
        done.isSuccess
    }

    /** A liked song that couldn't be saved: why, in plain words. Offline, that's said once, and it's saved when you're back. */
    private fun couldntSave(t: Track, e: Throwable) {
        if (Errors.offline(e)) {
            if (!toldOffline) tell(Notice("You're offline. Liked songs are saved when you're back online.", Notice.connect()))
            toldOffline = true
        } else {
            // a server's song: why that server didn't send it ("Bassi's server isn't answering…")
            val why = Servers.of(t)?.let { Errors.server(e, it.name) } ?: Errors.say(e)
            tell(Notice("Couldn't save “${t.title}”. $why", Notice.retry { scope.launch { saveOne(t) } }))
        }
    }

    /** Your library from the computer, read into Liked Songs (once it's copied; see Import). */
    fun importLibrary() {
        scope.launch {
            val n = runCatching { saving.withLock { Import.run(this@App, library) } }
            tell(n.fold({ Notice("Your library from the computer: $it songs in Liked Songs.") }, { Notice("Couldn't read your library. ${Errors.say(it)}", Notice.retry { importLibrary() }) }))
        }
    }

    private var finding: Job? = null

    /**
     * The songs saved in Music/Radiance Music back into Liked Songs (see Found): by itself
     * each time the app opens ([auto]; after the app was uninstalled, say), with nothing to
     * do for you (owner, 2026-11-06: "ayaw ko na ipagawa yang mga ganyang bagay sa mga
     * user"), or from Settings any time.
     */
    fun findSaved(auto: Boolean) {
        if (finding?.isActive == true) return
        if (auto && Import.waiting(this)) return
        finding = scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    Found.run(this@App, library, everything = !auto) { done, of -> if (of > 0) _status.value = "Bringing back your saved songs · $done of $of" }
                }
            }
            _status.value = null
            r.onSuccess { (back, of) ->
                when {
                    of == 0 -> if (!auto) tell(Notice("All the songs in Music/Radiance Music are in Liked Songs."))
                    back == of -> tell(Notice("$back songs from Music/Radiance Music are back in Liked Songs."))
                    auto -> if (back > 0) tell(Notice("$back songs from Music/Radiance Music are back in Liked Songs. The rest come back by themselves later."))
                    else -> tell(Notice("$back of $of songs from Music/Radiance Music are back in Liked Songs. The rest come back by themselves later.", Notice.retry { findSaved(false) }))
                }
            }.onFailure {
                android.util.Log.w("radiance-found", "couldn't bring back the saved songs", it)
                if (!auto) tell(Notice("Couldn't bring back your saved songs. ${Errors.say(it)}", Notice.retry { findSaved(false) }))
            }
        }
    }

    /** Liked songs not saved yet (the app closed meanwhile, or offline): saved now (one go at a time; asked again meanwhile, it goes round once more). */
    private fun saveMissing() {
        again = true
        if (missing?.isActive == true) return
        missing = scope.launch {
            while (again) {
                again = false
                // songs already in Music/Radiance Music (saved before, unliked, liked again elsewhere) aren't downloaded twice
                runCatching { Found.link(this@App, library) }.onFailure { android.util.Log.w("radiance-found", "couldn't look for saved songs", it) }
                for (t in library.liked.value.filter { it.file == null }) {
                    if (Servers.away(t)) continue // on a server this phone hasn't joined
                    if (library.isAway(t.key) && !Connectivity.unmetered.value) continue // on Wi-Fi
                    saveOne(t)
                }
                triedAt = SystemClock.elapsedRealtime()
            }
        }
    }

    private var genresJob: Job? = null

    /**
     * Liked songs' genres (and an album for those without one) looked up, one at a time, gently, in the background
     * (Deezer, as the computer app): Library's Albums and Genres and Home's rows fill in as they come (android#38).
     */
    private fun fillGenres() {
        if (genresJob?.isActive == true || !Connectivity.online.value) return
        genresJob = scope.launch(Dispatchers.IO) {
            while (true) {
                val todo = library.liked.value.filter { it.genres == null }
                if (todo.isEmpty()) break
                var answered = 0
                for (t in todo) {
                    kotlinx.coroutines.delay(250)
                    val found = runCatching { io.github.radianceadm.music.source.Genres.lookup(t) }.getOrNull() ?: continue // couldn't ask: later
                    answered++
                    library.update(library.best(t).let { now -> now.copy(genres = found.genres, album = now.album.ifEmpty { found.album.orEmpty() }) })
                }
                if (answered == 0) break // nothing answered (offline): at the next start, or back online
            }
        }
    }

    private var sharpening: Job? = null

    /** Liked songs' covers kept small before (YouTube Music's 120 px): fetched again big, quietly, one at a time. */
    private fun sharpenCovers() {
        if (sharpening?.isActive == true || !Connectivity.online.value) return
        sharpening = scope.launch(Dispatchers.IO) {
            for (t in library.liked.value) {
                val f = Saver.coverFile(this@App, t)
                if (f.exists() && io.github.radianceadm.music.source.Art.grows(t.art) && Saver.small(f)) runCatching { Saver.cover(this@App, t) }
            }
        }
    }

    /** Pictures (covers) come through Http's client: a server's covers get this phone's key with them. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components {
            add(io.github.radianceadm.music.source.Art.Sizing) // each cover at the size it's drawn (a row small, Now Playing big)
            add(OkHttpNetworkFetcherFactory(callFactory = { Http.client }))
        }.build()

    /** Songs to share (null: Liked Songs); [scan]: straight to reading another's QR. */
    data class ShareAsk(val songs: List<Track>?, val scan: Boolean = false)

    companion object {
        lateinit var instance: App

        /** Songs that couldn't be saved are tried again with a sync, this long after the last go. */
        private const val TRY_AGAIN_MS = 30 * 60_000L
    }
}
