package io.github.radianceadm.music.sync

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import io.github.radianceadm.music.App
import io.github.radianceadm.music.data.Found
import io.github.radianceadm.music.feedback.Account
import io.github.radianceadm.music.feedback.Feedback
import io.github.radianceadm.music.feedback.GoogleSignIn
import io.github.radianceadm.music.feedback.Refused
import io.github.radianceadm.music.feedback.SignInCancelled
import io.github.radianceadm.music.model.OnServer
import io.github.radianceadm.music.model.Source
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.net.Connectivity
import io.github.radianceadm.music.net.Errors
import io.github.radianceadm.music.server.Servers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** How syncing is, for Settings → Account. */
sealed interface SyncState {
    /** Signed out, or signed in for the ratings alone: nothing is sent. */
    data object Off : SyncState
    /** Google's sign-in is showing. */
    data object SigningIn : SyncState
    data object Working : SyncState
    /** Offline: the changes here wait. */
    data object Waiting : SyncState
    /** The same as the account at [atMs] (0: not yet); [left]: changes it wouldn't take. */
    data class Synced(val atMs: Long, val left: Int = 0) : SyncState
    /** It didn't go, and why, in plain words; it's tried again by itself. */
    data class Problem(val words: String) : SyncState
}

/**
 * Liked Songs and playlists on your Radiance account, the same on every device (radiance-music#1757): synced when the
 * app opens or comes back to the front, a moment after a change, when the phone is back online, and every five
 * minutes while the app is open. The work itself is [LibrarySync]; this is when, and who's signed in (the ratings'
 * sign-in, [Account]: one for both).
 */
object Sync {
    private val _state = MutableStateFlow<SyncState>(SyncState.Off)
    val state: StateFlow<SyncState> = _state

    /** Asked to sync: true, now; false, once the changes settle. */
    private val asks = MutableSharedFlow<Boolean>(replay = 0, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    @Volatile private var open = false
    private lateinit var app: App
    private lateinit var work: LibrarySync
    private val memory get() = app.library.memory

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(app: App) {
        this.app = app
        work = LibrarySync(app.library, app.playlists, Feedback.api, ::details)
        if (memory.on) _state.value = SyncState.Synced(memory.syncedAt)
        app.library.changed = { ask() }
        app.playlists.changed = { ask() }
        app.scope.launch {
            asks.collectLatest { now ->
                if (!now) delay(SETTLE_MS)
                withContext(NonCancellable) { once() } // a change meanwhile: another go after this one
            }
        }
        app.scope.launch { Connectivity.online.drop(1).filter { it }.collect { ask() } }
        app.scope.launch {
            while (true) {
                delay(EVERY_MS)
                if (open) ask()
            }
        }
    }

    /** The app came to the front, or left it (what changed goes up at once, while there's still time). */
    fun shown(open: Boolean) {
        this.open = open
        ask(now = true)
    }

    private fun ask(now: Boolean = false) {
        if (::app.isInitialized && memory.on) asks.tryEmit(now)
    }

    /** Sync now (Settings): also what the account wouldn't take before. */
    fun now() {
        work.forgive()
        ask(now = true)
    }

    /** Signs in with Google if needed (over [activity]), and syncs from then on. */
    fun turnOn(activity: Context) {
        if (_state.value is SyncState.SigningIn) return
        app.scope.launch {
            Account.load(app)
            if (Account.get() == null) {
                _state.value = SyncState.SigningIn
                try {
                    val id = withContext(Dispatchers.Main) { GoogleSignIn.idToken(activity, Feedback.WEB_CLIENT_ID) }
                    Account.put(Feedback.api.google(id))
                } catch (e: SignInCancelled) {
                    _state.value = SyncState.Off
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = SyncState.Problem(if (e is Refused.NotReady) "Sign-in isn't ready yet on our side. Try again later." else Errors.say(e))
                    return@launch
                }
            }
            memory.on = true
            ask(now = true)
        }
    }

    /** Signs this phone out: the lists stay here as they are, and on the account. */
    fun signOut() = Feedback.signOut(app)

    /** The sign-in is gone (signed out here, or from elsewhere): nothing more is sent. */
    fun signedOut() {
        if (!::app.isInitialized) return
        memory.on = false
        _state.value = SyncState.Off
    }

    private suspend fun once() {
        if (!memory.on) return
        Account.load(app)
        val saved = Account.get() ?: return signedOut()
        if (!Connectivity.online.value) {
            _state.value = SyncState.Waiting
            return
        }
        _state.value = SyncState.Working
        try {
            if (app.library.undated()) app.library.date(runCatching { Found.dates(app) }.getOrDefault(emptyMap()))
            work.account(Memory.digest(saved.email))
            val done = work.run(saved.token)
            app.synced(done)
            if (!memory.on) return // signed out meanwhile
            if (done.problem == null) memory.syncedAt = System.currentTimeMillis()
            _state.value = done.problem?.let { SyncState.Problem(it) } ?: SyncState.Synced(memory.syncedAt, done.left)
        } catch (e: Refused.SignedOut) {
            if (Account.get()?.token != saved.token) return // signed out (or in again) here meanwhile
            Account.clear()
            memory.on = false
            _state.value = SyncState.Problem("You've been signed out. Sign in again to keep syncing: your lists are still here.")
        } catch (e: Exception) {
            Log.w("radiance-sync", "didn't sync: ${e.javaClass.simpleName}")
            if (!memory.on) return
            _state.value = if (Errors.offline(e)) SyncState.Waiting else SyncState.Problem(Errors.say(e))
            if (e is Refused.TooMany) app.scope.launch {
                delay((e.waitSeconds ?: 60) * 1000)
                ask()
            }
        }
    }

    /** A song's details for the account; a server's song says which server it's on. */
    fun details(t: Track): JSONObject =
        Details.of(t, if (t.source == Source.SERVER) Servers.of(t)?.let { OnServer(it.id, it.name) } ?: t.server else null)

    /** For the tests' pictures. */
    @VisibleForTesting
    fun pretend(s: SyncState) {
        _state.value = s
    }

    private const val SETTLE_MS = 2_000L
    private const val EVERY_MS = 5 * 60_000L
}
