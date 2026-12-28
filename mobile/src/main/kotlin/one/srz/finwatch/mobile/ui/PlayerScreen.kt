package one.srz.finwatch.mobile.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import one.srz.finwatch.mobile.R
import one.srz.finwatch.mobile.playback.VideoGate

private const val POSITION_INTERVAL_MS = 500L

@Composable
fun PlayerScreen(player: PlayerState, onBack: () -> Unit) {
    // Video may only play while this screen is in front. In the car this is
    // what stops it when Android Auto covers the activity on driving off.
    LifecycleResumeEffect(Unit) {
        VideoGate.set(true)
        onPauseOrDispose { VideoGate.set(false) }
    }

    if (player.isVideo && !player.hasFailed) {
        VideoPlayer(player, onBack)
    } else {
        AudioPlayer(player, onBack)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(player: PlayerState, onBack: () -> Unit) {
    var controlsVisible by remember { mutableStateOf(true) }
    val view = LocalView.current
    val window = LocalActivity.current?.window

    DisposableEffect(player.isPlaying) {
        view.keepScreenOn = player.isPlaying
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(window) {
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { insets?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { controlsVisible = it == android.view.View.VISIBLE },
                    )
                }
            },
            update = { it.player = player.controller },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (controlsVisible) BackButton(onBack, tint = Color.White)
    }
}

@Composable
private fun AudioPlayer(player: PlayerState, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Side by side where it's wide (always the case in cars), stacked on
        // an upright phone.
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 24.dp, top = 56.dp, end = 24.dp, bottom = 16.dp)) {
            if (maxWidth > maxHeight) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
                    Artwork(player, Modifier.fillMaxHeight().weight(0.4f, fill = false).aspectRatio(1f))
                    Spacer(Modifier.size(24.dp))
                    Controls(player, Modifier.weight(0.6f))
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Artwork(player, Modifier.weight(1f, fill = false).aspectRatio(1f))
                    Spacer(Modifier.height(24.dp))
                    Controls(player, Modifier)
                }
            }
        }
        BackButton(onBack, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun BackButton(onBack: () -> Unit, tint: Color) {
    IconButton(onClick = onBack, modifier = Modifier.safeDrawingPadding().padding(4.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = tint)
    }
}

@Composable
private fun Artwork(player: PlayerState, modifier: Modifier) {
    AsyncImage(
        model = player.item?.mediaMetadata?.artworkUri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun Controls(player: PlayerState, modifier: Modifier) {
    val metadata = player.item?.mediaMetadata
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    ) {
        Text(
            metadata?.title?.toString().orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        metadata?.artist?.let {
            Text(it.toString(), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (player.hasFailed) {
            Text(
                stringResource(R.string.player_error),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 16.dp),
            )
            Button(onClick = player::togglePlay, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.action_retry))
            }
            return@Column
        }
        SeekBar(player)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconButton(onClick = { player.controller?.seekToPrevious() }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.SkipPrevious, stringResource(R.string.player_previous), Modifier.size(36.dp))
            }
            FilledIconButton(onClick = player::togglePlay, Modifier.size(72.dp)) {
                when {
                    player.isLoading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary)
                    player.isPlaying ->
                        Icon(Icons.Filled.Pause, stringResource(R.string.player_pause), Modifier.size(40.dp))
                    else -> Icon(Icons.Filled.PlayArrow, stringResource(R.string.player_play), Modifier.size(40.dp))
                }
            }
            IconButton(
                onClick = { player.controller?.seekToNext() },
                enabled = player.hasNext,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(Icons.Filled.SkipNext, stringResource(R.string.player_next), Modifier.size(36.dp))
            }
        }
    }
}

@Composable
private fun SeekBar(player: PlayerState) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    // Set while the thumb is being dragged, so playback doesn't pull it back.
    var dragged by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player.controller, player.item) {
        while (true) {
            position = player.controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
            delay(POSITION_INTERVAL_MS)
        }
    }
    val end = duration.toFloat().coerceAtLeast(1f)
    val shown = (dragged ?: position.toFloat()).coerceIn(0f, end)
    Slider(
        value = shown,
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let {
                position = it.toLong()
                player.controller?.seekTo(it.toLong())
            }
            dragged = null
        },
        valueRange = 0f..end,
        enabled = duration > 0,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatTime(shown.toLong()), style = MaterialTheme.typography.bodySmall)
        Text(formatTime(duration), style = MaterialTheme.typography.bodySmall)
    }
}

internal fun formatTime(millis: Long): String {
    val seconds = millis / 1000
    val hours = seconds / 3600
    val rest = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (hours > 0) "$hours:$rest" else rest
}
