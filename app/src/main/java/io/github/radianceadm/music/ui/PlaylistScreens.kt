package io.github.radianceadm.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.radianceadm.music.App
import io.github.radianceadm.music.data.Playlists
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.sync.PlaylistRow
import kotlinx.coroutines.launch

/*
 * Playlists on the phone, as the computer app has them (radiance-music#1757): Library's pill beside Liked Songs. Made,
 * renamed, deleted, songs added from any song's menu, taken out and put in order; on every device once you sign in.
 */

private fun count(n: Int) = "$n song${if (n == 1) "" else "s"}"

/** Library's Playlists: the list of them under [header], or the one [opened] (its uid). */
@Composable
fun PlaylistsPage(pad: PaddingValues, header: @Composable () -> Unit, opened: String?, onOpen: (String?) -> Unit) {
    val all by App.instance.playlists.all.collectAsState()
    val now = opened?.let { id -> all.firstOrNull { it.uid == id } }
    // deleted, here or on another device: back to the list
    LaunchedEffect(opened, now == null) { if (opened != null && now == null) onOpen(null) }
    BackHandler(enabled = now != null) { onOpen(null) }
    AnimatedContent(
        targetState = now,
        transitionSpec = { fadeIn(Motion.enter(Motion.PAGE)) togetherWith fadeOut(Motion.exit(Motion.PAGE * 8 / 10)) },
        contentKey = { it?.uid },
        label = "playlist",
    ) { p ->
        if (p == null) PlaylistList(pad, all, header, onOpen) else PlaylistSongs(pad, p, onBack = { onOpen(null) })
    }
}

@Composable
private fun PlaylistList(pad: PaddingValues, all: List<PlaylistRow>, header: @Composable () -> Unit, onOpen: (String?) -> Unit) {
    var making by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 12.dp)) {
        item { header() }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) {
                BigButton(Icons.Rounded.Add, "New playlist", true, Modifier.weight(1f)) { making = true }
            }
        }
        if (all.isEmpty()) item { Note("No playlists yet. Make one here, or hold any song and pick Add to a playlist.") }
        items(all, key = { it.uid }) { p -> PlaylistLine(p) { onOpen(p.uid) } }
    }
    if (making) NameDialog("New playlist", "", "Make it", onDone = { making = false }) { name -> make(name, null)?.let { onOpen(it.uid) } }
}

@Composable
private fun PlaylistLine(p: PlaylistRow, note: String = count(p.tracks.size), enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(p.tracks.firstNotNullOfOrNull { pictureOf(it) }, 54.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, color = if (enabled) Color.White else Brand.Dim, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** One playlist: Play and Shuffle, its songs in its order; ⋯ to rename it, put it in order or delete it. */
@Composable
private fun PlaylistSongs(pad: PaddingValues, p: PlaylistRow, onBack: () -> Unit) {
    val hub = App.instance.player
    val lists = App.instance.playlists
    val lib = App.instance.library
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var ordering by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = ordering) { ordering = false }
    val list = rememberLazyListState()
    val drag = remember(p.uid) { Dragging() }
    // the songs as shown: as the playlist has them, or as they're being dragged
    val songs = drag.order ?: p.tracks
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 12.dp)) {
        item(key = "top") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Playlists", tint = Color.White) }
                Text("Playlists", color = Brand.Dim, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (ordering) TextButton(onClick = { ordering = false }) { Labeled(Icons.Rounded.Check, "Done", Brand.Orange) }
                else Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "More for “${p.name}”", tint = Color.White) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Brand.Card) {
                        DropdownMenuItem(text = { Text("Rename…") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; renaming = true })
                        if (p.tracks.isNotEmpty()) DropdownMenuItem(text = { Text("Change the order") }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) }, onClick = { menu = false; ordering = true })
                        DropdownMenuItem(text = { Text("Delete…") }, leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) }, onClick = { menu = false; deleting = true })
                    }
                }
            }
        }
        item(key = "name") {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(if (ordering) "Drag a song by its handle, or take it out" else count(p.tracks.size), color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!ordering) item(key = "play") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(Icons.Rounded.PlayArrow, "Play", p.tracks.isNotEmpty(), Modifier.weight(1f)) { hub.play(p.tracks, 0) }
                BigButton(Icons.Rounded.Shuffle, "Shuffle", p.tracks.isNotEmpty(), Modifier.weight(1f)) { hub.play(p.tracks.shuffled(), 0) }
            }
        }
        if (p.tracks.isEmpty()) item(key = "none") { Note("Nothing here yet. Hold any song and pick Add to a playlist.") }
        itemsIndexed(songs, key = { _, t -> t.key }) { i, t ->
            if (!ordering) Box(Modifier.padding(horizontal = 8.dp)) {
                TrackRow(lib.best(t), onPlay = { hub.play(p.tracks, i) }, more = { close ->
                    DropdownMenuItem(text = { Text("Take out of this playlist") }, onClick = { lists.remove(p.uid, t.key); close() })
                })
            } else {
                val held = drag.key == t.key
                val keys by rememberUpdatedState(songs.map { it.key })
                val haptic = LocalHapticFeedback.current
                val scope = rememberCoroutineScope()
                fun step(by: Int): Boolean {
                    val at = keys.indexOf(t.key)
                    if (at + by !in keys.indices) return false
                    return lists.order(p.uid, keys.toMutableList().apply { add(at + by, removeAt(at)) })
                }
                Row(
                    (if (held) Modifier.zIndex(1f).graphicsLayer { translationY = drag.off(list.layoutInfo) } else Modifier.animateItem(fadeInSpec = null, placementSpec = Motion.calm(), fadeOutSpec = null))
                        .fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { lists.remove(p.uid, t.key) }) { Icon(Icons.Rounded.RemoveCircleOutline, "Take “${t.title}” out", tint = Brand.Heart) }
                    Artwork(pictureOf(t), 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.byline(), style = MaterialTheme.typography.bodyMedium, color = Brand.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(48.dp)
                            // without dragging (TalkBack): moved a place at a time
                            .semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { step(-1) },
                                    CustomAccessibilityAction("Move down") { step(1) },
                                )
                            }
                            .pointerInput(t.key, p.uid) {
                                detectDragGestures(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        drag.start(t.key, p.tracks, list.layoutInfo)
                                    },
                                    onDrag = { change, d ->
                                        change.consume()
                                        val edge = drag.move(d.y, list.layoutInfo)
                                        if (edge != 0f) scope.launch { list.scrollBy(edge) } // the song stays under the finger, the list moves under it
                                    },
                                    onDragEnd = {
                                        drag.order?.let { lists.order(p.uid, it.map { s -> s.key }) }
                                        drag.end()
                                    },
                                    onDragCancel = { drag.end() },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.DragHandle, "Move “${t.title}”", tint = Brand.Dim) }
                }
            }
        }
    }
    if (renaming) NameDialog("Rename playlist", p.name, "Rename", onDone = { renaming = false }) { lists.rename(p.uid, it) }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        containerColor = Brand.Sheet,
        title = { Text("Delete “${p.name}”?") },
        text = { Text("It goes from all your devices. Its songs stay in Liked Songs if you liked them.", color = Brand.Dim) },
        confirmButton = {
            Button(onClick = { deleting = false; onBack(); lists.delete(p.uid) }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Heart, contentColor = Color.White)) { Labeled(Icons.Rounded.DeleteOutline, "Delete") }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Labeled(Icons.Rounded.Close, "Keep it", Brand.Dim) } },
    )
}

/** A song being dragged to another place: which, where it's held on the screen, and the order meanwhile. */
private class Dragging {
    var key by mutableStateOf<String?>(null)
        private set
    var order by mutableStateOf<List<Track>?>(null)
        private set
    /** Its top, under the finger (as the list measures its rows). */
    private var top by mutableFloatStateOf(0f)
    /** The list's rows before the first song. */
    private var head = 0

    private fun LazyListLayoutInfo.held(): LazyListItemInfo? = visibleItemsInfo.firstOrNull { it.key == key }

    fun start(key: String, songs: List<Track>, info: LazyListLayoutInfo) {
        this.key = key
        val me = info.held() ?: return end()
        top = me.offset.toFloat()
        head = me.index - songs.indexOfFirst { it.key == key }
        order = songs
    }

    /** How far it's drawn from its row's own place. */
    fun off(info: LazyListLayoutInfo): Float = info.held()?.let { top - it.offset } ?: 0f

    /** Moved [dy] more: changes places with the song under its middle. How far to scroll, at an edge of the screen. */
    fun move(dy: Float, info: LazyListLayoutInfo): Float {
        top += dy
        val now = order ?: return 0f
        val me = info.held() ?: return 0f
        val from = now.indexOfFirst { it.key == key }
        // the last change isn't laid out yet: the next move looks again
        if (me.index != head + from) return 0f
        val middle = top + me.size / 2f
        val over = info.visibleItemsInfo.firstOrNull { it.index != me.index && it.index - head in now.indices && middle >= it.offset && middle < it.offset + it.size }
        if (over != null) order = now.toMutableList().apply { add(over.index - head, removeAt(from)) }
        return when {
            dy < 0 && top < info.viewportStartOffset + me.size -> -me.size / 6f
            dy > 0 && top + me.size > info.viewportEndOffset - info.afterContentPadding -> me.size / 6f
            else -> 0f
        }
    }

    fun end() {
        key = null
        order = null
    }
}

/** A song's "Add to a playlist": a new one, or one of yours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(t: Track, onDismiss: () -> Unit) {
    var making by rememberSaveable { mutableStateOf(false) }
    if (making) NameDialog("New playlist", "", "Make it", onDone = onDismiss) { name -> make(name, t)?.let { App.instance.tell(Notice("Added “${t.title}” to “${it.name}”.")) } }
    else ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Sheet) {
        AddToPlaylist(t, onNew = { making = true }, onDone = onDismiss)
    }
}

/** The sheet, inside. */
@Composable
fun AddToPlaylist(t: Track, onNew: () -> Unit, onDone: () -> Unit) {
    val all by App.instance.playlists.all.collectAsState()
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Text("Add “${t.title}” to", color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
        SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "New playlist") { onNew() }
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(all, key = { it.uid }) { p ->
                val there = p.songs.any { it.key == t.key }
                PlaylistLine(p, if (there) "It's there already" else count(p.tracks.size), enabled = !there) {
                    App.instance.tell(
                        if (App.instance.playlists.add(p.uid, t)) Notice("Added “${t.title}” to “${p.name}”.")
                        else Notice("“${p.name}” is full: a playlist holds up to 5,000 songs."),
                    )
                    onDone()
                }
            }
        }
    }
}

private fun make(name: String, first: Track?): PlaylistRow? = App.instance.playlists.create(name, first).also {
    if (it == null) App.instance.tell(Notice("You have ${Playlists.MOST} playlists already, the most there can be. Delete one to make another."))
}

/** Asks for a playlist's name. */
@Composable
private fun NameDialog(title: String, was: String, does: String, onDone: () -> Unit, onName: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(was) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ok = Playlists.tidy(name).isNotEmpty()
    fun go() {
        if (!ok) return
        onDone()
        onName(name)
    }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Brand.Sheet,
        title = { Text(title) },
        text = {
            TextField(
                value = name,
                onValueChange = { name = it.take(Playlists.LONGEST_NAME) },
                placeholder = { Text("Its name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { go() }),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = Brand.Card, unfocusedContainerColor = Brand.Card),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).focusRequester(focus),
            )
        },
        confirmButton = { Button(onClick = { go() }, enabled = ok, colors = ButtonDefaults.buttonColors(containerColor = Brand.Orange)) { Labeled(Icons.Rounded.Check, does) } },
        dismissButton = { TextButton(onClick = onDone) { Labeled(Icons.Rounded.Close, "Cancel", Brand.Dim) } },
    )
}
