package com.example.bbme

import android.content.Context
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

private data class TvChannel(
    val name: String,
    val url: String,
    val category: String,
    val referrer: String = "",
    val userAgent: String = ""
)

private fun loadChannels(context: Context): List<TvChannel> {
    val html = try {
        context.assets.open("tv.html").bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        return emptyList()
    }
    val regex = Regex(
        """\{"n":\s*"([^"]+)",\s*"u":\s*"([^"]+)",\s*"c":\s*"([^"]+)"(?:,\s*"r":\s*"([^"]*)")?(?:,\s*"a":\s*"([^"]*)")?\}"""
    )
    return regex.findAll(html).map { m ->
        TvChannel(
            name = m.groupValues[1],
            url = m.groupValues[2],
            category = m.groupValues[3],
            referrer = m.groupValues[4],
            userAgent = m.groupValues[5]
        )
    }.toList()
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

private fun playChannel(player: ExoPlayer, channel: TvChannel) {
    val requestHeaders = buildMap {
        if (channel.referrer.isNotBlank()) {
            put("Referer", channel.referrer)
            put("Origin", channel.referrer.trimEnd('/'))
        }
    }
    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(channel.userAgent.ifBlank { DEFAULT_TV_USER_AGENT })
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(requestHeaders)
    val mediaSource = DefaultMediaSourceFactory(httpFactory)
        .createMediaSource(MediaItem.fromUri(channel.url))
    player.setMediaSource(mediaSource)
    player.prepare()
    player.playWhenReady = true
}

@Composable
fun TvScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val channels = remember { loadChannels(context) }
    val initial = remember(channels) {
        channels.firstOrNull { it.name.equals("Trans TV 2", ignoreCase = true) } ?: channels.firstOrNull()
    }
    var current by remember { mutableStateOf(initial) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Semua") }

    val player = remember {
        buildPlayer(context).apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    status = "Channel " + (current?.name ?: "") +
                        " sedang tidak bisa diputar. Pilih channel lain atau coba lagi nanti."
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) status = null
                    if (playbackState == Player.STATE_BUFFERING) {
                        status = "Memuat " + (current?.name ?: "") + "..."
                    }
                }
            })
            initial?.let {
                playChannel(this, it)
            }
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

    Column(modifier.fillMaxSize().background(Color(0xFF0B0E14))) {
        Text(
            "📺 Siaran TV",
            color = Color(0xFFE8ECF3),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 8.dp)
        )

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
        )

        Text(
            "▶ " + (current?.name ?: "-"),
            color = Color(0xFFE8ECF3),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp)
        )
        Text(
            status ?: "",
            color = if (status?.contains("tidak bisa") == true) Color(0xFFFF7B72) else Color(0xFF9AA7BA),
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 8.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari channel...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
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
                items(shown) { channel ->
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
                            color = if (selected) Color(0xFF7DB4FF) else Color(0xFFE8ECF3),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            channel.category,
                            color = Color(0xFF9AA7BA),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
