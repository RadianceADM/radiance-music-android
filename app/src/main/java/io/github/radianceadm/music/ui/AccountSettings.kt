package io.github.radianceadm.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.radianceadm.music.App
import io.github.radianceadm.music.feedback.Account
import io.github.radianceadm.music.sync.Sync
import io.github.radianceadm.music.sync.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Settings → Account: your Radiance account, which keeps Liked Songs and playlists the same on every device. */
@Composable
fun AccountGroup() {
    val context = LocalContext.current
    val state by Sync.state.collectAsState()
    val me by Account.me.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Account.load(App.instance) } }
    // "2 min ago" goes on by itself
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    SettingsGroup("Account") {
        AccountCard(me, state, now, onSignIn = { Sync.turnOn(context) }, onSync = { Sync.now() }, onSignOut = { Sync.signOut() })
    }
}

/** The account as it is ([me]: signed in, if only for the ratings). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountCard(me: Account.Me?, state: SyncState, now: Long, onSignIn: () -> Unit, onSync: () -> Unit, onSignOut: () -> Unit) {
    val busy = state is SyncState.Working || state is SyncState.SigningIn
    val on = me != null && state !is SyncState.Off
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AccountCircle, null, tint = Brand.Orange, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(me?.let { it.name.ifBlank { it.email } } ?: "Your songs on every device", color = Color.White, style = MaterialTheme.typography.titleMedium)
                if (me != null && me.name.isNotBlank()) Text(me.email, color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
            }
            if (busy) CircularProgressIndicator(color = Brand.Orange, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        Text(
            accountWords(me != null, state, now),
            color = if (state is SyncState.Problem) Brand.Glow else Brand.Dim,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 10.dp),
        )
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                me == null -> Button(onClick = onSignIn, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.Orange)) { Labeled(Icons.AutoMirrored.Rounded.Login, "Sign in with Google", oneLine = true) }
                on -> FilledTonalButton(onClick = onSync, enabled = !busy, colors = tonal()) { Labeled(Icons.Rounded.Sync, "Sync now", oneLine = true) }
                else -> Button(onClick = onSignIn, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.Orange)) { Labeled(Icons.Rounded.Sync, "Sync my songs", oneLine = true) }
            }
            if (me != null) FilledTonalButton(onClick = onSignOut, colors = tonal()) { Labeled(Icons.AutoMirrored.Rounded.Logout, "Sign out", oneLine = true) }
        }
    }
}

/** How it is, in plain words. */
internal fun accountWords(signedIn: Boolean, state: SyncState, now: Long): String = when (state) {
    is SyncState.Problem -> state.words
    SyncState.SigningIn -> "Signing in…"
    SyncState.Working -> "Syncing Liked Songs and playlists…"
    SyncState.Waiting -> "Waiting for internet. What you change here goes up when you're back online."
    SyncState.Off -> if (signedIn) "Keep your Liked Songs and playlists on every device you sign in on." else "Sign in to keep your Liked Songs and playlists on every device."
    is SyncState.Synced -> when {
        state.atMs <= 0 -> "Not synced yet."
        state.left == 1 -> "Synced ${ago(now - state.atMs)}. One change couldn't be synced: it stays on this phone."
        state.left > 1 -> "Synced ${ago(now - state.atMs)}. ${state.left} changes couldn't be synced: they stay on this phone."
        else -> "Synced ${ago(now - state.atMs)}"
    }
}

/** "just now", "2 min ago", "3 hours ago", "5 days ago". */
internal fun ago(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 120 -> "an hour ago"
        min < 24 * 60 -> "${min / 60} hours ago"
        min < 48 * 60 -> "yesterday"
        else -> "${min / (24 * 60)} days ago"
    }
}
