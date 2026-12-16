package com.example.bbme

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private data class OfficialTvService(
    val name: String,
    val description: String,
    val url: String,
    val icon: String
)

// BBMe hanya menyimpan pintasan menuju halaman resmi masing-masing layanan.
private val officialTvServices = listOf(
    OfficialTvService("RCTI+", "RCTI, MNCTV, GTV, iNews dan konten MNC resmi", "https://www.rctiplus.com/", "📺"),
    OfficialTvService("Vision+", "TV langsung, olahraga dan hiburan resmi Vision+", "https://www.visionplus.id/", "▶"),
    OfficialTvService("Vidio", "Siaran TV dan konten langsung resmi Vidio", "https://www.vidio.com/live", "V"),
    OfficialTvService("Dens.TV", "Layanan TV dan hiburan resmi Dens.TV", "https://www.dens.tv/", "D"),
    OfficialTvService("MAXstream", "Film, serial dan hiburan resmi MAXstream", "https://maxstream.tv/", "M"),
    OfficialTvService("20detik", "Video berita dan siaran langsung resmi detikcom", "https://20.detik.com/", "20")
)

@Composable
fun TvScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selectedService by remember { mutableStateOf<OfficialTvService?>(null) }
    var embeddedService by remember { mutableStateOf<OfficialTvService?>(null) }

    fun openExternal(service: OfficialTvService) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(service.url)))
        }.onFailure {
            Toast.makeText(context, "Tidak ada aplikasi atau browser yang dapat membuka tautan.", Toast.LENGTH_LONG).show()
        }
    }

    BackHandler(enabled = embeddedService != null) { embeddedService = null }

    embeddedService?.let { service ->
        OfficialTvWebView(
            modifier = modifier,
            service = service,
            onClose = { embeddedService = null },
            onOpenExternal = { openExternal(service) }
        )
    } ?: OfficialTvList(
        modifier = modifier,
        services = officialTvServices,
        onChoose = { selectedService = it }
    )

    selectedService?.let { service ->
        AlertDialog(
            onDismissRequest = { selectedService = null },
            title = { Text(service.name) },
            text = {
                Text("Pilih cara membuka layanan resmi ${service.name}. Beberapa tayangan mungkin memerlukan akun atau langganan dari penyedia layanan.")
            },
            confirmButton = {
                Button(onClick = {
                    embeddedService = service
                    selectedService = null
                }) { Text("Buka di BBMe") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        openExternal(service)
                        selectedService = null
                    }) { Text("Aplikasi / Browser") }
                    TextButton(onClick = { selectedService = null }) { Text("Batal") }
                }
            }
        )
    }
}

@Composable
private fun OfficialTvList(
    modifier: Modifier,
    services: List<OfficialTvService>,
    onChoose: (OfficialTvService) -> Unit
) {
    Column(modifier.fillMaxSize().background(Color(0xFFF5F8FC))) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF0099CC)).padding(16.dp)) {
            Text("TV Resmi", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Pilih layanan, lalu buka di BBMe atau melalui aplikasi/browser.",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 13.sp
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(services) { service ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onChoose(service) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(48.dp).background(Color(0xFFE2F4FB), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(service.icon, color = Color(0xFF007FA8), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(service.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(service.description, color = Color(0xFF66778A), fontSize = 13.sp)
                        }
                        Text("Pilih ›", color = Color(0xFF0099CC), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            item {
                HorizontalDivider(color = Color(0xFFDCE5ED), modifier = Modifier.padding(top = 4.dp))
                Text(
                    "BBMe hanya menyediakan pintasan. Isi, akun, biaya dan ketersediaan tayangan mengikuti ketentuan masing-masing layanan.",
                    color = Color(0xFF66778A),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun OfficialTvWebView(
    modifier: Modifier,
    service: OfficialTvService,
    onClose: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    var loading by remember(service.url) { mutableStateOf(true) }
    var progress by remember(service.url) { mutableIntStateOf(0) }
    var error by remember(service.url) { mutableStateOf<String?>(null) }
    var canGoBack by remember(service.url) { mutableStateOf(false) }

    val webView = remember(service.url) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress
                    loading = newProgress < 100
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    loading = true
                    error = null
                    canGoBack = view?.canGoBack() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    loading = false
                    canGoBack = view?.canGoBack() == true
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    if (uri.scheme == "https") return false
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    return true
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, err: WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        loading = false
                        error = "Layanan ${service.name} tidak dapat dimuat di dalam BBMe. Kamu masih dapat membukanya melalui aplikasi atau browser."
                    }
                }
            }
            loadUrl(service.url)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    BackHandler(enabled = canGoBack || error != null) {
        if (webView.canGoBack() && error == null) webView.goBack() else onClose()
    }

    Column(modifier.fillMaxSize().background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0099CC)).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose) { Text("‹ Layanan", color = Color.White) }
            Text(service.name, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenExternal) { Text("Buka luar", color = Color.White) }
        }

        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())

            if (loading && error == null) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                )
            }

            if (error != null) {
                Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(70.dp))
                    Text(service.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Text(error.orEmpty(), color = Color.Gray)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onOpenExternal) { Text("Buka aplikasi / browser") }
                    TextButton(onClick = {
                        error = null
                        loading = true
                        webView.loadUrl(service.url)
                    }) { Text("Coba lagi") }
                }
            } else if (loading && progress == 0) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}
