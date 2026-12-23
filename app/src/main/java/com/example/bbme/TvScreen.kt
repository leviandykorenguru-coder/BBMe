package com.example.bbme

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import org.json.JSONArray

private data class TvChannel(
    val name: String,
    val url: String,
    val category: String,
    val sourceGroup: String,
    val sourceIndex: Int,
    val sourceTotal: Int,
    val referrer: String = "",
    val origin: String = "",
    val userAgent: String = "",
    val logo: String = ""
) {
    val isAvailable: Boolean get() = url.isNotBlank()
}

private fun loadChannels(context: Context): List<TvChannel> = try {
    val text = context.assets.open("tv_channels.json").bufferedReader().use { it.readText() }
    val array = JSONArray(text)
    buildList(array.length()) {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val name = item.optString("n").trim()
            if (name.isBlank()) continue
            add(
                TvChannel(
                    name = name,
                    url = item.optString("u").trim(),
                    category = item.optString("c", "LAINNYA").trim().ifBlank { "LAINNYA" },
                    sourceGroup = item.optString("g", name.lowercase()),
                    sourceIndex = item.optInt("i", 1).coerceAtLeast(1),
                    sourceTotal = item.optInt("t", 1).coerceAtLeast(1),
                    referrer = item.optString("r").trim(),
                    origin = item.optString("o").trim(),
                    userAgent = item.optString("a").trim(),
                    logo = item.optString("l").trim()
                )
            )
        }
    }
} catch (_: Exception) {
    emptyList()
}

private const val DEFAULT_TV_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

private fun buildPlayer(context: Context): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(DEFAULT_TV_USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
        .build()
}

private fun mediaItemFor(channel: TvChannel): MediaItem {
    val normalizedUrl = channel.url.substringBefore('?').lowercase()
    return MediaItem.Builder()
        .setUri(channel.url)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
        .apply {
            when {
                ".m3u8" in normalizedUrl -> setMimeType(MimeTypes.APPLICATION_M3U8)
                ".mpd" in normalizedUrl -> setMimeType(MimeTypes.APPLICATION_MPD)
            }
        }
        .build()
}

private fun playChannel(player: ExoPlayer, channel: TvChannel) {
    if (!channel.isAvailable) return
    val requestHeaders = buildMap {
        if (channel.referrer.isNotBlank()) put("Referer", channel.referrer)
        if (channel.origin.isNotBlank()) put("Origin", channel.origin)
    }
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(channel.userAgent.ifBlank { DEFAULT_TV_USER_AGENT })
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(requestHeaders)
    val mediaSource = DefaultMediaSourceFactory(httpFactory)
        .createMediaSource(mediaItemFor(channel))
    player.setMediaSource(mediaSource)
    player.prepare()
    player.playWhenReady = true
}

@Composable
private fun TvPlayerView(player: ExoPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
            }
        },
        update = { view -> view.player = player },
        modifier = modifier.background(Color.Black)
    )
}

@Composable
private fun FullscreenTvPlayer(player: ExoPlayer, onExit: () -> Unit) {
    val activity = LocalContext.current as? Activity

    DisposableEffect(activity) {
        val previousOrientation =
            activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller = activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView)
        }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = previousOrientation
        }
    }

    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            TvPlayerView(player, Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .clickable(onClick = onExit)
                    .padding(horizontal = 13.dp, vertical = 9.dp)
            ) {
                Text("✕ Keluar", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun TvScreen(
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    onPipModeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val channels = remember { loadChannels(context) }
    val initial = remember(channels) {
        channels.firstOrNull { it.name.equals("Trans TV 2", ignoreCase = true) && it.isAvailable }
            ?: channels.firstOrNull { it.isAvailable }
    }
    var current by remember { mutableStateOf(initial) }
    var status by remember { mutableStateOf<String?>(null) }
    var playbackFailed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Semua") }
    var fullscreen by remember { mutableStateOf(false) }

    val player = remember {
        buildPlayer(context).apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playbackFailed = true
                    status = "Sumber " + (current?.name ?: "ini") +
                        " sedang tidak bisa diputar. Coba sumber berikutnya."
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            playbackFailed = false
                            status = null
                        }
                        Player.STATE_BUFFERING -> if (!playbackFailed) {
                            status = "Memuat " + (current?.name ?: "channel") + "..."
                        }
                    }
                }
            })
            initial?.let { playChannel(this, it) }
        }
    }

    val activity = context as? OnlineActivity
    val pipModeCallback by rememberUpdatedState(onPipModeChanged)

    fun requestPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity == null || player.mediaItemCount == 0) {
            player.pause()
            return
        }
        fullscreen = false
        pipModeCallback(true)
        activity.window.decorView.post {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            val entered = runCatching { activity.enterPictureInPictureMode(params) }.getOrDefault(false)
            if (!entered) {
                pipModeCallback(false)
                player.pause()
            }
        }
    }

    DisposableEffect(player, activity) {
        activity?.onTvUserLeave = { requestPictureInPicture() }
        activity?.onTvPipModeChanged = { inPip -> pipModeCallback(inPip) }
        activity?.onTvStopped = {
            player.pause()
            player.stop()
        }
        onDispose {
            activity?.onTvUserLeave = null
            activity?.onTvPipModeChanged = null
            activity?.onTvStopped = null
            pipModeCallback(false)
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.stop()
            player.release()
        }
    }

    fun play(channel: TvChannel) {
        current = channel
        playbackFailed = false
        if (!channel.isAvailable) {
            player.stop()
            player.clearMediaItems()
            status = "${channel.name} tetap dicantumkan, tetapi belum mempunyai URL langsung yang aktif."
            return
        }
        status = "Memuat " + channel.name + "..."
        playChannel(player, channel)
    }

    val categories = remember(channels) {
        listOf("Semua") + channels.map { it.category }.distinct()
    }
    val shown = channels.filter {
        (category == "Semua" || it.category == category) &&
            (query.isBlank() || it.name.contains(query, ignoreCase = true))
    }
    val playableCount = remember(channels) { channels.count { it.isAvailable } }
    val categoryCount = remember(channels) { channels.map { it.category }.distinct().size }
    val nextSource = current?.let { selected ->
        val sources = channels.filter { it.sourceGroup == selected.sourceGroup && it.isAvailable }
        if (sources.size > 1) {
            val selectedIndex = sources.indexOf(selected).coerceAtLeast(0)
            sources[(selectedIndex + 1) % sources.size].takeUnless { it == selected }
        } else {
            null
        }
    }

    if (compactMode) {
        TvPlayerView(player, modifier.fillMaxSize())
        return
    }

    Column(modifier.fillMaxSize().background(Color(0xFF0B0E14))) {
        Text(
            "📺 Siaran TV",
            color = Color(0xFFE8ECF3),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp)
        )
        Text(
            "${channels.size} channel • $playableCount sumber langsung • $categoryCount kategori",
            color = Color(0xFF9AA7BA),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 8.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
        ) {
            if (!fullscreen) {
                TvPlayerView(player, Modifier.fillMaxSize())
            }
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .clickable { requestPictureInPicture() }
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    ) {
                        Text("▣ Kecil", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .clickable { fullscreen = true }
                        .padding(horizontal = 9.dp, vertical = 7.dp)
                ) {
                    Text("⛶ Penuh", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (fullscreen) {
            FullscreenTvPlayer(player) { fullscreen = false }
        }

        Text(
            "▶ " + (current?.name ?: "-"),
            color = Color(0xFFE8ECF3),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                status.orEmpty(),
                color = if (playbackFailed || current?.isAvailable == false) Color(0xFFFF7B72) else Color(0xFF9AA7BA),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            if (playbackFailed && nextSource != null) {
                TextButton(onClick = { play(nextSource) }) {
                    Text("Sumber berikut ›", color = Color(0xFF7DB4FF), fontSize = 12.sp)
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari channel...") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color(0xFF68D8FF),
                focusedBorderColor = Color(0xFF2F81F7),
                unfocusedBorderColor = Color(0xFF6B7280),
                focusedPlaceholderColor = Color(0xFF8A94A3),
                unfocusedPlaceholderColor = Color(0xFF8A94A3)
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        )

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val selected = cat == category
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Color(0xFF2F81F7) else Color(0xFF141B28))
                        .border(
                            1.dp,
                            if (selected) Color(0xFF2F81F7) else Color(0xFF263145),
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { category = cat }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Text(
                        cat,
                        color = if (selected) Color.White else Color(0xFFC6D0DF),
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        if (shown.isEmpty()) {
            Text(
                "Tidak ada channel yang cocok.",
                color = Color(0xFF9AA7BA),
                fontSize = 14.sp,
                modifier = Modifier.padding(24.dp)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(shown, key = { "${it.sourceGroup}:${it.sourceIndex}:${it.url}" }) { channel ->
                    val selected = channel == current
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF16263F) else Color(0xFF141B28))
                            .border(
                                1.dp,
                                if (selected) Color(0xFF2F81F7) else Color(0xFF263145),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { play(channel) }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                    ) {
                        Text(
                            channel.name,
                            color = when {
                                !channel.isAvailable -> Color(0xFF8A94A3)
                                selected -> Color(0xFF7DB4FF)
                                else -> Color(0xFFE8ECF3)
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            channel.category,
                            color = Color(0xFF9AA7BA),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        if (!channel.isAvailable) {
                            Text(
                                "Belum ada URL langsung",
                                color = Color(0xFFFFA657),
                                fontSize = 10.sp,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        } else if (channel.sourceTotal > 1) {
                            Text(
                                "Sumber ${channel.sourceIndex} dari ${channel.sourceTotal}",
                                color = Color(0xFF7DB4FF),
                                fontSize = 10.sp,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
