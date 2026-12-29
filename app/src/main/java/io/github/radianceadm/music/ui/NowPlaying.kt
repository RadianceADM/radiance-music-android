package io.github.radianceadm.music.ui

import androidx.compose.animation.togetherWith
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.AutoFixOff
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.unit.DpSize
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import io.github.radianceadm.music.App
import io.github.radianceadm.music.data.Saver
import io.github.radianceadm.music.model.Track
import io.github.radianceadm.music.model.clock
import io.github.radianceadm.music.net.Connectivity
import io.github.radianceadm.music.play.Effects
import io.github.radianceadm.music.source.Line
import io.github.radianceadm.music.source.Lyrics
import io.github.radianceadm.music.server.Servers
import io.github.radianceadm.music.server.ServerSongs
import io.github.radianceadm.music.play.Mixer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import io.github.radianceadm.music.split.Model
import io.github.radianceadm.music.split.Setup
import io.github.radianceadm.music.split.SplitService
import io.github.radianceadm.music.split.Splits
import io.github.radianceadm.music.split.Splitter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The art's own colours, blurred, flowing like a lava lamp: the whole cover
 * slowly turning, with soft patches of it wandering over it.
 */
@Composable
fun Backdrop(art: String?) {
    val flow = rememberInfiniteTransition(label = "flow")
    val turn by flow.animateFloat(0f, 360f, infiniteRepeatable(tween(120_000, easing = LinearEasing)), label = "turn")
    val drift by flow.animateFloat(-1f, 1f, infiniteRepeatable(tween(11_000), RepeatMode.Reverse), label = "drift")
    val sway by flow.animateFloat(-1f, 1f, infiniteRepeatable(tween(13_000), RepeatMode.Reverse), label = "sway")
    val soft = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    BoxWithConstraints(Modifier.fillMaxSize().background(Brand.Sheet)) {
        val side = maxOf(maxWidth, maxHeight)
        if (!art.isNullOrEmpty()) {
            AsyncImage(
                art, null, contentScale = ContentScale.Crop,
                modifier = Modifier.align(Alignment.Center).size(side * 1.15f).graphicsLayer { rotationZ = turn }.then(if (soft) Modifier.blur(80.dp) else Modifier),
            )
            AsyncImage(
                art, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(side * 0.7f).offset(x = maxWidth * (0.05f + 0.12f * drift), y = maxHeight * (0.08f + 0.1f * sway))
                    .graphicsLayer { rotationZ = -turn * 1.6f; alpha = 0.75f }.clip(CircleShape).then(if (soft) Modifier.blur(70.dp) else Modifier),
            )
            AsyncImage(
                art, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(side * 0.6f).offset(x = maxWidth * (0.4f - 0.1f * sway), y = maxHeight * (0.55f + 0.08f * drift))
                    .graphicsLayer { rotationZ = turn * 1.3f + 90f; alpha = 0.7f }.clip(CircleShape).then(if (soft) Modifier.blur(70.dp) else Modifier),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (soft) 0.3f else 0.6f), Color.Black.copy(alpha = 0.7f)))))
    }
}

/** The song's place now, a few times a second. */
@Composable
private fun rememberPosition(): Pair<Long, Long> {
    val hub = App.instance.player
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            position = hub.position
            duration = hub.duration
            delay(200)
        }
    }
    return position to duration
}

/**
 * Now Playing, as Apple Music's (owner, 2026-10-31): the cover big, a little smaller
 * while paused; swipe it left or right for the next or previous song, and down to
 * close. Under it the song, a thin white bar, white controls, and a row of Lyrics
 * (a quote bubble), Karaoke (the mic, as Apple Music Sing's: android#20), Mixer,
 * Share and Queue. With lyrics on, the cover goes small at the top beside the song.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val hub = App.instance.player
    val current by hub.current.collectAsState()
    val playing by hub.playing.collectAsState()
    val loading by hub.buffering.collectAsState()
    val problem by hub.problem.collectAsState()
    val around by hub.around.collectAsState()
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<List<String>?>(null) } // open, with the lines to start with
    var showMixer by remember { mutableStateOf(false) }
    val mixable by App.instance.mixer.available.collectAsState()
    val t = current
    val (position, duration) = rememberPosition()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // pulled down (from the top or the cover): far enough closes it
    val pull = remember { Animatable(0f) }
    val pulled = { dy: Float -> scope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(0f)) }; Unit }
    val let = { velocity: Float ->
        scope.launch {
            if (pull.value > with(density) { 140.dp.toPx() } || velocity > 1800f) onClose() else pull.animateTo(0f, spring(dampingRatio = 0.8f))
        }
        Unit
    }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { translationY = pull.value }.clip(RoundedCornerShape(if (pull.value > 1f) 28.dp else 0.dp)), contentAlignment = Alignment.TopCenter) {
        // wider than tall from 600 dp (a tablet or a phone on its side, a car's stereo): the cover beside the
        // controls. Upright: the phone's column, on a tablet no wider than reads well (Fit)
        val wide = Fit.wide(maxWidth)
        val side = Fit.sideBySide(maxWidth, maxHeight)
        val lyricsOn = t != null && showLyrics
        val songActions: @Composable (Track) -> Unit = { s ->
            Heart(s)
            More(s, onShare = { sharing = emptyList() }, onMixer = { showMixer = true })
        }
        val controls: @Composable () -> Unit = {
            Scrubber(position, duration, t) { hub.seek((it * duration).toLong()) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { hub.previous() }, modifier = Modifier.size(72.dp)) { Icon(Icons.Rounded.FastRewind, "Previous", tint = Color.White, modifier = Modifier.size(44.dp)) }
                IconButton(onClick = { hub.toggle() }, modifier = Modifier.size(88.dp)) {
                    // the song on its way (found, loaded): a ring turns around the button
                    if (loading) CircularProgressIndicator(color = Color.White.copy(alpha = 0.75f), strokeWidth = 3.dp, modifier = Modifier.size(82.dp).semantics { contentDescription = "Loading the song" })
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(64.dp))
                }
                IconButton(onClick = { hub.next() }, modifier = Modifier.size(72.dp)) { Icon(Icons.Rounded.FastForward, "Next", tint = Color.White, modifier = Modifier.size(44.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                RoundToggle(showLyrics, "Lyrics", { showLyrics = !showLyrics }) { on -> LyricsIcon(on) }
                KaraokeButton(t, onAskServer = { showMixer = true })
                RoundToggle(false, "Mixer", { if (t != null) showMixer = true }) { Icon(Icons.Rounded.Tune, null, tint = Color.White.copy(alpha = 0.85f)) }
                RoundToggle(false, "Share", { if (t != null) sharing = emptyList() }) { Icon(Icons.Rounded.IosShare, null, tint = Color.White.copy(alpha = 0.85f)) }
                RoundToggle(false, "Queue", { showQueue = true }) { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null, tint = Color.White.copy(alpha = 0.85f)) }
            }
            if (t != null) KaraokeStatus(t)
        }
        Backdrop(t?.let(::pictureOf))
        if (side) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().sideCutoutPadding().padding(horizontal = 26.dp)) {
                Grabber(onClose, pulled, let)
                OfflinePill()
                Row(Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    // the cover, or (Lyrics on) the lyrics, the whole height; one crossfades into the other (blueprint rule 16)
                    AnimatedContent(
                        targetState = lyricsOn,
                        transitionSpec = { fadeIn(Motion.enter(Motion.PAGE)) togetherWith fadeOut(Motion.exit(Motion.PAGE * 8 / 10)) },
                        contentAlignment = Alignment.Center,
                        label = "cover or lyrics",
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) { lyrics ->
                        if (lyrics && t != null) {
                            Box(Modifier.fillMaxSize()) { LyricsView(t, position, onShareLine = { sharing = listOf(it) }) }
                        } else {
                            // the songs either side stay in this half while the cover's swiped (not over the controls)
                            Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
                                SwipeCover(t, around, playing, pulled, let, fit = Modifier.padding(12.dp).aspectRatio(1f), neighboursWhileMoving = true)
                            }
                        }
                    }
                    // the controls in the middle of the other half: where they always are, lyrics or not
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // the cover gives way to the lyrics: small, beside the song (as the phone has it)
                            AnimatedVisibility(
                                visible = lyricsOn,
                                enter = fadeIn(Motion.enter(Motion.MICRO)) + scaleIn(Motion.enter(Motion.MICRO), initialScale = 0.8f),
                                exit = fadeOut(Motion.exit(Motion.MICRO_OUT)) + scaleOut(Motion.exit(Motion.MICRO_OUT), targetScale = 0.8f),
                                label = "small cover",
                            ) {
                                Row {
                                    SmallCover(t?.let(::pictureOf))
                                    Spacer(Modifier.width(14.dp))
                                }
                            }
                            SongTitle(t, Modifier.weight(1f), small = false, note = problem)
                            if (t != null) songActions(t)
                        }
                        controls()
                    }
                }
            }
        } else {
            Column(Modifier.widthIn(max = Fit.COLUMN).fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 26.dp)) {
                Grabber(onClose, pulled, let)
                OfflinePill()
                if (t != null && showLyrics) {
                    Row(Modifier.padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallCover(pictureOf(t))
                        Spacer(Modifier.width(14.dp))
                        SongTitle(t, Modifier.weight(1f), small = true, note = problem)
                        songActions(t)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) { LyricsView(t, position, onShareLine = { sharing = listOf(it) }) }
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // a tablet upright: the songs either side only while it's swiped (its sides are wider than the cover)
                        SwipeCover(t, around, playing, pulled, let, neighboursWhileMoving = wide)
                    }
                    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        SongTitle(t, Modifier.weight(1f), small = false, note = problem)
                        if (t != null) songActions(t)
                    }
                }
                controls()
            }
        }
    }
    if (t != null) sharing?.let { start -> ShareSheet(t, start, onDismiss = { sharing = null }) }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = Brand.Sheet) { QueueSheet() }
    // the Mixer's sheet: one height (it bounced between half and full when scrolled: owner,
    // 2026-11-01 "nag unli up and down sya"), and it doesn't move under a finger on a slider
    // ("ang hirap i swipe"): it closes with Done, a tap outside, or Back
    if (showMixer && t != null) ModalBottomSheet(
        onDismissRequest = { showMixer = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
        dragHandle = null,
        containerColor = Brand.Sheet,
    ) { MixerSheet(t, mixable) { showMixer = false } }
}

/** The cover, small, beside the song while the lyrics show. */
@Composable
private fun SmallCover(art: String?) {
    Box(Modifier.size(60.dp).shadow(10.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(Brand.Card)) {
        if (!art.isNullOrEmpty()) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** The handle at the top: tap it, or pull it down, to close. */
@Composable
private fun Grabber(onClose: () -> Unit, pulled: (Float) -> Unit, let: (Float) -> Unit) {
    val tracker = remember { VelocityTracker() }
    Box(
        Modifier.fillMaxWidth().height(34.dp).clickable(onClick = onClose).pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onVerticalDrag = { ch, dy -> tracker.addPosition(ch.uptimeMillis, ch.position); pulled(dy); ch.consume() },
                onDragEnd = { let(tracker.calculateVelocity().y) },
                onDragCancel = { let(0f) },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(40.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.4f)))
    }
}

/** The song and who it's by; [note] (why the music stopped) in its place while there's one. */
@Composable
private fun SongTitle(t: Track?, modifier: Modifier, small: Boolean, note: String? = null) {
    Column(modifier) {
        Text(
            t?.title ?: "Nothing playing", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
        )
        Text(
            note ?: t?.byline().orEmpty(), color = if (note != null) Brand.Glow else Color.White.copy(alpha = 0.6f), maxLines = if (note != null) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = if (small) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
        )
    }
}

/** ⋯ beside the song: share it, send it to a phone, the Mixer. */
@Composable
private fun More(t: Track, onShare: () -> Unit, onMixer: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreHoriz, "More", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Brand.Card) {
            // the song goes on; songs like it come next (android#38, the computer app's Song Radio)
            DropdownMenuItem(text = { Text("Songs like this") }, leadingIcon = { Icon(Icons.Rounded.Radio, null) }, onClick = { open = false; App.instance.player.radio(t) })
            DropdownMenuItem(text = { Text("Add to a playlist…") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = { open = false; App.instance.addTo.value = t })
            DropdownMenuItem(text = { Text("Share to a story…") }, leadingIcon = { Icon(Icons.Rounded.IosShare, null) }, onClick = { open = false; onShare() })
            val lib = App.instance.library
            if (t.file != null || lib.best(t).file != null) DropdownMenuItem(
                text = { Text("Send to a phone…") }, leadingIcon = { Icon(Icons.Rounded.QrCode2, null) },
                onClick = { open = false; App.instance.shareOpen.value = App.ShareAsk(listOf(lib.best(t))) },
            )
            DropdownMenuItem(text = { Text("Mixer") }, leadingIcon = { Icon(Icons.Rounded.Tune, null) }, onClick = { open = false; onMixer() })
        }
    }
}

/**
 * The cover, with the songs either side of it a swipe away: it follows your
 * finger, and let go past a third (or flicked) it slides on to that song. At
 * either end it only gives a little. Pulled down instead, Now Playing closes.
 */
@Composable
private fun SwipeCover(
    t: Track?, around: Pair<Track?, Track?>, playing: Boolean, pulled: (Float) -> Unit, let: (Float) -> Unit,
    fit: Modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    neighboursWhileMoving: Boolean = false,
) {
    val hub = App.instance.player
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val scale by animateFloatAsState(if (playing || t == null) 1f else 0.8f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "cover")
    val (prev, next) = around
    // the new song is in the middle now: no slide left over
    LaunchedEffect(t?.key) { offset.snapTo(0f) }
    // where the window is wider than the cover (a tablet, a car's stereo), the songs either side would show
    // beside it: there they come only with a swipe (read as it crosses zero, not each frame)
    val moving by remember { derivedStateOf { offset.value != 0f } }
    BoxWithConstraints(fit) {
        val w = constraints.maxWidth.toFloat()
        val gap = w * 1.12f
        val shape = RoundedCornerShape(14.dp)
        val gesture = Modifier.pointerInput(prev?.key, next?.key, t?.key) {
            val tracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                tracker.resetTracking()
                var axis = 0 // 1: across (songs), 2: down (close)
                var moved = Offset.Zero
                while (true) {
                    val event = awaitPointerEvent()
                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    val d = ch.positionChange()
                    moved += d
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    if (axis == 0 && moved.getDistance() > viewConfiguration.touchSlop) axis = if (abs(moved.x) >= abs(moved.y)) 1 else 2
                    when (axis) {
                        1 -> {
                            val blocked = (offset.value + d.x > 0 && prev == null) || (offset.value + d.x < 0 && next == null)
                            scope.launch { offset.snapTo(offset.value + if (blocked) d.x * 0.3f else d.x) }
                            ch.consume()
                        }
                        2 -> { pulled(d.y); ch.consume() }
                    }
                }
                val v = tracker.calculateVelocity()
                when (axis) {
                    1 -> {
                        val go = when {
                            next != null && (offset.value < -w * 0.33f || v.x < -1500f) -> -1
                            prev != null && (offset.value > w * 0.33f || v.x > 1500f) -> 1
                            else -> 0
                        }
                        scope.launch {
                            if (go == 0) {
                                offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 400f))
                            } else {
                                val was = t?.key
                                offset.animateTo(go * gap, tween(230, easing = FastOutSlowInEasing))
                                if (go < 0) hub.next() else hub.previousSong()
                                delay(1500)
                                if (hub.current.value?.key == was) offset.animateTo(0f) // it didn't change: back
                            }
                        }
                    }
                    2 -> let(v.y)
                }
            }
        }
        Box(Modifier.fillMaxSize().then(gesture)) {
            if (!neighboursWhileMoving || moving) {
                prev?.let { Cover(pictureOf(it), shape, Modifier.graphicsLayer { translationX = offset.value - gap; scaleX = 0.8f; scaleY = 0.8f }) }
                next?.let { Cover(pictureOf(it), shape, Modifier.graphicsLayer { translationX = offset.value + gap; scaleX = 0.8f; scaleY = 0.8f }) }
            }
            Cover(t?.let(::pictureOf), shape, Modifier.graphicsLayer { translationX = offset.value; scaleX = scale; scaleY = scale })
        }
    }
}

/** The song's cover (no music video button: phones have no music videos, android#32). */
@Composable
internal fun Cover(art: String?, shape: RoundedCornerShape, modifier: Modifier) {
    Box(modifier.fillMaxSize().shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black).clip(shape).background(Brand.Card), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = Brand.Dim.copy(alpha = 0.5f), modifier = Modifier.size(96.dp))
        if (!art.isNullOrEmpty()) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** A thin white bar (thicker while you drag it), the time gone and left, and the quality in the middle. */
@Composable
private fun Scrubber(position: Long, duration: Long, t: Track?, onSeek: (Float) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val thick by animateDpAsState(if (drag != null) 12.dp else 7.dp, label = "bar")
    Column(Modifier.padding(top = 14.dp)) {
        Box(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(duration) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                        onHorizontalDrag = { ch, _ -> drag = (ch.position.x / size.width).coerceIn(0f, 1f); ch.consume() },
                        onDragEnd = { drag?.let(onSeek); drag = null },
                        onDragCancel = { drag = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(thick).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)))
            Box(Modifier.fillMaxWidth(fraction).height(thick).clip(CircleShape).background(Color.White.copy(alpha = if (drag != null) 1f else 0.7f)))
        }
        val at = if (duration > 0) (fraction * duration).toLong() else position
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(clock(at / 1000), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            if (t != null) Quality(t)
            Text("-" + clock(((duration - at).coerceAtLeast(0)) / 1000), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** A button in the bottom row: lit (white, round) while it's on. */
@Composable
private fun RoundToggle(on: Boolean, label: String, onClick: () -> Unit, icon: @Composable (Boolean) -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            icon(on)
        }
    }
}

/** Lyrics: a speech bubble with quote marks in it (as Apple Music's), not a mic. */
@Composable
private fun LyricsIcon(on: Boolean) {
    Box(contentAlignment = Alignment.Center) {
        Icon(if (on) Icons.Rounded.ChatBubble else Icons.Rounded.ChatBubbleOutline, null, tint = if (on) Color.Black else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
        Icon(Icons.Rounded.FormatQuote, null, tint = if (on) Color.White else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(15.dp).offset(y = (-1.5).dp))
    }
}

/**
 * The Mixer: the whole song, karaoke, or the singing only, one tap each (owner,
 * 2026-11-05, android#20: "one click nalang", no slider per part), and the
 * effects, on every song. Not split yet: karaoke or the singing only splits
 * it first. A song from a server you joined is split there (when its owner
 * lets you), and its parts come from there.
 */
@Composable
internal fun MixerSheet(t: Track, mixable: Boolean, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mixer", style = MaterialTheme.typography.headlineSmall, color = Color.White, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = onDone) { Labeled(Icons.Rounded.Check, "Done") }
        }
        Text("Karaoke takes the singing out; Vocals only keeps just the singing. Press and slide the mic on the song's screen for a little of the singing.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
        Gap(12.dp)
        VoiceChoices(t)
        if (!mixable) {
            Gap(14.dp)
            if (Servers.of(t) != null) ServerSplitPanel(t) { SplitPanel(t) } else SplitPanel(t)
        }
        Gap(16.dp)
        Text("Effects", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Gap(4.dp)
        EffectSliders()
    }
}

/**
 * A Mixer slider: a round thumb you can see and catch, not the thin bar Material draws (owner,
 * 2026-11-01: "yung slider ang hirap i swipe"). A tap anywhere on it moves it there, as before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MixSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, onValueChangeFinished: (() -> Unit)? = null) {
    val touch = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Brand.Orange, inactiveTrackColor = Color.White.copy(alpha = 0.2f))
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = touch,
        thumb = { SliderDefaults.Thumb(interactionSource = touch, colors = colors, thumbSize = DpSize(26.dp, 26.dp)) },
        modifier = modifier,
    )
}

/** Asks once to show the split's progress as a notification, then does [then] (asked or not). */
@Composable
private fun rememberNotesFirst(): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { after?.invoke(); after = null }
    return { then ->
        val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (granted) then() else { after = then; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}

/** Whole song, Karaoke, Vocals only: the one lit is what plays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceChoices(t: Track) {
    val mixer = App.instance.mixer
    val voice by mixer.voice.collectAsState()
    val notesFirst = rememberNotesFirst()
    // the buttons wrap to a second line when they don't fit (owner, 2026-11-01: "masikep")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, icon, label) in listOf(
            Triple(Mixer.Voice.Song, Icons.Rounded.MusicNote, "Whole song"),
            Triple(Mixer.Voice.Karaoke, Icons.Rounded.MicOff, "Karaoke"),
            Triple(Mixer.Voice.VocalsOnly, Icons.Rounded.Mic, "Vocals only"),
        )) {
            val pick = { if (v == Mixer.Voice.Song || mixer.hasParts(t)) mixer.voice(v) else notesFirst { mixer.voice(v) } }
            if (voice == v) Button(onClick = pick, colors = ButtonDefaults.buttonColors(containerColor = Brand.Orange)) { Labeled(icon, label) }
            else FilledTonalButton(onClick = pick) { Labeled(icon, label) }
        }
    }
}

/**
 * Karaoke, as Apple Music Sing (owner, 2026-11-05, android#20): tap the mic and
 * the singing goes, tap it again for the whole song; press and slide it up or
 * down for how much of the singing stays. Not split yet: the first tap splits
 * it (the song plays whole meanwhile, then karaoke comes in by itself), with a
 * ring going round the mic. A server that splits for you: the Mixer opens, to
 * ask it there ([onAskServer]).
 */
@Composable
private fun KaraokeButton(t: Track?, onAskServer: () -> Unit) {
    val app = App.instance
    val mixer = app.mixer
    val voice by mixer.voice.collectAsState()
    val singing by mixer.singing.collectAsState()
    val ready by mixer.available.collectAsState()
    val on = voice == Mixer.Voice.Karaoke
    val progress = rememberKaraokeProgress(t)
    val notesFirst = rememberNotesFirst()
    val haptics = LocalHapticFeedback.current
    var sliding by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val travel = with(density) { SING_TRAVEL.toPx() }
    // a server that splits for you is asked in the Mixer: it opens
    fun askServer(song: Track) = Servers.of(song)?.let { it.can.split && !ServerSongs.splitThere(song) && !mixer.hasParts(song) } == true
    fun turnOn() {
        val song = t ?: return
        if (mixer.hasParts(song)) return mixer.voice(Mixer.Voice.Karaoke)
        if (askServer(song)) { mixer.voice(Mixer.Voice.Karaoke); return onAskServer() }
        notesFirst { mixer.voice(Mixer.Voice.Karaoke) } // Ahead splits it
    }
    // read as it is now (the gesture below outlives this drawing)
    // (getting ready, a tap leaves it on and says so with a tick: android#30)
    val tap by rememberUpdatedState {
        when (karaokeTap(on = mixer.voice.value == Mixer.Voice.Karaoke, ready = mixer.available.value)) {
            KaraokeTap.TurnOn -> turnOn()
            KaraokeTap.WholeSong -> mixer.voice(Mixer.Voice.Song)
            KaraokeTap.StaysOn -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val afterSlide by rememberUpdatedState { if (t != null && askServer(t)) onAskServer() }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(52.dp)
                .semantics {
                    contentDescription = "Karaoke"
                    stateDescription = if (on) "On, ${(singing * 100).roundToInt()} % of the singing" else "Off"
                    progressBarRangeInfo = ProgressBarRangeInfo(singing, 0f..1f)
                    setProgress { v -> mixer.singing(v); mixer.singingSet(); true }
                    onClick(label = if (on) "Whole song" else "Karaoke") { tap(); true }
                }
                .pointerInput(t?.key) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var tapped = false
                        val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            tapped = waitForUpOrCancellation() != null
                        } == null
                        if (!held) { if (tapped) tap(); return@awaitEachGesture }
                        // held: the slider comes up; up is more singing, down is less
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        sliding = true
                        var level = mixer.singing.value
                        mixer.singing(level) // karaoke on (Ahead splits it, if it isn't yet)
                        try {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                level = (level - c.positionChange().y / travel).coerceIn(0f, 1f)
                                mixer.singing(level)
                                c.consume()
                            }
                        } finally {
                            sliding = false
                            mixer.singingSet()
                        }
                        afterSlide()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val waiting = on && !ready && t != null
            if (waiting) {
                if (progress != null) CircularProgressIndicator(progress = { progress }, color = Brand.Orange, trackColor = Color.White.copy(alpha = 0.15f), strokeWidth = 2.5.dp, modifier = Modifier.size(46.dp))
                else CircularProgressIndicator(color = Brand.Orange, strokeWidth = 2.5.dp, modifier = Modifier.size(46.dp))
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Mic, null, tint = if (on) Color.Black else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
            }
        }
        if (sliding) {
            val lift = with(density) { (52.dp + 10.dp).roundToPx() }
            Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -lift)) { SingSlider(singing) }
        }
    }
}

/** How far a finger moves the singing from none to all. */
private val SING_TRAVEL = 180.dp

/** The mic's slider while it's held: a soft rounded column, filled up to how much singing stays. */
@Composable
internal fun SingSlider(level: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (level < 0.005f) "No singing" else "Singing ${(level * 100).roundToInt()} %", color = Color.White, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Brand.Sheet.copy(alpha = 0.92f)).padding(horizontal = 10.dp, vertical = 4.dp))
        Gap(6.dp)
        Box(Modifier.width(56.dp).height(SING_TRAVEL).shadow(12.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Brand.Sheet.copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(level.coerceIn(0f, 1f)).background(Color.White))
            Icon(Icons.Rounded.Mic, null, tint = if (level > 0.12f) Color.Black else Color.White, modifier = Modifier.padding(bottom = 14.dp).size(24.dp))
        }
    }
}

/**
 * Under the row while karaoke (or the singing only) is on but this song's
 * parts aren't here yet: what it's waiting for, in a line. It plays whole meanwhile.
 */
/**
 * A split's progress as the screen shows it (owner, 2026-11-05: "paarang antagal niya lang sa
 * 0% dapat mag lagay tayo ng illusion sa progress"): gliding on toward where the current step
 * ends while the next real number comes (downloading and reading the song, loading the
 * splitter, each piece of the split). Never back, never stuck.
 */
@Composable
internal fun rememberSplitShown(key: String?, step: Splitter.Step?): Float {
    var shown by remember(key) { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(step)
    LaunchedEffect(key) {
        while (true) {
            val s = latest
            val real = s?.done ?: 0f
            val ceiling = maxOf(real, s?.next ?: WAITING_NEXT) - 0.005f
            shown = when {
                shown < real -> shown + (real - shown) * 0.3f // a real step: caught up quickly
                shown < ceiling -> shown + (ceiling - shown) * 0.04f // meanwhile: gliding on, slower and slower
                else -> shown
            }
            delay(50)
        }
    }
    return shown
}

/** Not split yet, waiting its turn or getting ready: the bar creeps this far (of the split's own 0..1). */
private const val WAITING_NEXT = 0.03f

/**
 * How far [t]'s karaoke is from ready, as the mic's ring and the line under it show it: its
 * split here, or its parts coming from a server. Null: nothing to measure (a server to ask).
 */
@Composable
private fun rememberKaraokeProgress(t: Track?): Float? {
    val app = App.instance
    val now by app.splits.now.collectAsState()
    val queue by app.splits.queue.collectAsState()
    val fetching by ServerSongs.fetching.collectAsState()
    val key = t?.key
    val here = now?.takeIf { it.track.key == key }?.step
    val got = key?.let { fetching[it] }
    val step = here ?: got?.let { Splitter.Step("Getting its parts", it, next = minOf(1f, it + 0.1f)) }
    val shown = rememberSplitShown(key, step)
    return if (step != null || queue.any { it.key == key }) shown else null
}

@Composable
private fun KaraokeStatus(t: Track) {
    val app = App.instance
    val voice by app.mixer.voice.collectAsState()
    val ready by app.mixer.available.collectAsState()
    val now by app.splits.now.collectAsState()
    val queue by app.splits.queue.collectAsState()
    val problem by app.splits.problem.collectAsState()
    val setup by Setup.state.collectAsState()
    val fetching by ServerSongs.fetching.collectAsState()
    if (voice == Mixer.Voice.Song || ready) return
    val mode = if (voice == Mixer.Voice.Karaoke) "Karaoke" else "Vocals only"
    val here = now?.takeIf { it.track.key == t.key }
    val server = Servers.of(t)
    val shown = rememberKaraokeProgress(t)
    val pct = "${((shown ?: 0f) * 100).toInt()} %"
    val first = queue.firstOrNull()?.key == t.key
    val askServer = server?.takeIf { it.can.split && !ServerSongs.splitThere(t) }?.name
    val line = karaokeLine(
        mode, splitting = here?.step?.what, pct = pct, fetchingFrom = if (fetching[t.key] != null) server?.name ?: "the server" else null,
        first = first, queued = queue.any { it.key == t.key }, setup = setup, problem = problem, askServer = askServer,
    )
    // a new message crossfades over the old (rule 16); its percent ticking on doesn't (contentKey without numbers)
    AnimatedContent(
        targetState = line,
        contentKey = { it.replace(PERCENT, "") },
        transitionSpec = { fadeIn(tween(Motion.MICRO, easing = Motion.EaseOut)) togetherWith fadeOut(tween(Motion.MICRO_OUT, easing = Motion.EaseExit)) },
        label = "karaoke line",
    ) { shownLine ->
        Text(shownLine, color = Brand.Dim, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
    }
    // the splitter stopped (offline, or its download failed): it can be tried again from here (android#30);
    // it comes in with an ease-out and leaves a little faster (rules 1, 15), and gives under a press (rule 4)
    AnimatedVisibility(
        visible = setup is Setup.State.Stopped && askServer == null,
        enter = fadeIn(tween(Motion.MICRO, easing = Motion.EaseOut)) + expandVertically(tween(Motion.MICRO, easing = Motion.EaseOut)),
        exit = fadeOut(tween(Motion.MICRO_OUT, easing = Motion.EaseExit)) + shrinkVertically(tween(Motion.MICRO_OUT, easing = Motion.EaseExit)),
        label = "try again",
    ) {
        val press = remember { MutableInteractionSource() }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = { Setup.retry(app) }, interactionSource = press, modifier = Modifier.pressScale(press)) { Labeled(Icons.Rounded.Refresh, "Try Again") }
        }
    }
}

/** A percent in a line ("· 42 %"): the karaoke line's crossfade keys on the words without it. */
private val PERCENT = Regex("""\d+ %""")

/**
 * Not split yet: how its split here goes (one at a time, in the background),
 * and how many cores that may use. Karaoke or Vocals only starts it. The
 * splitter not here yet (its setup: offline, or still downloading) says so
 * instead of failing.
 */
@Composable
private fun SplitPanel(t: Track) {
    val app = App.instance
    val splits = app.splits
    val queue by splits.queue.collectAsState()
    val now by splits.now.collectAsState()
    val problem by splits.problem.collectAsState()
    val setup by Setup.state.collectAsState()
    var cores by remember { mutableIntStateOf(splits.cores) }
    val here = now?.takeIf { it.track.key == t.key }
    val place = queue.indexOfFirst { it.key == t.key }
    val shown = rememberSplitShown(t.key, here?.step)
    Column {
        when {
            here != null -> {
                Text("Splitting this song", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(here.step.what, "${(shown * 100).toInt()} %", here.step.secondsLeft?.let { SplitService.left(it) }).joinToString(" · "), color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
                Gap(8.dp)
                LinearProgressIndicator(progress = { shown }, color = Brand.Orange, trackColor = Color.White.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth())
                Gap(8.dp)
                Text("It goes on with the screen off. Karaoke comes in by itself when it's done.", color = Brand.Dim, style = MaterialTheme.typography.labelSmall)
                Gap(8.dp)
                FilledTonalButton(onClick = { splits.remove(t.key) }) { Labeled(Icons.Rounded.StopCircle, "Stop splitting") }
            }
            place >= 0 -> {
                Text("Waiting to be split", color = Color.White, style = MaterialTheme.typography.titleMedium)
                val starts = when (place) { 0 -> "Starting in a moment."; 1 -> "Next, after the song being split now."; else -> "$place songs before it." }
                Text(if (setup == Setup.State.Ready) starts else "Starting once the splitter is ready.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
                Gap(8.dp)
                FilledTonalButton(onClick = { splits.remove(t.key) }) { Labeled(Icons.Rounded.Close, "Don't split it") }
            }
            setup != Setup.State.Ready -> SplitterNotReady(setup)
            else -> {
                Text("Not split yet. Karaoke or Vocals only splits it first, here on this phone: about 15 seconds for a 4-minute song.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
                if (t.file == null) Text("It's liked and saved first.", color = Brand.Dim, style = MaterialTheme.typography.labelSmall)
            }
        }
        problem?.let { Gap(6.dp); Text(it, color = Brand.Orange, style = MaterialTheme.typography.labelSmall) }
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cores", color = Color.White, modifier = Modifier.width(72.dp))
            Slider(
                value = cores.toFloat(),
                onValueChange = { cores = it.roundToInt().coerceIn(1, Splits.MAX_CORES) },
                onValueChangeFinished = { splits.cores = cores },
                valueRange = 1f..Splits.MAX_CORES.toFloat(),
                steps = (Splits.MAX_CORES - 2).coerceAtLeast(0),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Brand.Orange, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.weight(1f),
            )
            Text("$cores of ${Splits.MAX_CORES}", color = Brand.Dim, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp).padding(start = 8.dp))
        }
        Text("More cores split sooner; fewer keep the phone cooler. The next split uses this.", color = Brand.Dim, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 72.dp))
    }
}

/**
 * The splitter's model isn't here yet (Setup): how far along its download is,
 * or why it stopped. Offline: "Splitting gets ready when you're back online"
 * (it goes on by itself then); stopped for another reason: Try again.
 */
@Composable
internal fun SplitterNotReady(state: Setup.State) {
    val mb = Model.SIZE / 1_000_000
    when (state) {
        is Setup.State.Getting -> {
            Text("Getting the splitter ready", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text("Downloading it once: ${state.done / 1_000_000} MB of ${state.total / 1_000_000} MB. Splitting works when it's done.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
            Gap(8.dp)
            LinearProgressIndicator(progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) }, color = Brand.Orange, trackColor = Color.White.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth())
        }
        Setup.State.Checking, Setup.State.Ready -> {
            Text("Getting the splitter ready", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text("Checking it ($mb MB). Splitting works in a moment.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
            Gap(8.dp)
            LinearProgressIndicator(color = Brand.Orange, trackColor = Color.White.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth())
        }
        is Setup.State.Stopped -> if (state.offline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, null, tint = Brand.Dim, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Splitting gets ready when you're back online", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Text("The splitter ($mb MB) downloads once, by itself, as soon as the phone's online.", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("The splitter isn't ready yet", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text("It couldn't download. ${state.why}", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium)
            Gap(8.dp)
            FilledTonalButton(onClick = { Setup.retry(App.instance) }) { Labeled(Icons.Rounded.Refresh, "Try again") }
        }
    }
}

/** Low cut, High cut, Reverb: as the computer's Mixer (and Speaker EQ) make them. Off at the left. */
@Composable
private fun EffectSliders() {
    val context = App.instance
    var low by remember { mutableStateOf(Effects.lowSlider()) }
    var high by remember { mutableStateOf(Effects.highSlider()) }
    var reverb by remember { mutableStateOf(Effects.reverb.toFloat()) }
    fun hz(v: Double) = if (v >= 1000) "%.1f kHz".format(v / 1000) else "%.0f Hz".format(v)
    val lowHz = Effects.lowAt(low)
    val highHz = Effects.highAt(high)
    @Composable
    fun row(label: String, value: Float, shown: String, explain: String, onChange: (Float) -> Unit) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White, modifier = Modifier.width(72.dp))
                MixSlider(value = value, onValueChange = onChange, onValueChangeFinished = { Effects.save(context) }, modifier = Modifier.weight(1f))
                Text(shown, color = Brand.Dim, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp).padding(start = 8.dp))
            }
            Text(explain, color = Brand.Dim, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 72.dp))
        }
    }
    Column {
        row("Low cut", low, if (low < 0.002f) "Off" else hz(lowHz), if (low < 0.002f) "Off: all the bass" else "Takes out the bass below ${hz(lowHz)}") {
            low = it
            Effects.lowCut = if (it < 0.002f) Effects.LOW_OFF else Effects.lowAt(it)
        }
        row("High cut", high, if (high < 0.002f) "Off" else hz(highHz), if (high < 0.002f) "Off: all the highs" else "Takes out the sounds above ${hz(highHz)}") {
            high = it
            Effects.highCut = if (it < 0.002f) Effects.HIGH_OFF else Effects.highAt(it)
        }
        row("Reverb", reverb, if (reverb < 0.005f) "Off" else "${(reverb * 100).toInt()} %", if (reverb < 0.005f) "Off: the music as it is" else "A room around the music") {
            reverb = it
            Effects.reverb = if (it < 0.005f) 0.0 else it.toDouble()
        }
        Gap(8.dp)
        FilledTonalButton(onClick = {
            low = 0f; high = 0f; reverb = 0f
            Effects.lowCut = Effects.LOW_OFF; Effects.highCut = Effects.HIGH_OFF; Effects.reverb = 0.0
            Effects.save(context)
        }) { Labeled(Icons.Rounded.AutoFixOff, "Effects off") }
    }
}

/**
 * The lyrics, the line being sung drawn big and kept in view; tap a line to go
 * there. None found while offline says so (Connect, Try again), and looks
 * again when the phone's back online.
 */
@Composable
private fun LyricsView(t: Track, positionMs: Long, onShareLine: (String) -> Unit) {
    val context = App.instance
    var lyrics by remember(t.key) { mutableStateOf<Lyrics?>(null) }
    var offline by remember(t.key) { mutableStateOf(false) }
    var tries by remember(t.key) { mutableIntStateOf(0) }
    val online by Connectivity.online.collectAsState()
    LaunchedEffect(t.key, tries) {
        lyrics = null
        val found = withContext(Dispatchers.IO) { runCatching { Saver.lyrics(context, t) }.getOrDefault(Lyrics.None) }
        offline = found is Lyrics.None && !Connectivity.online.value
        lyrics = found
    }
    LaunchedEffect(online) { if (online && offline) tries++ }
    when (val l = lyrics) {
        null -> Text("Looking for lyrics…", color = Color.White.copy(alpha = 0.7f))
        is Lyrics.None -> if (offline) Problem("You're offline. Connect to see the lyrics.", offline = true, onRetry = { tries++ }, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 12.dp))
        else Text("No lyrics found for this song.", color = Color.White.copy(alpha = 0.7f))
        is Lyrics.Plain -> LazyColumn(contentPadding = PaddingValues(vertical = 24.dp)) {
            item { Text(l.text, color = Color.White, fontSize = 20.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold) }
        }
        is Lyrics.Timed -> TimedLyrics(l.lines, positionMs, onShareLine)
    }
}

/** Tap a line to go there; hold it to share it on a story. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimedLyrics(lines: List<Line>, positionMs: Long, onShareLine: (String) -> Unit) {
    val hub = App.instance.player
    val at = positionMs / 1000.0 + 0.3 // a line shows just before it's sung
    val now = lines.indexOfLast { it.start <= at }.coerceAtLeast(0)
    val state = rememberLazyListState()
    LaunchedEffect(now) { state.animateScrollToItem((now - 1).coerceAtLeast(0)) }
    LazyColumn(state = state, contentPadding = PaddingValues(top = 40.dp, bottom = 240.dp), modifier = Modifier.fillMaxSize()) {
        itemsIndexed(lines) { i, line ->
            val sung = i == now
            val alpha by animateFloatAsState(if (sung) 1f else if (i < now) 0.28f else 0.38f, tween(400), label = "alpha")
            val grow by animateFloatAsState(if (sung) 1f else 0.94f, tween(400), label = "grow")
            Text(
                line.text,
                color = Color.White.copy(alpha = alpha),
                fontSize = 30.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = grow; scaleY = grow; transformOrigin = TransformOrigin(0f, 0.5f) }
                    .clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { hub.seek((line.start * 1000).toLong()) }, onLongClick = { onShareLine(line.text) }).padding(vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun QueueSheet() {
    val hub = App.instance.player
    val queue by hub.queue.collectAsState()
    val index by hub.index.collectAsState()
    val shuffle by hub.shuffle.collectAsState()
    val repeat by hub.repeat.collectAsState()
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(Modifier.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionTitle("Playing next")
                Text("${(queue.size - index - 1).coerceAtLeast(0)} songs", color = Brand.Dim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 20.dp))
            }
            QueueToggle(shuffle, "Shuffle", { hub.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, null, tint = it) }
            Spacer(Modifier.width(8.dp))
            QueueToggle(repeat != Player.REPEAT_MODE_OFF, "Repeat", { hub.cycleRepeat() }) {
                Icon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null, tint = it)
            }
        }
        Gap(8.dp)
        LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp)) {
            itemsIndexed(queue) { i, t ->
                TrackRow(t, onPlay = { hub.playAt(i) }, highlight = i == index, trailing = {
                    if (i != index) {
                        IconButton(onClick = { if (i > 0) hub.move(i, i - 1) }) { Icon(Icons.Rounded.ArrowUpward, "Move up", tint = Brand.Dim) }
                        IconButton(onClick = { if (i < queue.size - 1) hub.move(i, i + 1) }) { Icon(Icons.Rounded.ArrowDownward, "Move down", tint = Brand.Dim) }
                        IconButton(onClick = { hub.remove(i) }) { Icon(Icons.Rounded.Close, "Remove from the queue", tint = Brand.Dim) }
                    }
                })
            }
        }
    }
}

/** Shuffle or Repeat in the queue's header: a rounded square, lit while on. */
@Composable
private fun QueueToggle(on: Boolean, label: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    Box(
        Modifier.size(44.dp, 34.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Color.White else Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { icon(if (on) Color.Black else Color.White) }
}

/** Above the tabs: the song playing; tap it for Now Playing, swipe it for the next or previous song. */
@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val hub = App.instance.player
    val current by hub.current.collectAsState()
    val playing by hub.playing.collectAsState()
    val loading by hub.buffering.collectAsState()
    val problem by hub.problem.collectAsState()
    val around by hub.around.collectAsState()
    val t = current ?: return
    val (position, duration) = rememberPosition()
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(0f) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).background(Brand.Card).clickable(onClick = onOpen)) {
        Row(
            Modifier.padding(8.dp).pointerInput(t.key, around.first?.key, around.second?.key) {
                val w = size.width.toFloat()
                detectHorizontalDragGestures(
                    onHorizontalDrag = { ch, dx -> scope.launch { slide.snapTo(slide.value + dx) }; ch.consume() },
                    onDragEnd = {
                        scope.launch {
                            val go = when {
                                slide.value < -w * 0.25f && around.second != null -> -1
                                slide.value > w * 0.25f && around.first != null -> 1
                                else -> 0
                            }
                            if (go == 0) { slide.animateTo(0f, spring(dampingRatio = 0.8f)); return@launch }
                            val was = t.key
                            slide.animateTo(go * w, tween(160))
                            if (go < 0) hub.next() else hub.previousSong()
                            withTimeoutOrNull(1500) { hub.current.first { it?.key != was } }
                            slide.snapTo(-go * w) // the new song comes in from the other side
                            slide.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                        }
                    },
                    onDragCancel = { scope.launch { slide.animateTo(0f) } },
                )
            }.graphicsLayer { translationX = slide.value; alpha = 1f - (abs(slide.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.7f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(pictureOf(t), 44.dp, corner = 10.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // why the music stopped, in its place while there's one; in a party, that it's the party's
                val inParty by App.instance.party.now.collectAsState()
                Text(problem ?: if (inParty != null) "Listening party · ${t.artist}" else t.artist, style = MaterialTheme.typography.bodyMedium, color = if (problem != null) Brand.Glow else Brand.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { hub.toggle() }) {
                if (loading) CircularProgressIndicator(color = Brand.Orange, strokeWidth = 2.dp, modifier = Modifier.size(36.dp).semantics { contentDescription = "Loading the song" })
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
            }
            IconButton(onClick = { hub.next() }) { Icon(Icons.Rounded.FastForward, "Next", tint = Color.White) }
        }
        LinearProgressIndicator(
            progress = { if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f },
            color = Brand.Orange,
            trackColor = Color.White.copy(alpha = 0.1f),
            modifier = Modifier.fillMaxWidth().height(2.dp),
        )
    }
}
