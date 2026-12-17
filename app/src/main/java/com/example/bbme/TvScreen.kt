package com.example.bbme

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class OfficialTvService(
    val name: String,
    val description: String,
    val url: String
)

@Composable
fun TvScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val services = remember {
        listOf(
            OfficialTvService("RCTI+", "RCTI, MNCTV, GTV dan iNews", "https://www.rctiplus.com/tv/rcti"),
            OfficialTvService("Vision+", "Pilihan TV nasional dan hiburan", "https://www.visionplus.id/"),
            OfficialTvService("Vidio", "TV nasional, berita dan olahraga", "https://www.vidio.com/live"),
            OfficialTvService("Trans TV", "Siaran resmi Trans TV", "https://www.transtv.co.id/live"),
            OfficialTvService("Trans7", "Siaran resmi Trans7", "https://www.trans7.co.id/live-streaming"),
            OfficialTvService("Metro TV", "Siaran berita resmi Metro TV", "https://www.metrotvnews.com/live"),
            OfficialTvService("Kompas TV", "Siaran resmi Kompas TV", "https://www.kompas.tv/live"),
            OfficialTvService("TVRI Klik", "Siaran resmi TVRI", "https://klik.tvri.go.id/"),
            OfficialTvService("CNN Indonesia", "Siaran berita resmi CNN Indonesia", "https://www.cnnindonesia.com/tv")
        )
    }

    fun openOfficialService(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        Text(
            "📺 Siaran TV Resmi",
            color = Color(0xFFE8ECF3),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp)
        )
        Text(
            "Pilih layanan untuk menonton melalui situs atau aplikasi resminya.",
            color = Color(0xFF9AA7BA),
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, top = 5.dp, end = 16.dp, bottom = 14.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 155.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(services) { service ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF141B28))
                        .border(1.dp, Color(0xFF263145), RoundedCornerShape(14.dp))
                        .clickable { openOfficialService(service.url) }
                        .padding(14.dp)
                ) {
                    Text(
                        service.name,
                        color = Color(0xFFE8ECF3),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        service.description,
                        color = Color(0xFF9AA7BA),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "BUKA RESMI  →",
                            color = Color(0xFF58C7F3),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
