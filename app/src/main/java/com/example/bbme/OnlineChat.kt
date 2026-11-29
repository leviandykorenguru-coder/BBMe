package com.example.bbme

import android.os.Bundle
import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.VibratorManager
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Vibrator
import android.os.VibrationEffect
import android.media.ToneGenerator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.media.MediaMetadataRetriever
import android.media.AudioManager
import android.widget.VideoView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import android.util.Base64
import java.io.File
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.ImageBitmap
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private val ClassicBlue = Color(0xFF087EB1)
private val ClassicNavy = Color(0xFF122E43)
private val ClassicPaper = Color(0xFFF1F5F7)
private val ClassicGradient = Brush.horizontalGradient(listOf(Color(0xFF087EB1), Color(0xFF075D91)))
private val ClassicMuted = Color(0xFF607789)

@Composable
private fun ConnectionDot(connected: Boolean, size: Int = 10) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(connected) {
        pulse.snapTo(1f)
        while (true) {
            pulse.animateTo(0.22f, tween(480))
            pulse.animateTo(1f, tween(480))
        }
    }
    Box(Modifier.size(size.dp).graphicsLayer { alpha = pulse.value }
        .background(if (connected) Color(0xFF27D765) else Color(0xFFF04444), CircleShape)
        .semantics { contentDescription = if (connected) "Server online" else "Server offline" })
}

@Composable
private fun AboutSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = ClassicBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ClassicMuted, modifier = Modifier.weight(0.4f), fontSize = 13.sp)
        Text(value, modifier = Modifier.weight(0.6f), color = ClassicNavy, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AboutBBMe(connected: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "Beta" }
    val webView = remember(context) { if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage()?.versionName ?: "—" else "—" }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(R.drawable.bbme_logo), contentDescription = "Logo BBMe", modifier = Modifier.size(88.dp))
            Text("BBMe", color = ClassicBlue, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Versi " + version, color = ClassicMuted, fontSize = 13.sp)
            Text("Nostalgia dalam genggaman.", color = ClassicNavy, fontWeight = FontWeight.Bold)
            Text("Menghidupkan kembali pengalaman berkirim pesan klasik untuk generasi masa kini.", color = ClassicMuted, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        AboutSection("Informasi Aplikasi") {
            AboutLine("Nama aplikasi", "BBMe")
            AboutLine("Versi", version)
            AboutLine("Platform", "Android " + Build.VERSION.RELEASE)
            AboutLine("WebView", webView)
            AboutLine("Nama paket", context.packageName)
            AboutLine("Pengembang", "Andi Kore")
            AboutLine("Server", "Cloudflare Workers")
            AboutLine("Notifikasi", "Firebase Cloud Messaging (beta)")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Status server", color = ClassicMuted, modifier = Modifier.weight(1f), fontSize = 13.sp)
                ConnectionDot(connected, 12)
            }
        }
        AboutSection("Fitur Unggulan") {
            listOf("Identitas PIN unik", "Akun username dan sandi serta kode pemulihan", "Pesan instan dan status diterima / dibaca", "PING!!! dengan suara, getaran dan efek layar", "Panggilan suara dan video (beta)", "Berbagi foto dan video", "Story dan pembaruan status", "Sematkan percakapan dan broadcast", "21 nada tambahan Pos-El serta pilihan nada BBMe").forEach { Text("• " + it, fontSize = 14.sp) }
        }
        AboutSection("Keamanan & Privasi") {
            Text("Komunikasi ke server menggunakan HTTPS. E2EE beta untuk chat dan lampiran setelah verifikasi kontak.", fontSize = 14.sp)
            Text("Story, PING, panggilan dan pesan lama belum termasuk E2EE. Kunci chat tersimpan di perangkat; jangan hapus data aplikasi tanpa memahami risiko kehilangan kunci.", color = ClassicMuted, fontSize = 13.sp)
        }
        AboutSection("Kelebihan dan Batasan") {
            Text("Kelebihan", fontWeight = FontWeight.Bold)
            listOf("Pendaftaran tanpa nomor telepon atau email", "Identitas pengguna berbasis PIN", "Tampilan messenger klasik", "Komunikasi teks, suara dan video").forEach { Text("• " + it, fontSize = 14.sp) }
            Text("Batasan", fontWeight = FontWeight.Bold)
            listOf("Membutuhkan koneksi internet", "Kualitas panggilan bergantung pada jaringan", "Panggilan masih eksperimental; penerima perlu membuka notifikasi untuk menjawab", "Notifikasi latar belakang bergantung pada izin, jaringan, Google Play Services dan pengaturan Android", "Grup belum tersedia").forEach { Text("• " + it, fontSize = 14.sp) }
        }
        AboutSection("Tentang Pengembangan") {
            Text("BBMe adalah proyek messenger independen yang terinspirasi oleh pengalaman komunikasi klasik, untuk menghadirkan kembali kesederhanaan dan kehangatan berkirim pesan.", fontSize = 14.sp)
            Text("BBMe tidak berafiliasi dengan BlackBerry Limited maupun layanan resmi BlackBerry Messenger.", color = ClassicMuted, fontSize = 13.sp)
            Text("Teknologi", fontWeight = FontWeight.Bold)
            Text("Kotlin • Jetpack Compose • WebRTC • Cloudflare • Firebase Cloud Messaging", fontSize = 13.sp)
            Text("Lisensi", fontWeight = FontWeight.Bold)
            Text("BBMe © 2026 Andi Kore. Komponen pihak ketiga mengikuti lisensinya masing-masing.", fontSize = 13.sp)
        }
        AboutSection("Special Thanks") {
            Text("ChatGPT • Dola AI & Muse AI • Pos-El dan komunitas pengembang • Noviandi A. Dj. Kore • Istri dan anak-anak saya: Holy, Clara, dan Tulus • Seluruh pengguna dan penguji BBMe.", fontSize = 14.sp)
            Text("Terutama kepada TUHAN YESUS Kristus, yang selalu memberikan kesehatan, hikmat dan kekuatan.", fontSize = 14.sp)
            Box(Modifier.fillMaxWidth().background(Color(0xFFE5F3FA), RoundedCornerShape(10.dp)).padding(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Apa pun juga yang kamu perbuat, perbuatlah dengan segenap hatimu seperti untuk Tuhan dan bukan untuk manusia.", color = ClassicBlue, fontSize = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    Text("Kolose 3:23", color = ClassicBlue, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("BBMe © 2026", color = ClassicBlue, fontWeight = FontWeight.Bold)
            Text("Dikembangkan dengan semangat dan kasih.", color = ClassicMuted, fontSize = 12.sp)
            Text("Made with love in Indonesia 🇮🇩", color = ClassicMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NavGlyph(index: Int, tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        when(index) {
            0 -> {
                drawRoundRect(tint, Offset(2*u,3*u),Size(20*u,15*u),CornerRadius(4*u),style=Stroke(1.8f*u))
                drawPath(Path().apply { moveTo(6*u,18*u); lineTo(6*u,22*u); lineTo(11*u,18*u) },tint,style=Stroke(1.8f*u))
                drawLine(tint,Offset(7*u,9*u),Offset(17*u,9*u),1.5f*u)
                drawLine(tint,Offset(7*u,13*u),Offset(14*u,13*u),1.5f*u)
            }
            1 -> {
                drawCircle(tint,4*u,Offset(12*u,7*u),style=Stroke(1.8f*u))
                drawRoundRect(tint,Offset(4*u,14*u),Size(16*u,8*u),CornerRadius(4*u),style=Stroke(1.8f*u))
            }
            2 -> {
                drawCircle(tint,9*u,Offset(12*u,12*u),style=Stroke(1.8f*u))
                drawCircle(tint,3*u,Offset(12*u,12*u))
                drawLine(tint,Offset(12*u,1*u),Offset(12*u,5*u),1.8f*u)
            }
            3 -> {
                drawRoundRect(tint,Offset(2*u,2*u),Size(20*u,20*u),CornerRadius(5*u),style=Stroke(1.8f*u))
                drawCircle(tint,3*u,Offset(12*u,9*u),style=Stroke(1.5f*u))
                drawLine(tint,Offset(7*u,17*u),Offset(17*u,17*u),1.8f*u)
            }
        }
    }
}
@Composable
private fun ClassicAvatar(name: String, size: Int = 44, photo: ImageBitmap? = null) {
    Box(Modifier.size(size.dp).background(Color(0xFFDCEAF5), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, contentDescription = "Foto profil " + name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
        else Text(name.take(2).uppercase(), color = ClassicBlue, fontWeight = FontWeight.Bold, fontSize = (size / 3).sp)
    }
}
@Composable
private fun CallGlyph(video: Boolean) {
    Canvas(Modifier.size(25.dp)) {
        val u = size.width / 24f
        if (video) {
            drawRoundRect(Color.White, Offset(2*u,5*u), Size(13*u,14*u), CornerRadius(2.5f*u), style = Stroke(2*u))
            val p = Path().apply { moveTo(15*u,9*u); lineTo(22*u,5*u); lineTo(22*u,19*u); lineTo(15*u,15*u); close() }
            drawPath(p, Color.White, style = Stroke(2*u))
        } else {
            val p = Path().apply { moveTo(6*u,3*u); cubicTo(4*u,2*u,2*u,4*u,3*u,8*u); cubicTo(5*u,15*u,10*u,20*u,17*u,22*u); cubicTo(20*u,23*u,22*u,20*u,21*u,18*u); lineTo(17*u,14*u); quadraticBezierTo(16*u,13*u,14*u,16*u); cubicTo(10*u,14*u,8*u,11*u,8*u,10*u); lineTo(10*u,7*u); close() }
            drawPath(p, Color.White)
        }
    }
}
private fun profilePhoto(context: Context, uri: Uri): String {
    val bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val ratio = minOf(1f, 720f / maxOf(info.size.width, info.size.height)); decoder.setTargetSize(maxOf(1,(info.size.width*ratio).toInt()),maxOf(1,(info.size.height*ratio).toInt())); decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,bounds) }
        var sample = 1; while (maxOf(bounds.outWidth,bounds.outHeight)/sample > 1440) sample *= 2
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize = sample }) } ?: error("Foto tidak dapat dibaca")
    }
    val ratio = minOf(1f, 720f / maxOf(bitmap.width,bitmap.height)); val scaled = Bitmap.createScaledBitmap(bitmap,maxOf(1,(bitmap.width*ratio).toInt()),maxOf(1,(bitmap.height*ratio).toInt()),true)
    val out = java.io.ByteArrayOutputStream(); var quality = 92
    do { out.reset(); scaled.compress(Bitmap.CompressFormat.JPEG,quality,out); quality -= 8 } while(out.size()>370000 && quality>=28)
    require(out.size()<=370000) { "Foto tidak dapat diproses" }; return Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)
}
private fun decodeAvatar(value: String): ImageBitmap? = if(value.isBlank()) null else runCatching { val bytes=Base64.decode(value,Base64.DEFAULT); BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap() }.getOrNull()
private const val API = "https://bbme-api.bbme-levi.workers.dev"
private data class Account(val pin: String, val name: String, val token: String)
private data class Peer(val pin: String, val name: String)
private data class StoryItem(val id: Long, val name: String, val body: String, val mime: String)
private data class CallSpec(val pin: String, val name: String, val mode: String, val id: String = "")
private data class OnlineMessage(val id: Long, val sender: String, val recipient: String, val body: String, val mime: String = "")

private suspend fun request(path: String, token: String = "", payload: JSONObject? = null, method: String = ""): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(API + path).openConnection() as HttpsURLConnection
    try {
        c.connectTimeout = 12000
        c.readTimeout = if (path.startsWith("/stories") || path.startsWith("/avatar") || path.startsWith("/message-media")) 60000 else 12000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json")
        if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer " + token)
        if (method == "DELETE") {
            c.requestMethod = "DELETE"
        } else if (payload != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        }
        val status = c.responseCode
        val result = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (status !in 200..299) throw IllegalStateException(runCatching { JSONObject(result).getString("error") }.getOrDefault("HTTP " + status))
        JSONObject(result)
    } finally { c.disconnect() }
}

private fun qrBitmap(text: String, size: Int = 512): ImageBitmap? {
    return try {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.RGB_565)
        for (x in 0 until size) for (y in 0 until size) bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        bmp.asImageBitmap()
    } catch (_: Exception) { null }
}

// Experimental verified static ECDH: no forward secrecy. Private keys never leave AndroidKeyStore.
private object ChatCrypto {
    private fun store()=java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun alias(pin:String)="bbme_e2_v1_"+pin
    private fun b64(b:ByteArray)=Base64.encodeToString(b,Base64.NO_WRAP)
    private fun un64(s:String)=Base64.decode(s,Base64.DEFAULT)
    @Synchronized fun publicKey(pin:String):String {
        require(Build.VERSION.SDK_INT>=31) { "E2EE membutuhkan Android 12 atau lebih baru" }
        val ks=store(); val a=alias(pin)
        if(!ks.containsAlias(a)) {
            val gen=java.security.KeyPairGenerator.getInstance("EC","AndroidKeyStore")
            gen.initialize(android.security.keystore.KeyGenParameterSpec.Builder(a,android.security.keystore.KeyProperties.PURPOSE_AGREE_KEY).setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1")).build()); gen.generateKeyPair()
        }
        return b64(store().getCertificate(a).publicKey.encoded)
    }
    private fun prefs(c:Context)=c.getSharedPreferences("bbme_verified_keys",Context.MODE_PRIVATE)
    private fun slot(me:String,peer:String)="key_"+me+"_"+peer
    fun trusted(c:Context,me:String,peer:String)=prefs(c).getString(slot(me,peer),null)
    fun verify(c:Context,me:String,peer:String,pub:String) { prefs(c).edit().putString(slot(me,peer),pub).apply() }
    private fun hex(b:ByteArray)=b.joinToString(""){ "%02X".format(it.toInt() and 255) }
    private fun pairInfo(me:String,peer:String,pub:String):ByteArray {
        val own=publicKey(me); return listOf(me+":"+own,peer+":"+pub).sorted().joinToString("|").toByteArray(Charsets.UTF_8)
    }
    fun fingerprint(me:String,peer:String,pub:String):String = hex(java.security.MessageDigest.getInstance("SHA-256").digest(pairInfo(me,peer,pub)))
    private fun hmac(key:ByteArray,data:ByteArray):ByteArray = javax.crypto.Mac.getInstance("HmacSHA256").run { init(javax.crypto.spec.SecretKeySpec(key,"HmacSHA256")); doFinal(data) }
    private fun secret(c:Context,me:String,peer:String):javax.crypto.spec.SecretKeySpec {
        val pub=trusted(c,me,peer) ?: error("Verifikasi kode keamanan kontak terlebih dahulu")
        publicKey(me)
        val remote=java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.X509EncodedKeySpec(un64(pub)))
        val agreement=javax.crypto.KeyAgreement.getInstance("ECDH","AndroidKeyStore")
        agreement.init(store().getKey(alias(me),null)); agreement.doPhase(remote,true)
        val shared=agreement.generateSecret(); val salt=java.security.MessageDigest.getInstance("SHA-256").digest(pairInfo(me,peer,pub))
        val prk=hmac(salt,shared); shared.fill(0)
        val key=hmac(prk,"BBMe AES-GCM v1".toByteArray(Charsets.UTF_8)+byteArrayOf(1)); prk.fill(0)
        return javax.crypto.spec.SecretKeySpec(key,"AES").also { key.fill(0) }
    }
    private fun aad(sender:String,recipient:String,kind:String)=("BBMe-v1|"+sender+"|"+recipient+"|"+kind).toByteArray(Charsets.UTF_8)
    fun encrypt(c:Context,me:String,peer:String,kind:String,plain:ByteArray):String {
        val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,secret(c,me,peer)); cipher.updateAAD(aad(me,peer,kind)); return b64(cipher.iv+cipher.doFinal(plain))
    }
    fun decrypt(c:Context,me:String,sender:String,recipient:String,kind:String,encoded:String):ByteArray {
        require(me==sender||me==recipient); val peer=if(me==sender) recipient else sender; val bytes=un64(encoded); require(bytes.size>=28)
        val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(javax.crypto.Cipher.DECRYPT_MODE,secret(c,me,peer),javax.crypto.spec.GCMParameterSpec(128,bytes.copyOfRange(0,12))); cipher.updateAAD(aad(sender,recipient,kind)); return cipher.doFinal(bytes,12,bytes.size-12)
    }
    suspend fun publish(me:Account) { val pub=withContext(Dispatchers.IO){publicKey(me.pin)}; request("/encryption-key",me.token,JSONObject().put("pub",pub)) }
    suspend fun checked(c:Context,me:Account,peer:String) {
        publish(me); val pub=request("/encryption-key?pin="+peer,me.token).getString("pub"); require(trusted(c,me.pin,peer)==pub) { "Kunci kontak belum diverifikasi atau telah berubah" }
    }
}
private object BbmeAlerts {
    val names = listOf("Bawaan HP", "Classic Beep", "Bright Bells", "Double Tap", "Quick Alert", "Sky Chime", "Silver Ring", "Soft Note", "Rise", "Pulse", "Spark", "Morning", "Triad", "Echo", "Radar", "Momentum", "Nova", "Calm", "Amber", "Orbit", "Cobalt", "Signal", "Retro Beep", "Hening") + listOf("2 Loud (Pos-El)","3 Bells (Pos-El)","Action (Pos-El)","Adventurous (Pos-El)","Astute (Pos-El)","Attentive (Pos-El)","Confirm Remix (Pos-El)","Contentment (Pos-El)","Dimples (Pos-El)","Eager (Pos-El)","Greeter (Pos-El)","Light Speed (Pos-El)","Light Speed Remix (Pos-El)","Mental Note (Pos-El)","Prompt (Pos-El)","Pursuit (Pos-El)","Spirit (Pos-El)","Sunrise (Pos-El)","Urgent 1 (Pos-El)","Urgent 2 (Pos-El)","Zen Spirit (Pos-El)")
    private val notes = listOf(intArrayOf(0,7,12),intArrayOf(12,9,4),intArrayOf(7,7),intArrayOf(0,5,9,12),intArrayOf(2,9,14),intArrayOf(4,11,7,11),intArrayOf(0,4,7),intArrayOf(0,2,7,14),intArrayOf(5,5,12,5),intArrayOf(9,12,16),intArrayOf(0,7,4,12),intArrayOf(0,4,7,12),intArrayOf(12,7,12),intArrayOf(0,1,7,1),intArrayOf(2,7,9,14),intArrayOf(0,12,19),intArrayOf(-5,0,4),intArrayOf(4,7,11),intArrayOf(0,9,5,12),intArrayOf(7,2,9),intArrayOf(0,0,12,12),intArrayOf(7,4,2,0,9))
    private val players = mutableMapOf<String, android.media.MediaPlayer>()
    private var ringingId = ""
    private var suppressedId = ""
    private var callVibrating = false
    fun prefs(c: Context) = c.getSharedPreferences("bbme_alert_sounds", Context.MODE_PRIVATE)
    fun selected(c: Context, kind: String) = prefs(c).getInt("tone_" + kind, if(kind == "call") 0 else if(kind == "ping") 4 else 2).coerceIn(0,names.lastIndex)
    fun channel(kind: String) = when(kind) { "call" -> "calls_v1"; "ping" -> "ping_tones_v1"; else -> "messages_tones_v1" }
    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun vibrator(c:Context) = if(Build.VERSION.SDK_INT>=31) c.getSystemService(VibratorManager::class.java).defaultVibrator else c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    private fun permitted(c:Context,kind:String):Boolean {
        if(!BbmeNotify.allowed(c)) return false
        if(Build.VERSION.SDK_INT>=26 && nm(c).getNotificationChannel(channel(kind))?.importance == NotificationManager.IMPORTANCE_NONE) return false
        return nm(c).currentInterruptionFilter in listOf(NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
    }
    fun stop(key:String) { players.remove(key)?.let { runCatching { it.release() } } }
    private fun toneFile(c:Context,index:Int):File {
        val f=File(c.cacheDir,"bbme-tone-"+index+".wav")
        if(f.exists() && f.length()>44) return f
        val rate=16000; val seq=notes[index-1]; val noteSamples=rate*(125+(index%4)*30)/1000; val gap=rate/20; val count=seq.size*(noteSamples+gap)+rate/3
        java.io.DataOutputStream(f.outputStream().buffered()).use { o ->
            fun le16(x:Int) { o.writeByte(x and 255); o.writeByte((x ushr 8) and 255) }
            fun le32(x:Int) { le16(x and 65535); le16(x ushr 16) }
            o.writeBytes("RIFF"); le32(36+count*2); o.writeBytes("WAVEfmt "); le32(16); le16(1); le16(1); le32(rate); le32(rate*2); le16(2); le16(16); o.writeBytes("data"); le32(count*2)
            for(n in seq) {
                val freq=440.0*Math.pow(2.0,(n+(index%3)*2)/12.0)
                for(i in 0 until noteSamples) { val phase=2.0*Math.PI*freq*i/rate; val envelope=minOf(1.0,i/(rate*0.012),(noteSamples-i)/(rate*0.04)); val sample=(kotlin.math.sin(phase)+0.24*kotlin.math.sin(phase*2.0))*envelope*8500; le16(sample.toInt()) }
                repeat(gap){le16(0)}
            }
            repeat(rate/3){le16(0)}
        }; return f
    }
    fun play(c:Context,kind:String,preview:Boolean=false,loop:Boolean=false) {
        val key=if(preview) "preview" else kind; stop(key)
        val choice=selected(c,kind)
        if(choice==23 || (!preview && (!permitted(c,kind) || audio(c).ringerMode!=AudioManager.RINGER_MODE_NORMAL))) return
        val p=android.media.MediaPlayer()
        try {
            p.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(if(kind=="call") android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE else android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            if(choice==0) p.setDataSource(c,android.media.RingtoneManager.getDefaultUri(if(kind=="call") android.media.RingtoneManager.TYPE_RINGTONE else android.media.RingtoneManager.TYPE_NOTIFICATION)) else p.setDataSource(if(choice>=24) PoselTonePack.file(c,choice-24).absolutePath else toneFile(c,choice).absolutePath)
            p.isLooping=loop; p.setOnCompletionListener { if(players[key]===it) stop(key) }; p.setOnErrorListener { player,_,_ -> if(players[key]===player) stop(key); true }; players[key]=p
            p.setOnPreparedListener { if(players[key]===it) it.start() }; p.prepareAsync()
        } catch(_:Exception){ if(players[key]===p) stop(key) else runCatching { p.release() } }
    }
    fun clearCall(c:Context) { ringingId=""; stop("call"); if(callVibrating){runCatching{vibrator(c).cancel()};callVibrating=false}; nm(c).cancel(9002) }
    fun suppress(c:Context,id:String) { if(id.isNotBlank()) { suppressedId=id; clearCall(c) } }
    fun endById(c:Context,id:String) { if(id.isNotBlank()) { suppressedId=id; if(ringingId==id) clearCall(c) } }
    fun observeCall(c:Context,item:JSONObject?) {
        if(item==null) { clearCall(c); return }
        val id=item.getString("id")
        if(id==suppressedId || !permitted(c,"call")) { clearCall(c); return }
        if(id==ringingId) return
        clearCall(c); ringingId=id
        val label=if(item.optString("mode")=="video") "Panggilan video masuk" else "Panggilan suara masuk"
        nm(c).notify(9002,BbmeNotify.build(c,channel("call"),label,item.optString("name","BBMe")+" • Ketuk untuk membuka"))
        play(c,"call",loop=true)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if(ringingId==id) endById(c,id) }, 90000L)
        if(prefs(c).getBoolean("call_vibrate",true) && audio(c).ringerMode!=AudioManager.RINGER_MODE_SILENT) runCatching {
            val pattern=longArrayOf(0,700,450,700,1600)
            if(Build.VERSION.SDK_INT>=26) vibrator(c).vibrate(VibrationEffect.createWaveform(pattern,0)) else vibrator(c).vibrate(pattern,0)
            callVibrating=true
        }
    }
}
@Composable
private fun AlertSoundSettings() {
    val c=LocalContext.current
    val prefs=BbmeAlerts.prefs(c)
    var vibrate by remember { mutableStateOf(prefs.getBoolean("call_vibrate",true)) }
    DisposableEffect(Unit) { onDispose { BbmeAlerts.stop("preview") } }
    listOf("call" to "Nada panggilan", "message" to "Nada pesan", "ping" to "Nada PING").forEach { (kind,label) ->
        var selected by remember(kind) { mutableStateOf(BbmeAlerts.selected(c,kind)) }
        var expanded by remember(kind) { mutableStateOf(false) }
        Text(label,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()) { Text(BbmeAlerts.names[selected]+" ▾") }
                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { BbmeAlerts.names.forEachIndexed { i,title -> DropdownMenuItem(text={Text(title)},onClick={ selected=i; prefs.edit().putInt("tone_"+kind,i).apply(); expanded=false; BbmeAlerts.play(c,kind,preview=true) }) } }
            }
            TextButton(onClick={BbmeAlerts.play(c,kind,preview=true)}) { Text("Tes") }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { Text("Getar saat panggilan masuk",modifier=Modifier.weight(1f)); Switch(checked=vibrate,onCheckedChange={vibrate=it;prefs.edit().putBoolean("call_vibrate",it).apply()}) }
    Text("Nada BBMe dan Pos-El • pilih berbeda untuk panggilan, pesan dan PING.",color=Color.Gray,fontSize=12.sp)
}
private object BbmeNotify {
    @Volatile var visible = false
    fun markAlert(c:Context,pin:String,id:Long):Boolean {
        val prefs=c.getSharedPreferences("bbme_push_alerts",Context.MODE_PRIVATE)
        val key="seen_"+pin
        val ids=prefs.getStringSet(key,emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toMutableSet()
        if(!ids.add(id))return false
        prefs.edit().putStringSet(key,ids.sortedDescending().take(256).map { it.toString() }.toSet()).apply()
        return true
    }
    fun ensure(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val n = c.getSystemService(NotificationManager::class.java)
            n.createNotificationChannels(listOf(NotificationChannel(BbmeAlerts.channel("message"), "Pesan BBMe (nada pilihan)", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null,null); enableVibration(true) }, NotificationChannel(BbmeAlerts.channel("ping"), "PING! Buzz (nada pilihan)", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null,null); enableVibration(true); vibrationPattern=longArrayOf(0,180,90,180,90,280) }, NotificationChannel(BbmeAlerts.channel("call"), "Panggilan masuk BBMe", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null,null); enableVibration(false) }, NotificationChannel("connection", "Koneksi BBMe", NotificationManager.IMPORTANCE_LOW)))
        }
    }
    fun allowed(c: Context) = (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && c.getSystemService(NotificationManager::class.java).areNotificationsEnabledCompat()
    private fun NotificationManager.areNotificationsEnabledCompat() = Build.VERSION.SDK_INT < 24 || areNotificationsEnabled()
    fun build(c: Context, channel: String, title: String, body: String): Notification {
        val intent=Intent(c,OnlineActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending=PendingIntent.getActivity(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder=if(Build.VERSION.SDK_INT>=26) Notification.Builder(c,channel) else Notification.Builder(c)
        val isCall=channel==BbmeAlerts.channel("call")
        builder.setSmallIcon(if(isCall) android.R.drawable.ic_menu_call else android.R.drawable.ic_dialog_email).setContentTitle(title).setContentText(body).setContentIntent(pending).setAutoCancel(channel!="connection" && !isCall).setOngoing(channel=="connection" || isCall)
        if(channel=="connection") {
            val dot=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(dot).drawCircle(12f,12f,7f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.WHITE })
            builder.setSmallIcon(android.graphics.drawable.Icon.createWithBitmap(dot)).setColor(android.graphics.Color.rgb(46,204,113)).setContentTitle(android.text.SpannableString("●").apply { setSpan(android.text.style.ForegroundColorSpan(android.graphics.Color.rgb(46,204,113)),0,1,0) }).setContentText(null).setShowWhen(false).setOnlyAlertOnce(true)
        }
        if(isCall) builder.setCategory(Notification.CATEGORY_CALL).setPriority(Notification.PRIORITY_HIGH).setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true)
        if(Build.VERSION.SDK_INT<26 && channel!="connection" && !isCall) builder.setDefaults(Notification.DEFAULT_VIBRATE)
        return builder.build()
    }
    fun start(c: Context) { if(allowed(c)) runCatching { val i=Intent(c,BbmeNotificationService::class.java); if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i) else c.startService(i) } }
}
private object BbmePush {
    fun register(c:Context) {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> upload(c.applicationContext,token) }
        }
    }
    fun upload(c:Context,deviceToken:String) {
        val prefs=c.getSharedPreferences("online_account",Context.MODE_PRIVATE)
        val session=prefs.getString("token",null) ?: return
        CoroutineScope(Dispatchers.IO).launch {
            repeat(4) {
                if(prefs.getString("token",null)!=session)return@launch
                try { request("/push-token",session,JSONObject().put("token",deviceToken)); return@launch }
                catch(e:CancellationException){throw e} catch(_:Exception){delay(3000L*(it+1))}
            }
        }
    }
    fun hash(s:String):String = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
}
class BbmeFirebaseService : FirebaseMessagingService() {
    override fun onNewToken(token:String) { BbmePush.upload(applicationContext,token) }
    override fun onMessageReceived(message:RemoteMessage) {
        val data=message.data
        val prefs=getSharedPreferences("online_account",Context.MODE_PRIVATE)
        val pin=prefs.getString("pin",null) ?: return
        val session=prefs.getString("token",null) ?: return
        if(data["recipient"]!=pin || data["session"]!=BbmePush.hash("bbme-push:"+BbmePush.hash(session)))return
        val kind=data["kind"] ?: return
        val id=data["id"] ?: return
        val c=applicationContext
        runBlocking {
            withContext(Dispatchers.Main) {
                if(prefs.getString("token",null)!=session)return@withContext
                BbmeNotify.ensure(c)
                if(kind=="call_end") { BbmeAlerts.endById(c,id); return@withContext }
                if(!BbmeNotify.allowed(c))return@withContext
                if(kind=="call") {
                    val created=data["created"]?.toLongOrNull() ?: return@withContext
                    if(System.currentTimeMillis()-created>=90000L)return@withContext
                    BbmeAlerts.observeCall(c,JSONObject().put("id",id).put("mode",data["mode"] ?: "audio").put("name","Kontak BBMe"))
                } else if(kind=="message" || kind=="ping") {
                    val mid=id.toLongOrNull() ?: return@withContext
                    if(!BbmeNotify.visible && BbmeNotify.markAlert(c,pin,mid)){
                        val title=if(kind=="ping") "PING!!!" else "Pesan baru BBMe"
                        c.getSystemService(NotificationManager::class.java).notify((mid%2000000000L).toInt()+10000,BbmeNotify.build(c,BbmeAlerts.channel(kind),title,"Ketuk untuk membuka BBMe"))
                        BbmeAlerts.play(c,kind)
                    }
                }
            }
        }
    }
}
class BbmeNotificationService : Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var poll: Job?=null
    private var callPoll:Job?=null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        BbmeNotify.ensure(this)
        startForeground(9001,BbmeNotify.build(this,"connection","●",""))
        if(callPoll?.isActive!=true) callPoll=scope.launch {
            val prefs=getSharedPreferences("online_account",Context.MODE_PRIVATE)
            var lastSuccess=android.os.SystemClock.elapsedRealtime()
            while(isActive) {
                val token=prefs.getString("token",null)
                if(token.isNullOrBlank() || !BbmeNotify.allowed(this@BbmeNotificationService)) { BbmeAlerts.clearCall(this@BbmeNotificationService); break }
                try {
                    val calls=request("/calls",token).getJSONArray("calls")
                    BbmeAlerts.observeCall(this@BbmeNotificationService,calls.optJSONObject(0)); lastSuccess=android.os.SystemClock.elapsedRealtime()
                } catch(e:CancellationException){throw e} catch(_:Exception){if(android.os.SystemClock.elapsedRealtime()-lastSuccess>15000) BbmeAlerts.clearCall(this@BbmeNotificationService)}
                delay(1500)
            }
        }
        if(poll?.isActive!=true) poll=scope.launch {
            val prefs=getSharedPreferences("online_account",Context.MODE_PRIVATE)
            while(isActive) {
                val token=prefs.getString("token",null); val pin=prefs.getString("pin",null)
                if(token.isNullOrBlank() || pin.isNullOrBlank() || !BbmeNotify.allowed(this@BbmeNotificationService)) { stopSelf(); break }
                val key="notify_cursor_"+pin; var cursor=prefs.getLong(key,-1L)
                try {
                    val rows=request("/messages?after="+maxOf(0L,cursor),token).getJSONArray("messages")
                    val initial=cursor<0L
                    for(i in 0 until rows.length()) {
                        val m=rows.getJSONObject(i); val id=m.getLong("id"); val sender=m.getString("sender"); val body=m.getString("body"); val ping=body.trim().equals("PING!",true)
                        if(m.getString("recipient")==pin && !BbmeNotify.visible && (!initial || kotlin.math.abs(System.currentTimeMillis()-m.optLong("sent"))<120000L) && BbmeNotify.markAlert(this@BbmeNotificationService,pin,id)) {
                            val name=runCatching { request("/contact?pin="+sender,token).optString("name",sender) }.getOrDefault(sender)
                            val kind=if(ping) "ping" else "message"; getSystemService(NotificationManager::class.java).notify((id%2000000000L).toInt()+10000,BbmeNotify.build(this@BbmeNotificationService,BbmeAlerts.channel(kind),if(ping) "PING! dari "+name else name,if(body.startsWith("E2V1:")) "Pesan terenkripsi" else body)); BbmeAlerts.play(this@BbmeNotificationService,kind)
                        }
                        cursor=maxOf(cursor,id)
                    }
                    prefs.edit().putLong(key,maxOf(cursor,0L)).apply()
                    if(rows.length()==100) { delay(100); continue }
                } catch(e: CancellationException) { throw e } catch(_: Exception) {}
                delay(3000)
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() { BbmeAlerts.clearCall(this); BbmeAlerts.stop("ping"); BbmeAlerts.stop("message"); scope.cancel(); super.onDestroy() }
    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }
}
class OnlineActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); BbmeNotify.visible=true; if(getSharedPreferences("online_account",Context.MODE_PRIVATE).contains("token")) { BbmeNotify.start(this); BbmePush.register(this) } }
    override fun onPause() { BbmeNotify.visible=false; super.onPause() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BbmeNotify.ensure(this)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = ClassicBlue, secondary = Color(0xFF237F91), background = ClassicPaper, surface = Color.White, onSurface = Color(0xFF25384B)), shapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(18.dp))) { OnlineRoot() } }
    }
}

@Composable
private fun OnlineRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("online_account", Context.MODE_PRIVATE) }
    var account by remember { mutableStateOf(prefs.getString("token", null)?.let { Account(prefs.getString("pin", "").orEmpty(), prefs.getString("name", "").orEmpty(), it) }) }
    var name by remember { mutableStateOf("") }
    var authMode by remember { mutableStateOf("login") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf("") }
    var recoveryShown by remember { mutableStateOf("") }
    var linkedUsername by remember { mutableStateOf(prefs.getString("username", "").orEmpty()) }
    var linkDialog by remember { mutableStateOf(false) }
    var migrateDialog by remember { mutableStateOf(false) }
    var oldPin by remember { mutableStateOf("") }
    var migrateCode by remember { mutableStateOf("") }
    fun clearSecrets() { password = ""; confirmPassword = ""; recovery = "" }
    fun validCredentials(): Boolean = username.trim().lowercase().matches(Regex("[a-z0-9._]{3,20}")) && password.length in 6..128
    var pinEntry by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var emojiOpen by remember { mutableStateOf(false) }
    var broadcastText by remember { mutableStateOf("") }
    var broadcastTargets by remember { mutableStateOf(setOf<String>()) }
    var broadcastResult by remember { mutableStateOf("") }
    var active by remember { mutableStateOf<Peer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var connected by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var peerCard by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<Peer?>(null) }
    var pinned by remember { mutableStateOf(prefs.getStringSet("pinned", emptySet()).orEmpty().toSet()) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet()) }
    var statusText by remember { mutableStateOf(prefs.getString("status", "").orEmpty()) }
    fun setPinned(pin: String) { pinned = if (pin in pinned) pinned - pin else pinned + pin; prefs.edit().putStringSet("pinned", pinned).apply() }
    fun showChat(peer: Peer) { hidden = hidden - peer.pin; prefs.edit().putStringSet("hidden", hidden).apply(); active = peer; draft = ""; error = "" }
    val peers = remember { mutableStateListOf<Peer>().apply { prefs.getStringSet("peers", emptySet()).orEmpty().forEach { line -> val parts = line.split("|", limit=2); if (parts.size == 2) add(Peer(parts[0], parts[1])) } } }
    val messages = remember { mutableStateListOf<OnlineMessage>() }
    val receipts = remember { mutableStateMapOf<Long, Int>() }
    val delivered = remember { mutableSetOf<Long>() }
    val read = remember { mutableSetOf<Long>() }
    var call by remember { mutableStateOf<CallSpec?>(null) }
    var incoming by remember { mutableStateOf<CallSpec?>(null) }
    var pendingCall by remember { mutableStateOf<CallSpec?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val pending = pendingCall
        if (pending != null && grants[Manifest.permission.RECORD_AUDIO] == true && (pending.mode != "video" || grants[Manifest.permission.CAMERA] == true)) { BbmeAlerts.suppress(context,pending.id); call = pending; incoming = null }
        else if (pending != null) error = "Izin mikrofon/kamera diperlukan untuk panggilan."
        pendingCall = null
    }
    fun startCall(spec: CallSpec) {
        pendingCall = spec
        permissionLauncher.launch(if (spec.mode == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO))
    }
    val scope = rememberCoroutineScope()
    val me = account
    var trustVersion by remember { mutableStateOf(0) }
    LaunchedEffect(me?.token) { if(me!=null) try { ChatCrypto.publish(me) } catch(e:CancellationException){throw e} catch(_:Exception){} }
    val avatarPhotos = remember { mutableStateMapOf<String, ImageBitmap>() }
    val avatarTimes = remember { mutableMapOf<String, Long>() }
    var photoBusy by remember { mutableStateOf(false) }
    var photoPreview by remember { mutableStateOf(false) }
    var pingFrom by remember { mutableStateOf("") }
    var pingEvent by remember { mutableStateOf(0L) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if(granted) BbmeNotify.start(context) }
    LaunchedEffect(me?.token) {
        if(me==null) context.stopService(Intent(context,BbmeNotificationService::class.java))
        else if(BbmeNotify.allowed(context)) BbmeNotify.start(context)
        else if(Build.VERSION.SDK_INT>=33 && !prefs.getBoolean("notif_asked",false)) { prefs.edit().putBoolean("notif_asked",true).apply(); notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    val shakeX = remember { Animatable(0f) }; val shakeY = remember { Animatable(0f) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val owner = account
        if(uri != null && owner != null) scope.launch {
            photoBusy = true; error = ""
            try { val media = withContext(Dispatchers.IO) { profilePhoto(context,uri) }; val result = request("/avatar",owner.token,JSONObject().put("media",media)); val photo = withContext(Dispatchers.IO) { decodeAvatar(media) }; if(account?.pin == owner.pin && photo != null) { avatarPhotos[owner.pin] = photo; avatarTimes[owner.pin] = result.getLong("updated") } }
            catch(e: CancellationException) { throw e } catch(e: Exception) { error = e.message ?: "Gagal menyimpan foto profil" } finally { photoBusy = false }
        }
    }
    LaunchedEffect(me?.token, peers.map { it.pin }) {
        if(me == null) return@LaunchedEffect
        while(true) {
            for(pin in (listOf(me.pin) + peers.map { it.pin }).distinct()) {
                try { val since = avatarTimes[pin] ?: -1L; val row=request("/avatar?pin="+pin+"&since="+since,me.token); if(!row.optBoolean("unchanged")) { val photo=withContext(Dispatchers.IO) { decodeAvatar(row.optString("media")) }; if(photo==null) avatarPhotos.remove(pin) else avatarPhotos[pin]=photo; avatarTimes[pin]=row.getLong("updated") } } catch(e: CancellationException) { throw e } catch(_: Exception) {}
            }
            delay(30000L)
        }
    }
    LaunchedEffect(pingEvent) {
        if(pingEvent == 0L) return@LaunchedEffect
        if (BbmeNotify.visible || pingEvent<0L) runCatching { val v=if(Build.VERSION.SDK_INT>=31) context.getSystemService(VibratorManager::class.java).defaultVibrator else context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator; if(Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0,180,90,180,90,280),-1)) else v.vibrate(longArrayOf(0,180,90,180,90,280),-1) }
        if (BbmeNotify.visible || pingEvent<0L) BbmeAlerts.play(context,"ping")
        launch { try { repeat(10) { i -> shakeX.animateTo(if(i%2==0) -12f else 12f,tween(85)) }; shakeX.animateTo(0f,tween(100)) } finally { shakeX.snapTo(0f) } }
        launch { try { repeat(10) { i -> shakeY.animateTo(if(i%2==0) 5f else -5f,tween(85)) }; shakeY.animateTo(0f,tween(100)) } finally { shakeY.snapTo(0f) } }
        delay(2600L); pingFrom = ""
    }
    fun clearAccountState() {
        peers.clear(); messages.clear(); receipts.clear(); delivered.clear(); read.clear(); avatarPhotos.clear(); avatarTimes.clear(); pingFrom = ""; pingEvent = 0L
        pinned = emptySet(); hidden = emptySet(); statusText = ""; active = null; incoming = null; call = null; pendingCall = null; options = null; draft = ""; search = ""; tab = 0; connected = false; broadcastTargets = emptySet(); broadcastText = ""; broadcastResult = ""; emojiOpen = false
    }
    fun acceptAccount(j: JSONObject) {
        val a = Account(j.getString("pin"), j.getString("name"), j.getString("token"))
        if (prefs.getString("pin", "") != a.pin) { clearAccountState(); prefs.edit().clear().apply() }
        linkedUsername = j.optString("username")
        prefs.edit().putString("pin", a.pin).putString("name", a.name).putString("token", a.token).putString("username", linkedUsername).apply()
        account = a; recoveryShown = j.optString("recovery"); clearSecrets(); BbmePush.register(context)
    }
    suspend fun syncContacts(token: String) {
        for (batch in peers.map { it.pin }.chunked(100)) request("/contacts", token, JSONObject().put("pins", JSONArray(batch)))
        val arr = request("/contacts", token).getJSONArray("contacts")
        for (i in 0 until arr.length()) { val j = arr.getJSONObject(i); val p = Peer(j.getString("pin"), j.getString("name")); val index = peers.indexOfFirst { it.pin == p.pin }; if (index == -1) peers.add(p) else peers[index] = p }
        prefs.edit().putStringSet("peers", peers.map { it.pin + "|" + it.name }.toSet()).apply()
    }
    suspend fun sendOnline(target: String, body: String) {
        val token = me?.token ?: return
        val owner=me ?: return
        val wire=if(body=="PING!" || body.matches(Regex("MIGRASI BBMe [A-F0-9]{32}"))) body else {
            ChatCrypto.checked(context,owner,target)
            "E2V1:"+withContext(Dispatchers.IO){ChatCrypto.encrypt(context,owner.pin,target,"text",body.toByteArray(Charsets.UTF_8))}
        }
        val j = request("/messages", token, JSONObject().put("to", target).put("body", wire))
        val m = OnlineMessage(j.getLong("id"), j.getString("sender"), j.getString("recipient"), j.getString("body"), j.optString("mime"))
        if (messages.none { it.id == m.id }) messages.add(m)
    }
    fun addPeer(peer: Peer) {
        val index = peers.indexOfFirst { it.pin == peer.pin }
        if (index == -1) peers.add(peer) else peers[index] = peer
        prefs.edit().putStringSet("peers", peers.map { it.pin + "|" + it.name }.toSet()).apply()
    }
    BackHandler(active != null || tab != 0) { if (active != null) { active = null; draft = "" } else { tab = if (tab == 6) 5 else 0; search = "" } }
    LaunchedEffect(me?.token) {
        if (me == null) return@LaunchedEffect
        var cursor = 0L
        var initialPingSync = true
        var syncAt = 0L
        while (true) {
            try {
                if (System.currentTimeMillis() >= syncAt) {
                    val j = request("/credentials", me.token); linkedUsername = j.optString("username"); prefs.edit().putString("username", linkedUsername).apply()
                    syncContacts(me.token); syncAt = System.currentTimeMillis() + 30000L
                }
                val array = request("/messages?after=" + cursor, me.token).getJSONArray("messages")
                for (i in 0 until array.length()) {
                    val j = array.getJSONObject(i)
                    val m = OnlineMessage(j.getLong("id"), j.getString("sender"), j.getString("recipient"), j.getString("body"), j.optString("mime"))
                    if (messages.none { it.id == m.id }) { messages.add(m); if (!initialPingSync && BbmeNotify.visible && m.recipient==me.pin && !m.body.trim().equals("PING!",true)) BbmeAlerts.play(context,"message") }
                    val other = if (m.sender == me.pin) m.recipient else m.sender
                    if (peers.none { it.pin == other }) {
                        val contact = request("/contact?pin=" + other, me.token)
                        addPeer(Peer(other, contact.getString("name")))
                    }
                    if(m.recipient == me.pin && m.body.trim().equals("PING!",true) && m.id > prefs.getLong("ping_seen_" + me.pin,0L)) {
                        prefs.edit().putLong("ping_seen_" + me.pin,m.id).apply()
                        if(!initialPingSync || kotlin.math.abs(System.currentTimeMillis() - j.optLong("sent",0L)) <= 600000L) { pingFrom = peers.firstOrNull { it.pin == m.sender }?.name ?: m.sender; pingEvent = m.id }
                    }
                    cursor = maxOf(cursor, m.id)
                }
                if(array.length()<100) initialPingSync=false
                connected = true
                val pendingDelivery = messages.filter { it.recipient == me.pin && it.id !in delivered }.take(100).map { it.id }
                if (pendingDelivery.isNotEmpty()) {
                    request("/receipts", me.token, JSONObject().put("kind", "delivered").put("ids", JSONArray(pendingDelivery)))
                    delivered.addAll(pendingDelivery)
                }
                val outgoing = messages.filter { it.sender == me.pin && receipts[it.id] != 2 }.map { it.id }
                for (batch in outgoing.chunked(100)) {
                    val rs = request("/receipts?ids=" + batch.joinToString(","), me.token).getJSONArray("receipts")
                    for (i in 0 until rs.length()) { val item = rs.getJSONObject(i); receipts[item.getLong("id")] = if (item.getLong("read_at") > 0) 2 else 1 }
                }
                delay(if (array.length() == 100) 100L else 2500L)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { connected = false; delay(5000) }
        }
    }
    LaunchedEffect(me?.token, call) {
        if (me == null || call != null) return@LaunchedEffect
        while (true) {
            try {
                val arr = request("/calls", me.token).getJSONArray("calls")
                val previous = incoming
                val available = (0 until arr.length()).map { i -> arr.getJSONObject(i) }
                if (previous != null && available.none { it.getString("id") == previous.id }) {
                    if (pendingCall?.id == previous.id) pendingCall = null
                    BbmeAlerts.clearCall(context)
                    android.widget.Toast.makeText(context, "Panggilan diakhiri", android.widget.Toast.LENGTH_SHORT).show()
                }
                val j = available.firstOrNull { it.getString("id") == previous?.id } ?: available.firstOrNull()
                incoming = j?.let { CallSpec(it.getString("caller"), it.getString("name"), it.getString("mode"), it.getString("id")) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            delay(1000)
        }
    }
    if (me != null && call != null) { CallScreen(call!!, me.token) { call = null }; return }
    if (me != null && incoming != null) {
        val c = incoming!!
        AlertDialog(onDismissRequest = {}, title = { Text("Panggilan " + if (c.mode == "video") "video" else "suara") }, text = { Text(c.name + " memanggil Anda") }, confirmButton = { TextButton(onClick = { if (pendingCall == null) startCall(c) }) { Text("Terima") } }, dismissButton = { TextButton(onClick = { BbmeAlerts.suppress(context,c.id); incoming = null; scope.launch { try { request("/call", me.token, JSONObject().put("id", c.id).put("action", "end")) } catch (e: CancellationException) { throw e } catch (_: Exception) {} } }) { Text("Tolak") } })
    }
    if (me != null && migrateDialog) AlertDialog(onDismissRequest = { if (!busy) { migrateDialog = false; migrateCode = "" } }, title = { Text("Pindahkan PIN lama") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Hanya pindahkan akun milikmu sendiri. Aplikasi lama harus masih bisa mengirim pesan. PIN publik saja tidak cukup.")
        OutlinedTextField(oldPin, { oldPin = it.uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(12) }, label = { Text("PIN lama") }, enabled = migrateCode.isBlank(), singleLine = true)
        if (migrateCode.isNotBlank()) {
            Text("1. Buka BBMe lama. Tambah PIN sementara ini: " + me.pin, fontWeight = FontWeight.Bold)
            Text("2. Kirim pesan berikut persis ke PIN sementara. Kode berlaku 10 menit dan memindahkan akses akun lama ke akun ini. Jangan kirim ke orang lain.")
            Text(migrateCode, color = ClassicBlue, fontWeight = FontWeight.Bold)
            TextButton(onClick = { val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; cm.setPrimaryClip(android.content.ClipData.newPlainText("Kode migrasi", migrateCode)) }) { Text("Salin pesan migrasi") }
            Text("3. Kembali ke BBMe baru, tekan Pindahkan. Aplikasi lama akan keluar akses; PIN dan pesan lama tetap di server.")
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    } }, confirmButton = { TextButton(enabled = !busy && oldPin.length == 12 && oldPin != me.pin, onClick = { busy = true; error = ""; scope.launch { try { val data = JSONObject().put("oldPin", oldPin).put("action", if (migrateCode.isBlank()) "start" else "finish").put("code", migrateCode); val result = request("/migration", me.token, data); if (migrateCode.isBlank()) migrateCode = result.getString("code") else { migrateDialog = false; migrateCode = ""; acceptAccount(result) } } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Migrasi gagal" } finally { busy = false } } }) { Text(if (migrateCode.isBlank()) "Buat kode" else "Pindahkan") } }, dismissButton = { TextButton(enabled = !busy, onClick = { migrateDialog = false; migrateCode = ""; error = "" }) { Text("Batal") } })
    if (recoveryShown.isNotBlank()) AlertDialog(onDismissRequest = {}, title = { Text("Simpan kode pemulihan") }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("Kode ini hanya ditampilkan sekali. Simpan di tempat pribadi. Kode dapat mengganti sandi; jangan bagikan kepada teman."); Text(recoveryShown.chunked(4).joinToString("-"), color = ClassicBlue, fontWeight = FontWeight.Bold, fontSize = 18.sp) } }, confirmButton = { TextButton(onClick = { recoveryShown = "" }) { Text("Sudah saya simpan") } })
    if (me != null && linkDialog) AlertDialog(onDismissRequest = { if (!busy) { linkDialog = false; clearSecrets() } }, title = { Text("Amankan PIN lama") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Buat akun masuk untuk PIN " + me.pin + ". Semua pesan tetap memakai PIN ini.")
        OutlinedTextField(username, { username = it.take(20) }, label = { Text("Username") }, singleLine = true)
        OutlinedTextField(password, { password = it.take(128) }, label = { Text("Sandi minimal 6 karakter") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        OutlinedTextField(confirmPassword, { confirmPassword = it.take(128) }, label = { Text("Ulangi sandi") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    } }, confirmButton = { TextButton(enabled = !busy && validCredentials() && password == confirmPassword, onClick = { busy = true; error = ""; scope.launch { try { val j = request("/credentials", me.token, JSONObject().put("username", username.trim().lowercase()).put("password", password)); linkedUsername = j.getString("username"); prefs.edit().putString("username", linkedUsername).apply(); recoveryShown = j.getString("recovery"); linkDialog = false; clearSecrets(); syncContacts(me.token) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal mengaitkan akun" } finally { busy = false } } }) { Text("Simpan akun") } }, dismissButton = { TextButton(enabled = !busy, onClick = { linkDialog = false; clearSecrets() }) { Text("Batal") } })
    Surface(Modifier.fillMaxSize(), color = ClassicPaper) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().graphicsLayer { translationX = shakeX.value.dp.toPx(); translationY = shakeY.value.dp.toPx() }) {
            Row(Modifier.fillMaxWidth().background(ClassicGradient).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (active != null || tab == 6) IconButton(onClick = { if (active != null) { active = null; draft = "" } else tab = 5 }, modifier = Modifier.semantics { contentDescription = "Kembali" }) { Text("‹", color = Color.White, fontSize = 34.sp) }
                if (me != null && tab != 6) { Box(Modifier.clickable { if (active != null) peerCard = true else tab = 3 }) { ClassicAvatar(active?.name ?: me.name, photo = avatarPhotos[active?.pin ?: me.pin]) }; Spacer(Modifier.width(10.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(active?.name ?: if (tab == 3 && me != null) "Profil BBMe" else if (tab == 5 && me != null) "Pengaturan" else if (tab == 6 && me != null) "Tentang BBMe" else me?.name ?: "BBMe", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (me == null) Text("Pesan pribadi • PIN", color = Color(0xFFE0F3FF), fontSize = 12.sp) else { Spacer(Modifier.height(5.dp)); ConnectionDot(connected) }
                }
                active?.let { p -> IconButton(onClick = { startCall(CallSpec(p.pin,p.name,"audio")) }, modifier = Modifier.semantics { contentDescription = "Panggilan suara" }) { CallGlyph(false) }; IconButton(onClick = { startCall(CallSpec(p.pin,p.name,"video")) }, modifier = Modifier.semantics { contentDescription = "Panggilan video" }) { CallGlyph(true) } }
            }
            if(pingFrom.isNotBlank()) Row(Modifier.fillMaxWidth().background(Color(0xFFD32F2F)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Text("PING!  •  " + pingFrom, color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp) }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            if (me == null) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Spacer(Modifier.height(20.dp))
                    Image(painterResource(R.drawable.bbme_logo), contentDescription = "BBMe", modifier = Modifier.size(94.dp))
                    Text(when(authMode) { "register" -> "Buat BBMe ID"; "recover" -> "Pulihkan akun"; else -> "Masuk BBMe" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(if (authMode == "recover") "Gunakan kode pemulihan untuk membuat sandi baru dan mendapatkan kembali PIN lama." else "Username dan sandi saja. Tidak perlu email atau nomor HP.", color = Color.Gray, fontSize = 13.sp)
                    if (authMode == "register") OutlinedTextField(name, { name = it.take(80) }, label = { Text("Nama tampilan (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(username, { username = it.take(20) }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (authMode == "recover") OutlinedTextField(recovery, { recovery = it.take(48) }, label = { Text("Kode pemulihan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it.take(128) }, label = { Text(if (authMode == "recover") "Sandi baru" else "Sandi") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (authMode != "login") OutlinedTextField(confirmPassword, { confirmPassword = it.take(128) }, label = { Text("Ulangi sandi (minimal 6 karakter)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && validCredentials() && (authMode == "login" || password == confirmPassword) && (authMode != "recover" || recovery.isNotBlank()), onClick = {
                        busy = true; error = ""; val mode = authMode
                        scope.launch { try {
                            val user = username.trim().lowercase()
                            val payload = JSONObject().put("username", user).put("password", password)
                            if (mode == "register") payload.put("name", name.trim().ifEmpty { user })
                            if (mode == "recover") payload.put("recovery", recovery)
                            acceptAccount(request("/" + mode, payload = payload))
                        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Koneksi gagal" } finally { busy = false } }
                    }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(if (busy) "Memproses..." else when(authMode) { "register" -> "Daftar"; "recover" -> "Pulihkan PIN"; else -> "Masuk" }) }
                    if (authMode == "login") {
                        TextButton(enabled = !busy, onClick = { authMode = "register"; clearSecrets(); error = "" }) { Text("Belum punya akun? Daftar") }
                        TextButton(enabled = !busy, onClick = { authMode = "recover"; clearSecrets(); error = "" }) { Text("Lupa PIN / sandi?") }
                    } else TextButton(enabled = !busy, onClick = { authMode = "login"; clearSecrets(); error = "" }) { Text("Kembali ke masuk") }
                }
            } else if (active == null) {
                when (tab) {
                    0, 1 -> {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (tab == 0) "Percakapan" else "Kontak saya", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showAdd = true; pinEntry = "" }) { Text("+ Tambah PIN") }
                        }
                        OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, placeholder = { Text(if (tab == 0) "Cari percakapan" else "Cari nama atau PIN") }, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
                        val candidates = peers.filter { (tab == 1 || it.pin !in hidden) && (it.name.contains(search, true) || it.pin.contains(search, true)) }.sortedWith(compareByDescending<Peer> { it.pin in pinned }.thenByDescending { p -> messages.filter { it.sender == p.pin || it.recipient == p.pin }.maxOfOrNull { it.id } ?: 0L }.thenBy { it.name })
                        if (candidates.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Image(painterResource(R.drawable.bbme_logo), contentDescription = null, modifier = Modifier.size(66.dp)); Text(if (search.isNotBlank()) "Tidak ada hasil" else if (tab == 0) "Belum ada percakapan" else "Belum ada kontak", style = MaterialTheme.typography.titleMedium)
                                    Text(if (search.isNotBlank()) "Coba kata pencarian lain." else "Tambahkan PIN teman untuk mulai mengobrol.", color = Color.Gray)
                                    if (search.isBlank()) Button(onClick = { showAdd = true; pinEntry = "" }) { Text("Tambah teman") }
                                }
                            }
                        } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(candidates, key = { it.pin }) { p ->
                                val last = messages.filter { it.sender == p.pin || it.recipient == p.pin }.maxByOrNull { it.id }
                                Row(Modifier.fillMaxWidth().background(Color.White).clickable { showChat(p) }.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ClassicAvatar(p.name, 50, avatarPhotos[p.pin])
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text((if (p.pin in pinned) "📌 " else "") + p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (tab == 1) p.pin else last?.body?.let { if(it.startsWith("E2V1:")) "🔒 Pesan terenkripsi" else it } ?: "Mulai percakapan", color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(onClick = { options = p }) { Text("⋮", fontSize = 23.sp) }
                                }
                                HorizontalDivider(Modifier.padding(start = 78.dp))
                            }
                        }
                    }
                    2 -> OnlineStories(me.token, Modifier.weight(1f).fillMaxWidth())
                    4 -> Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Broadcast", style = MaterialTheme.typography.titleLarge)
                        Text("Kirim pesan pribadi yang sama ke kontak pilihan.", color = Color.Gray)
                        OutlinedTextField(broadcastText, { broadcastText = it.take(4000) }, label = { Text("Pesan siaran") }, modifier = Modifier.fillMaxWidth(), maxLines = 4, enabled = !busy)
                        if (peers.isEmpty()) Text("Tambahkan kontak terlebih dahulu.")
                        LazyColumn(Modifier.weight(1f)) {
                            items(peers.sortedBy { it.name }, key = { it.pin }) { peer ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = peer.pin in broadcastTargets, enabled = !busy, onCheckedChange = { checked -> broadcastTargets = if (checked) broadcastTargets + peer.pin else broadcastTargets - peer.pin })
                                    Text(peer.name, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        if (broadcastResult.isNotBlank()) Text(broadcastResult)
                        Button(enabled = !busy && broadcastTargets.isNotEmpty() && broadcastText.isNotBlank(), onClick = {
                            val targets = broadcastTargets.toList(); val body = broadcastText.trim(); busy = true; broadcastResult = ""
                            scope.launch {
                                var count = 0; val failed = mutableSetOf<String>()
                                try { for (target in targets) { try { sendOnline(target, body); count++ } catch (e: CancellationException) { throw e } catch (_: Exception) { failed.add(target) } }; broadcastResult = "Terkirim ke " + count + " kontak. Gagal: " + failed.size; broadcastTargets = failed; if (failed.isEmpty()) broadcastText = "" } finally { busy = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Mengirim..." else "Kirim ke " + broadcastTargets.size + " kontak") }
                    }
                    5 -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("AKUN", color = ClassicBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { tab = 3 }) { Text("Profil, status dan PIN") }
                        if (linkedUsername.isBlank()) TextButton(enabled = !busy, onClick = { username = ""; clearSecrets(); error = ""; linkDialog = true }) { Text("Kaitkan username dan sandi ke PIN lama") }
                        else {
                            Text("Username: " + linkedUsername)
                            TextButton(enabled = !busy, onClick = { oldPin = ""; migrateCode = ""; error = ""; migrateDialog = true }) { Text("Pindahkan PIN dari BBMe lama") }
                            TextButton(enabled = !busy, onClick = { busy = true; error = ""; scope.launch { try { syncContacts(me.token); runCatching { request("/push-token",me.token,JSONObject().put("action","remove")) }; prefs.edit().remove("token").apply(); account = null; username = linkedUsername; linkedUsername = ""; clearSecrets(); clearAccountState(); authMode = "login" } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal sinkronisasi kontak" } finally { busy = false } } }) { Text("Keluar akun") }
                        }
                        HorizontalDivider()
                        Text("NOTIFIKASI & PING", color = ClassicBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName)) }) { Text("Aktifkan / atur notifikasi") }
                        TextButton(onClick = { pingFrom="Tes PING"; pingEvent=-System.nanoTime() }) { Text("Tes suara dan getaran PING") }
                        AlertSoundSettings()
                        HorizontalDivider()
                        Text("KONEKSI", color = ClassicBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        ConnectionDot(connected, 13)
                        Text("Notifikasi panggilan dapat masuk di latar belakang melalui FCM; ketuk untuk menerima.", color = Color.Gray)
                        HorizontalDivider()
                        Text("PRIVASI", color = ClassicBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("E2EE beta untuk chat dan lampiran setelah verifikasi kontak. Story, PING, panggilan dan pesan lama belum termasuk. Kunci hanya di perangkat; jangan hapus data aplikasi.", color = Color.Gray)
                        TextButton(onClick = { showDelete = true }) { Text("Hapus akun", color = Color.Red) }
                        HorizontalDivider()
                        TextButton(onClick = { tab = 6 }) { Text("Tentang BBMe  ›") }
                    }
                    6 -> AboutBBMe(connected, Modifier.weight(1f).fillMaxWidth())
                    3 -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.clickable { if(avatarPhotos[me.pin]!=null) photoPreview=true else if(!photoBusy) picker.launch("image/*") }) { ClassicAvatar(me.name,100,avatarPhotos[me.pin]) }
                        Row { TextButton(enabled = !photoBusy, onClick = { picker.launch("image/*") }) { Text(if(photoBusy) "Mengunggah..." else "Ganti foto profil") }; if(avatarPhotos[me.pin]!=null) TextButton(enabled=!photoBusy,onClick={ photoBusy=true; scope.launch { try { val j=request("/avatar",me.token,JSONObject().put("media","")); avatarPhotos.remove(me.pin); avatarTimes[me.pin]=j.getLong("updated") } catch(e: CancellationException){throw e} catch(e:Exception){error=e.message ?: "Gagal menghapus foto"} finally {photoBusy=false} } }) { Text("Hapus") } }
                        if(photoPreview) AlertDialog(onDismissRequest={photoPreview=false},title={Text("Foto profil")},text={avatarPhotos[me.pin]?.let { Image(it,contentDescription="Foto profil",modifier=Modifier.fillMaxWidth(),contentScale=ContentScale.Fit) }},confirmButton={TextButton(onClick={photoPreview=false}){Text("Tutup")}})
                        Text(me.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("PIN BBMe", color = Color.Gray)
                        Text(me.pin, style = MaterialTheme.typography.headlineMedium, color = ClassicBlue, fontWeight = FontWeight.Bold)
                        if (linkedUsername.isBlank()) TextButton(enabled = !busy, onClick = { username = ""; clearSecrets(); error = ""; linkDialog = true }) { Text("Amankan PIN: buat username dan sandi") } else { Text("Username: " + linkedUsername, color = Color.Gray); TextButton(enabled = !busy, onClick = { oldPin = ""; migrateCode = ""; error = ""; migrateDialog = true }) { Text("Pindahkan PIN dari BBMe lama") } }
                        val qr = remember(me.pin) { qrBitmap(me.pin) }
                        if (qr != null) Image(qr, contentDescription = "Barcode PIN saya", modifier = Modifier.size(180.dp))
                        Text("Minta teman memindai barcode ini untuk menambah kamu.", color = Color.Gray)
                        Button(onClick = { val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; cm.setPrimaryClip(android.content.ClipData.newPlainText("BBMe PIN", me.pin)) }) { Text("Salin PIN") }
                        OutlinedTextField(statusText, { statusText = it.take(100); prefs.edit().putString("status", statusText).apply() }, label = { Text("Status pribadi (lokal)") }, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = { val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "PIN BBMe saya: " + me.pin) }; context.startActivity(android.content.Intent.createChooser(share, "Bagikan PIN")) }) { Text("Bagikan PIN") }
                        TextButton(onClick = { showDelete = true }) { Text("Hapus akun saya", color = Color.Red) }
                        Text("BBMe Beta • Chat E2EE setelah verifikasi kontak.", color = Color.Gray)
                        Text("Panggilan eksperimental; ketuk notifikasi panggilan untuk menerima. Grup belum tersedia.", color = Color.Gray)
                    }
                }
                Row(Modifier.fillMaxWidth().background(ClassicNavy), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { menuOpen = true }) { Text("☰", color = Color.White, fontSize = 23.sp) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            listOf(2 to "Story / pembaruan", 4 to "Broadcast", 3 to "Profil dan PIN", 5 to "Pengaturan", 6 to "Tentang BBMe").forEach { (index, title) ->
                                DropdownMenuItem(text = { Text(title) }, onClick = { tab = index; menuOpen = false; search = ""; error = "" })
                            }
                        }
                    }
                    listOf(0 to "Chat", 1 to "Kontak", 2 to "Story", 3 to "Profil").forEach { (index, label) ->
                        Column(Modifier.weight(1f).clickable { tab = index; search = ""; error = "" }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.width(28.dp).height(3.dp).background(if (tab == index) Color(0xFF68D8FF) else Color.Transparent, RoundedCornerShape(2.dp)))
                            Spacer(Modifier.height(4.dp)); NavGlyph(index, if (tab == index) Color(0xFF68D8FF) else Color(0xFFD0DDE9))
                            Text(label, color = if (tab == index) Color(0xFF68D8FF) else Color.White, fontSize = 11.sp, fontWeight = if(tab == index) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                if (showDelete) AlertDialog(onDismissRequest = { showDelete = false }, title = { Text("Hapus akun?") }, text = { Text("Akun " + me.name + " (" + me.pin + ") dan semua pesannya akan dihapus dari server dan tidak bisa kembali.") }, confirmButton = { TextButton(onClick = { showDelete = false; busy = true; error = ""; scope.launch { try { request("/account", me.token, method = "DELETE"); prefs.edit().clear().apply(); account = null; peers.clear(); messages.clear(); pinned = emptySet(); hidden = emptySet(); statusText = ""; active = null; tab = 0 } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal menghapus akun" } finally { busy = false } } }) { Text("Hapus", color = Color.Red) } }, dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Batal") } })
                fun addFriendByPin(pin: String) {
                    busy = true; error = ""
                    scope.launch {
                        try { val j = request("/contact?pin=" + pin, me.token); val peer = Peer(j.getString("pin"), j.getString("name")); addPeer(peer); pinEntry = ""; showAdd = false; tab = 0; showChat(peer) }
                        catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal menambah kontak" } finally { busy = false }
                    }
                }
                fun scanPin() {
                    val act = context as? Activity ?: run { error = "Tidak bisa membuka kamera"; return }
                    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(act, options).startScan()
                        .addOnSuccessListener { barcode ->
                            val raw = (barcode.rawValue ?: "").uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(12)
                            if (raw.length == 12 && raw != me.pin) addFriendByPin(raw) else error = "Barcode bukan PIN BBMe yang benar"
                        }
                        .addOnFailureListener { e -> error = e.message ?: "Scan gagal" }
                        .addOnCanceledListener { }
                }
                if (showAdd) AlertDialog(onDismissRequest = { showAdd = false }, title = { Text("Tambah teman") }, text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Masukkan PIN BBMe teman (12 karakter).")
                        OutlinedTextField(pinEntry, { pinEntry = it.uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(12) }, label = { Text("PIN teman") }, singleLine = true)
                        TextButton(onClick = { scanPin() }) { Text("Scan barcode PIN") }
                        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }, confirmButton = {
                    TextButton(enabled = !busy && pinEntry.length == 12 && pinEntry != me.pin, onClick = { addFriendByPin(pinEntry) }) { Text(if (busy) "Mencari..." else "Tambah") }
                }, dismissButton = { TextButton(onClick = { showAdd = false; error = "" }) { Text("Batal") } })
                options?.let { p -> AlertDialog(onDismissRequest = { options = null }, title = { Text(p.name) }, text = {
                    Column {
                        TextButton(onClick = { setPinned(p.pin); options = null }) { Text(if (p.pin in pinned) "Lepas pin chat" else "Pin chat") }
                        TextButton(onClick = { hidden = hidden + p.pin; prefs.edit().putStringSet("hidden", hidden).apply(); options = null }) { Text("Sembunyikan chat dari daftar") }
                        Text("Riwayat pesan tidak dihapus dari server.", color = Color.Gray)
                    }
                }, confirmButton = { TextButton(onClick = { options = null }) { Text("Tutup") } }) }
            } else {
                val p = active!!
                var verification by remember(p.pin) { mutableStateOf(false) }
                var remoteKey by remember(p.pin) { mutableStateOf("") }
                var safetyCode by remember(p.pin) { mutableStateOf("") }
                var compareCode by remember(p.pin) { mutableStateOf("") }
                var verificationError by remember(p.pin) { mutableStateOf("") }
                val trusted = remember(p.pin,trustVersion) { ChatCrypto.trusted(context,me.pin,p.pin)!=null }
                TextButton(onClick={ verification=true; remoteKey=""; safetyCode=""; compareCode=""; verificationError=""; scope.launch { try { ChatCrypto.publish(me); val key=request("/encryption-key?pin="+p.pin,me.token).getString("pub"); safetyCode=withContext(Dispatchers.IO){ChatCrypto.fingerprint(me.pin,p.pin,key)}; remoteKey=key } catch(e:CancellationException){throw e} catch(e:Exception){verificationError=e.message ?: "Verifikasi gagal"} } }) { Text(if(trusted) "🔒 Kunci kontak tersimpan • cek kode" else "🔐 Verifikasi keamanan kontak") }
                if(verification) AlertDialog(onDismissRequest={verification=false},title={Text("Verifikasi E2EE beta")},text={Column(Modifier.verticalScroll(rememberScrollState())) { Text("Bandingkan kode 64 karakter dengan teman melalui tatap muka atau jalur lain yang tepercaya. Jangan gunakan chat BBMe ini untuk membandingkan."); Text(safetyCode.chunked(8).joinToString(" "),fontWeight=FontWeight.Bold); OutlinedTextField(compareCode,{compareCode=it.uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(64)},label={Text("Kode dari HP teman")}); if(verificationError.isNotBlank()) Text(verificationError,color=Color.Red) }},confirmButton={TextButton(enabled=remoteKey.isNotBlank() && compareCode==safetyCode,onClick={ChatCrypto.verify(context,me.pin,p.pin,remoteKey);trustVersion++;verification=false}){Text("Kode cocok • verifikasi")}},dismissButton={TextButton(onClick={verification=false}){Text("Batal")}})
                if (peerCard) AlertDialog(onDismissRequest = { peerCard = false }, title = { Text("Kontak BBMe") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { ClassicAvatar(p.name, 88, avatarPhotos[p.pin]); Spacer(Modifier.height(12.dp)); Text(p.name, fontWeight = FontWeight.Bold, fontSize = 20.sp); Text(p.pin, color = ClassicBlue, fontSize = 22.sp) } }, confirmButton = { TextButton(onClick = { val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", p.pin)); peerCard = false }) { Text("Salin PIN") } }, dismissButton = { TextButton(onClick = { peerCard = false }) { Text("Tutup") } })
                var selectedMessage by remember(p.pin) { mutableStateOf<OnlineMessage?>(null) }
                var mediaBusy by remember(p.pin) { mutableStateOf(false) }
                val attachment = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                    if(uri!=null) scope.launch {
                        mediaBusy=true; error=""
                        try {
                            ChatCrypto.checked(context,me,p.pin)
                            val payload=withContext(Dispatchers.IO) {
                                val mime=context.contentResolver.getType(uri).orEmpty()
                                require(mime in listOf("image/jpeg","image/png","image/webp","video/mp4")) { "Pilih JPG, PNG, WebP atau MP4" }
                                val data=context.contentResolver.openInputStream(uri)?.use { input -> val out=java.io.ByteArrayOutputStream(); val buffer=ByteArray(8192); while(true) { val n=input.read(buffer); if(n<0) break; require(out.size()+n<=8388608) { "Media maksimal 8 MB" }; out.write(buffer,0,n) }; out.toByteArray() } ?: error("File gagal dibaca")
                                JSONObject().put("to",p.pin).put("mime","e2:"+mime).put("media",ChatCrypto.encrypt(context,me.pin,p.pin,"media:"+mime,data))
                            }
                            val j=request("/message-media",me.token,payload); val m=OnlineMessage(j.getLong("id"),j.getString("sender"),j.getString("recipient"),j.getString("body"),j.getString("mime")); if(messages.none { it.id==m.id }) messages.add(m)
                        } catch(e:CancellationException) { throw e } catch(e:Exception) { error=e.message ?: "Lampiran gagal terkirim" } finally { mediaBusy=false }
                    }
                }
                selectedMessage?.let { item -> ChatMediaDialog(item,me.token,me.pin) { selectedMessage=null } }
                val thread = messages.filter { (it.sender == me.pin && it.recipient == p.pin) || (it.sender == p.pin && it.recipient == me.pin) }.sortedBy { it.id }
                val listState = rememberLazyListState()
                LaunchedEffect(thread.size, p.pin) { if (thread.isNotEmpty()) listState.scrollToItem(thread.lastIndex) }
                LaunchedEffect(p.pin, me.token) {
                    while (true) {
                        if ((context as? Activity)?.hasWindowFocus() == true) {
                            val visible = listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Long }
                            val ids = messages.filter { it.id in visible && it.sender == p.pin && it.recipient == me.pin && it.id !in read }.map { it.id }.take(100)
                            if (ids.isNotEmpty()) try { request("/receipts", me.token, JSONObject().put("kind", "read").put("ids", JSONArray(ids))); read.addAll(ids) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                        }
                        delay(1000)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(thread, key = { it.id }) { m ->
                        val mine = m.sender == me.pin
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
                            if(!mine) { ClassicAvatar(p.name, 30, avatarPhotos[p.pin]); Spacer(Modifier.width(6.dp)) }
                            Column(Modifier.weight(1f, fill = false).widthIn(max = 290.dp).background(if (mine) Color(0xFFD4EEF9) else Color.White, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (mine) 16.dp else 4.dp, bottomEnd = if (mine) 4.dp else 16.dp)).padding(12.dp)) {
                                Text(if (mine) me.name else p.name, fontSize = 11.sp, color = ClassicBlue, fontWeight = FontWeight.Bold)
                                if(m.mime.isNotBlank()) { TextButton(onClick={selectedMessage=m}) { Text(if(m.mime.contains("image/")) "📷 Lihat foto" else "▶ Putar video") }; Text(if(m.mime.startsWith("e2:")) "🔒 Lampiran terenkripsi" else "Lampiran lama • tanpa E2EE",fontSize=10.sp,color=Color.Gray) } else if (m.body == "PING!") Text("⚡ PING!", color = Color(0xFF1675C1), fontWeight = FontWeight.Bold) else if(m.body.startsWith("E2V1:")) {
                                    val plain by produceState("🔒 Membuka pesan…",m.body,trustVersion,me.pin) { value=withContext(Dispatchers.IO){runCatching { String(ChatCrypto.decrypt(context,me.pin,m.sender,m.recipient,"text",m.body.removePrefix("E2V1:")),Charsets.UTF_8) }.getOrDefault("🔒 Pesan terkunci / kunci tidak cocok")} }
                                    Text(plain); Text("E2EE beta",fontSize=10.sp,color=Color.Gray)
                                } else { Text(m.body); Text("Tanpa E2EE",fontSize=10.sp,color=Color.Gray) }
                                if (mine) {
                                    val state = receipts[m.id] ?: 0
                                    Text(when(state) { 2 -> "✓✓"; 1 -> "✓"; else -> "Terkirim ke server" }, fontSize = 12.sp, color = if (state == 2) Color(0xFF16813B) else Color(0xFF737373), modifier = Modifier.align(Alignment.End))
                                }
                            }
                            if(mine) { Spacer(Modifier.width(6.dp)); ClassicAvatar(me.name, 30, avatarPhotos[me.pin]) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().background(ClassicNavy).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = !busy, onClick = { busy = true; error = ""; scope.launch { try { sendOnline(p.pin, "PING!") } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "PING gagal" } finally { busy = false } } }) { Text("PING!", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color(0xFFD32F2F),RoundedCornerShape(8.dp)).padding(horizontal=9.dp,vertical=5.dp)) }
                    TextButton(onClick = { emojiOpen = !emojiOpen }) { Text("😀 Emoji", color = Color.White) }
                    TextButton(enabled=!mediaBusy,onClick={attachment.launch("*/*")}) { Text(if(mediaBusy) "Mengirim…" else "📎 Lampirkan",color=Color.White) }
                }
                if (emojiOpen) Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    listOf("😀", "😂", "😍", "😎", "😢", "😡", "👍", "🙏", "❤️", "🎉", "🔥", "🤔").chunked(6).forEach { row ->
                        Row(Modifier.fillMaxWidth()) { row.forEach { emoji -> Text(emoji, fontSize = 24.sp, modifier = Modifier.weight(1f).clickable { draft = (draft + emoji).take(4000) }.padding(6.dp)) } }
                    }
                }
                Row(Modifier.fillMaxWidth().background(Color.White).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(draft, { draft = it.take(4000) }, modifier = Modifier.weight(1f), placeholder = { Text("Tulis pesan...") }, maxLines = 4)
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = !busy && draft.isNotBlank(), onClick = {
                        val body = draft.trim(); busy = true; error = ""
                        scope.launch {
                            try { sendOnline(p.pin,body); if (active?.pin == p.pin && draft.trim() == body) draft = "" }
                            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Pesan belum terkirim" } finally { busy = false }
                        }
                    }) { Text("Kirim") }
                }
            }
        }
    }
}


@Composable
private fun OnlineStories(token: String, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stories = remember { mutableStateListOf<StoryItem>() }
    var caption by remember { mutableStateOf("") }
    var mime by remember { mutableStateOf("") }
    var media by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<StoryItem?>(null) }
    var selectedData by remember { mutableStateOf("") }
    suspend fun refresh() {
        val arr = request("/stories", token).getJSONArray("stories")
        val items = (0 until arr.length()).map { i -> val j = arr.getJSONObject(i); StoryItem(j.getLong("id"), j.getString("name"), j.getString("body"), j.getString("mime")) }
        stories.clear(); stories.addAll(items)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true; error = ""; mime = ""; media = ""
            try {
                val result = withContext(Dispatchers.IO) {
                    val type = context.contentResolver.getType(uri).orEmpty()
                    require(type in listOf("image/jpeg", "image/png", "image/webp", "video/mp4")) { "Pilih JPG, PNG, WebP, atau MP4." }
                    if (type == "video/mp4") {
                        val retriever = MediaMetadataRetriever()
                        try { retriever.setDataSource(context, uri); require((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: Long.MAX_VALUE) <= 30000) { "Video maksimal 30 detik." } } finally { retriever.release() }
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream(); val buff = ByteArray(8192)
                        while (true) { val n = input.read(buff); if (n < 0) break; require(out.size() + n <= 8388608) { "Media maksimal 8 MB." }; out.write(buff, 0, n) }
                        out.toByteArray()
                    } ?: throw IllegalStateException("File tidak dapat dibaca")
                    Pair(type, Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
                mime = result.first; media = result.second
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Tidak dapat membaca media" } finally { busy = false }
        }
    }
    LaunchedEffect(token) { while (true) { try { refresh() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Story gagal dimuat" }; delay(10000) } }
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pembaruan", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text("Story • 24 jam", color = ClassicMuted, fontSize = 13.sp)
        Text("Terlihat oleh teman yang pernah bertukar pesan dengan Anda. Media maksimal 8 MB.", color = Color.Gray, fontSize = 12.sp)
        OutlinedTextField(caption, { caption = it.take(500) }, label = { Text("Tulis story") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = !busy, onClick = { picker.launch("*/*") }) { Text(if (media.isEmpty()) "+ Foto / Video" else "Media dipilih") }
            if (media.isNotEmpty()) TextButton(onClick = { media = ""; mime = "" }) { Text("Hapus") }
            Spacer(Modifier.weight(1f))
            Button(enabled = !busy && (caption.isNotBlank() || media.isNotEmpty()), onClick = { busy = true; error = ""; scope.launch { try { request("/stories", token, JSONObject().put("body", caption).put("mime", mime).put("media", media)); caption = ""; mime = ""; media = ""; refresh() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal mengirim story" } finally { busy = false } } }) { Text("Bagikan") }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(stories, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth().clickable { selected = item; selectedData = ""; if (item.mime.isNotEmpty()) scope.launch { try { val j = request("/stories?id=" + item.id, token); if (selected?.id == item.id) selectedData = j.getString("media") } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Media gagal dimuat" } } }) {
                    Row(Modifier.fillMaxWidth().background(Color.White).padding(14.dp), verticalAlignment = Alignment.Top) { ClassicAvatar(item.name,42); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(item.name, fontWeight = FontWeight.Bold); Text(item.body.ifEmpty { if (item.mime.startsWith("video")) "Video" else "Foto" }); if (item.mime.isNotEmpty()) Text("Ketuk untuk membuka media", fontSize = 12.sp, color = Color.Gray) } }
                }
            }
        }
    }
    selected?.let { item -> AlertDialog(onDismissRequest = { selected = null }, title = { Text(item.name) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.body)
            if (item.mime.isNotEmpty() && selectedData.isEmpty()) Text("Memuat media…")
            if (selectedData.isNotEmpty() && item.mime.startsWith("image")) {
                val image = remember(selectedData) { runCatching { val bytes = Base64.decode(selectedData, Base64.DEFAULT); BitmapFactory.Options().let { opts -> opts.inJustDecodeBounds=true; BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts); var sample=1; while(maxOf(opts.outWidth,opts.outHeight)/sample>1600) sample*=2; opts.inJustDecodeBounds=false; opts.inSampleSize=sample; BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.asImageBitmap() } }.getOrNull() }
                image?.let { Image(it, contentDescription = "Foto story", modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
            }
            if (selectedData.isNotEmpty() && item.mime == "video/mp4") {
                val file = remember(selectedData) { File.createTempFile("story-", ".mp4", context.cacheDir).apply { writeBytes(Base64.decode(selectedData, Base64.DEFAULT)) } }
                DisposableEffect(file) { onDispose { file.delete() } }
                AndroidView(factory = { VideoView(it).apply { setVideoURI(Uri.fromFile(file)); setOnPreparedListener { player -> player.isLooping = false; start() } } }, modifier = Modifier.fillMaxWidth().height(240.dp))
            }
        }
    }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Tutup") } }) }
}

private class CallBridge(private val id: java.util.concurrent.atomic.AtomicReference<String>, private val creating: java.util.concurrent.atomic.AtomicBoolean) {
    @android.webkit.JavascriptInterface fun setId(value: String) { if (value.matches(Regex("[a-f0-9-]{36}"))) id.set(value) }
    @android.webkit.JavascriptInterface fun setCreating(value: Boolean) { creating.set(value) }
}

@Composable
private fun CallScreen(spec: CallSpec, token: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = remember(spec) { java.util.concurrent.atomic.AtomicReference(spec.id) }
    val creating = remember(spec) { java.util.concurrent.atomic.AtomicBoolean(false) }
    var closing by remember(spec) { mutableStateOf(false) }
    var closeError by remember(spec) { mutableStateOf("") }
    var finished by remember(spec) { mutableStateOf(false) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    DisposableEffect(spec) {
        val previousMode = audioManager.mode
        val changed = previousMode == AudioManager.MODE_NORMAL && runCatching { audioManager.mode = AudioManager.MODE_IN_COMMUNICATION; true }.getOrDefault(false)
        onDispose { if (changed && audioManager.mode == AudioManager.MODE_IN_COMMUNICATION) runCatching { audioManager.mode = previousMode } }
    }
    val web = remember(spec) {
        WebView(context).apply {
            setLayerType(android.view.View.LAYER_TYPE_NONE, null)
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            isFocusable = true
            isFocusableInTouchMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            addJavascriptInterface(CallBridge(id, creating), "BBMeNative")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean = true
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(req: PermissionRequest) {
                    val allowed = req.origin.scheme == "https" && req.origin.host == "bbme-api.bbme-levi.workers.dev" && req.resources.all { resource ->
                        (resource == PermissionRequest.RESOURCE_AUDIO_CAPTURE && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ||
                        (resource == PermissionRequest.RESOURCE_VIDEO_CAPTURE && spec.mode == "video" && context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                    }
                    if (allowed) req.grant(req.resources) else req.deny()
                }
            }
            val config = JSONObject().put("token", token).put("pin", spec.pin).put("mode", spec.mode).put("id", spec.id).toString()
            loadDataWithBaseURL(API + "/", CALL_HTML.replace("__CONFIG__", config), "text/html", "UTF-8", null)
        }
    }
    fun finish() {
        if (finished) return
        finished = true
        closing = true
        web.evaluateJavascript("stopMedia()", null)
        android.widget.Toast.makeText(context, "Panggilan diakhiri", android.widget.Toast.LENGTH_SHORT).show()
        onClose()
    }
    // Native polling works even before the recipient starts the microphone.
    LaunchedEffect(spec, token) {
        while (!finished) {
            val callId = id.get()
            if (callId.isNotBlank()) {
                try {
                    val state = request("/call?id=" + callId, token).optString("state")
                    if (state == "ended") { finish(); break }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            delay(1000)
        }
    }
    fun close() {
        if (closing || finished) return
        closing = true
        closeError = ""
        web.evaluateJavascript("stopMedia()") {
            scope.launch {
                try {
                    // Wait for any outgoing offer POST already in flight, so it cannot leave a ringing call behind.
                    while (creating.get()) delay(100)
                    val callId = id.get()
                    if (callId.isNotBlank()) {
                        var ended = false
                        repeat(3) {
                            if (!ended) try {
                                request("/call", token, JSONObject().put("id", callId).put("action", "end")); ended = true
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { delay(500) }
                        }
                        if (!ended) error("Gagal mengakhiri panggilan di server. Coba lagi.")
                    }
                    finish()
                } catch (e: CancellationException) { throw e } catch (e: Exception) { closeError = e.message ?: "Koneksi terputus. Coba lagi."; closing = false }
            }
        }
    }
    BackHandler { close() }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.removeJavascriptInterface("BBMeNative"); web.destroy() } }
    Column(Modifier.fillMaxSize().systemBarsPadding().background(Color(0xFF10283F))) {
        Row(Modifier.fillMaxWidth().background(ClassicGradient).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { ClassicAvatar(spec.name,48); Spacer(Modifier.width(12.dp)); Column { Text(spec.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White); Text(if(spec.mode == "video") "Panggilan video" else "Panggilan suara", color = Color(0xFFD9F0FF), fontSize = 13.sp) } }
        AndroidView(factory = { web.apply { requestFocus() } }, modifier = Modifier.weight(1f).fillMaxWidth())
        if(closeError.isNotBlank()) Text(closeError, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp))
        Button(onClick = { close() }, enabled = !closing, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E)), modifier = Modifier.align(Alignment.CenterHorizontally).padding(16.dp)) { Text(if (closing) "Mengakhiri…" else "Akhiri panggilan") }
    }
}

private val CALL_HTML = """
<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><style>
body{font-family:sans-serif;background:#10283f;color:white;text-align:center;margin:0;padding:12px}video{position:absolute;left:0;top:0;width:2px;height:2px;opacity:0.01;pointer-events:none}#videoPanel{display:none;margin:0 auto 8px;width:100%;max-width:420px}.videoPane{position:relative;height:190px;background:#163b59;border-radius:10px;overflow:hidden;margin-bottom:6px}.videoPane canvas{display:block;width:100%;height:100%;object-fit:contain}.videoPane span{position:absolute;left:8px;top:8px;background:#10283f;color:white;padding:4px 8px;border-radius:8px;font-size:12px}button{padding:12px;margin:5px;border:0;border-radius:24px}p{color:#d4e9f7}
</style></head><body><video id="remote" autoplay playsinline></video><video id="local" autoplay muted playsinline></video><div id="videoPanel"><div class="videoPane"><canvas id="remoteCanvas" width="360" height="480"></canvas><span>Lawan bicara</span></div><div class="videoPane"><canvas id="localCanvas" width="360" height="480"></canvas><span>Kamera saya</span></div></div><details style="font-size:12px"><summary>Info koneksi</summary><p id="cameraInfo" style="white-space:pre-line"></p></details><p id="state">Tekan mulai untuk mengaktifkan mikrofon.</p><button id="start" onclick="begin()">Mulai panggilan</button><button id="mute" onclick="mute()" disabled>Bisukan mikrofon</button><button id="cam" onclick="toggleCamera()" disabled>Matikan kamera</button><script>
const cfg=__CONFIG__, status=document.getElementById('state');let pc,stream,callId=cfg.id,stopped=false,busy=false,mediaReady=false,videoTrack=null,videoSender=null,switching=false;const remoteStream=new MediaStream();let cameraError='',remoteError='',diagnosticsTimer=null,renderTimer=null;const localEl=document.getElementById('local'),remoteEl=document.getElementById('remote');const pause=ms=>new Promise(r=>setTimeout(r,ms));
async function api(path,data){const h={Authorization:'Bearer '+cfg.token};const o={headers:h};if(data){h['Content-Type']='application/json';o.method='POST';o.body=JSON.stringify(data)}const r=await fetch(path,o);const j=await r.json();if(!r.ok)throw Error(j.error||'HTTP '+r.status);return j}
function stopMedia(){stopped=true;clearInterval(diagnosticsTimer);diagnosticsTimer=null;clearInterval(renderTimer);renderTimer=null;clearCanvas('localCanvas');clearCanvas('remoteCanvas');if(videoTrack)videoTrack.stop();if(stream)stream.getTracks().forEach(t=>t.stop());if(pc)pc.close();stream=null;pc=null;videoTrack=null;videoSender=null;document.getElementById('local').srcObject=null;document.getElementById('remote').srcObject=null;document.getElementById('mute').disabled=true;document.getElementById('cam').disabled=true;document.getElementById('start').style.display='none';status.textContent='Panggilan diakhiri';}
function mute(){if(!stream)return;const t=stream.getAudioTracks()[0];if(t){t.enabled=!t.enabled;document.getElementById('mute').textContent=t.enabled?'Bisukan mikrofon':'Aktifkan mikrofon'}}
function playVideo(el){if(el.srcObject&&el.paused)el.play().catch(e=>{if(e.name!=='AbortError'){if(el===localEl)cameraError=e.message;else remoteError=e.message}})}
function preview(track){if((localEl.srcObject&&localEl.srcObject.getVideoTracks()[0])!==track){localEl.srcObject=track?new MediaStream([track]):null}localEl.muted=true;if(track)playVideo(localEl);else clearCanvas('localCanvas');document.getElementById('cam').textContent=track?'Matikan kamera':'Aktifkan kamera'}
function clearCanvas(id){const canvas=document.getElementById(id);const ctx=canvas.getContext('2d');ctx.fillStyle='#163b59';ctx.fillRect(0,0,canvas.width,canvas.height)}
function drawFrame(el,id){if(el.readyState<2||!el.videoWidth||!el.videoHeight)return;const canvas=document.getElementById(id),ctx=canvas.getContext('2d');const scale=Math.min(canvas.width/el.videoWidth,canvas.height/el.videoHeight);const w=el.videoWidth*scale,h=el.videoHeight*scale;ctx.fillStyle='#10283f';ctx.fillRect(0,0,canvas.width,canvas.height);ctx.drawImage(el,(canvas.width-w)/2,(canvas.height-h)/2,w,h)}
function renderFrames(){if(stopped)return;try{if(videoTrack&&videoTrack.readyState==='live'&&!videoTrack.muted)drawFrame(localEl,'localCanvas');else clearCanvas('localCanvas');if(remoteStream.getVideoTracks().some(t=>t.readyState==='live'&&!t.muted))drawFrame(remoteEl,'remoteCanvas');else clearCanvas('remoteCanvas')}catch(e){remoteError='Render: '+e.message}}
localEl.addEventListener('loadedmetadata',()=>playVideo(localEl));remoteEl.addEventListener('loadedmetadata',()=>playVideo(remoteEl));
async function captureVideo(){let last;for(const video of [{facingMode:'user',width:{ideal:640},height:{ideal:480}},{facingMode:'user'},true]){try{return (await navigator.mediaDevices.getUserMedia({audio:false,video})).getVideoTracks()[0]}catch(e){last=e;if(e.name==='NotAllowedError'||e.name==='SecurityError')throw e;await pause(400)}}throw last}
async function toggleCamera(){if(!videoSender||stopped||switching)return;switching=true;const btn=document.getElementById('cam');btn.disabled=true;let fresh;try{if(videoTrack){await videoSender.replaceTrack(null);videoTrack.stop();stream.removeTrack(videoTrack);videoTrack=null;preview(null)}else{fresh=await captureVideo();if(stopped){fresh.stop();return}await videoSender.replaceTrack(fresh);stream.addTrack(fresh);videoTrack=fresh;cameraError='';preview(fresh)}}catch(e){if(fresh&&fresh!==videoTrack)fresh.stop();cameraError=e.name+': '+e.message;status.textContent='Kamera: '+(e.message||e.name)}finally{switching=false;btn.disabled=stopped}}
async function videoDiagnostics(){if(stopped||!pc)return;let sent=0,received=0,decoded=0;try{const stats=await pc.getStats();stats.forEach(r=>{if((r.kind||r.mediaType)==='video'){if(r.type==='outbound-rtp')sent+=r.framesEncoded||0;if(r.type==='inbound-rtp'){received+=r.packetsReceived||0;decoded+=r.framesDecoded||0}}})}catch(e){}const info=document.getElementById('cameraInfo');info.textContent=['Kamera: '+(videoTrack?videoTrack.readyState+(videoTrack.muted?' / muted':''):'mati atau gagal'), 'Lokal: '+localEl.videoWidth+'x'+localEl.videoHeight+' | Lawan: '+remoteEl.videoWidth+'x'+remoteEl.videoHeight,'Frame dikirim: '+sent+' | Paket diterima: '+received+' | Frame tampil: '+decoded,cameraError,remoteError].filter(Boolean).join(String.fromCharCode(10))}
async function gather(){const connection=pc;if(!connection||connection.iceGatheringState==='complete')return;await new Promise(resolve=>{const f=()=>{if(connection.iceGatheringState==='complete'){connection.removeEventListener('icegatheringstatechange',f);resolve()}};connection.addEventListener('icegatheringstatechange',f);setTimeout(()=>{connection.removeEventListener('icegatheringstatechange',f);resolve()},9000)})}
async function captureAudio(){
 if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia)throw Error('WebView perangkat tidak mendukung akses mikrofon');
 let last;for(const constraints of [{audio:true,video:false},{audio:{echoCancellation:false,noiseSuppression:false,autoGainControl:false},video:false}]){
  try{return await navigator.mediaDevices.getUserMedia(constraints)}catch(e){last=e;if(e.name==='NotAllowedError'||e.name==='SecurityError'||e.name==='NotFoundError')throw e;await pause(700)}
 }throw last;
}
async function begin(){if(busy||mediaReady)return;busy=true;stopped=false;const start=document.getElementById('start');start.disabled=true;status.textContent='Mengaktifkan mikrofon…';try{
const video=cfg.mode==='video';if(!video){document.getElementById('local').style.display='none';document.getElementById('remote').style.height='100px';document.getElementById('cam').style.display='none'}
if(video){document.getElementById('videoPanel').style.display='block';renderTimer=setInterval(renderFrames,66);status.textContent='Mengaktifkan kamera…';try{videoTrack=await captureVideo();if(stopped){videoTrack.stop();return}preview(videoTrack)}catch(e){cameraError=e.name+': '+e.message}}
try{stream=await captureAudio()}catch(e){if(videoTrack){videoTrack.stop();videoTrack=null;preview(null);cameraError='Kamera dilepas untuk akses mikrofon';stream=await captureAudio()}else throw e}
if(stopped){stream.getTracks().forEach(t=>t.stop());if(videoTrack)videoTrack.stop();return}
if(video){if(!videoTrack){try{videoTrack=await captureVideo()}catch(e){cameraError=e.name+': '+e.message}}if(stopped){if(videoTrack)videoTrack.stop();return}if(videoTrack){stream.addTrack(videoTrack);cameraError=''}else status.textContent='Kamera belum tersedia; audio tetap aktif';diagnosticsTimer=setInterval(videoDiagnostics,1500)}
mediaReady=true;start.style.display='none';document.getElementById('mute').disabled=false;if(video)preview(videoTrack);
pc=new RTCPeerConnection({iceServers:[{urls:'stun:stun.l.google.com:19302'}]});stream.getAudioTracks().forEach(t=>pc.addTrack(t,stream));if(video){videoSender=videoTrack?pc.addTrack(videoTrack,stream):pc.addTransceiver('video',{direction:'sendrecv'}).sender;document.getElementById('cam').disabled=false}pc.ontrack=e=>{if(!remoteStream.getTracks().some(t=>t.id===e.track.id))remoteStream.addTrack(e.track);if(remoteEl.srcObject!==remoteStream)remoteEl.srcObject=remoteStream;e.track.addEventListener('unmute',()=>playVideo(remoteEl));playVideo(remoteEl)};if(video){try{const trans=pc.getTransceivers().find(x=>x.sender===videoSender);const codecs=RTCRtpReceiver.getCapabilities('video').codecs;const vp8=codecs.filter(x=>x.mimeType.toLowerCase()==='video/vp8');if(trans&&vp8.length&&trans.setCodecPreferences)trans.setCodecPreferences([...vp8,...codecs.filter(x=>x.mimeType.toLowerCase()!=='video/vp8')])}catch(e){}}pc.onconnectionstatechange=()=>{if(pc.connectionState==='connected')status.textContent='Terhubung';else if(pc.connectionState==='failed')status.textContent='Koneksi P2P gagal; coba jaringan lain';else if(pc.connectionState==='disconnected')status.textContent='Koneksi terputus'};
if(callId){const c=await api('/call?id='+callId);if(c.state!=='ringing')throw Error('Panggilan sudah berakhir');await pc.setRemoteDescription({type:'offer',sdp:c.offer});await pc.setLocalDescription(await pc.createAnswer());await gather();if(stopped)return;await api('/call',{id:callId,action:'answer',answer:pc.localDescription.sdp});status.textContent='Menghubungkan…'}else{await pc.setLocalDescription(await pc.createOffer());await gather();if(stopped)return;BBMeNative.setCreating(true);try{const c=await api('/calls',{to:cfg.pin,mode:cfg.mode,offer:pc.localDescription.sdp});callId=c.id;BBMeNative.setId(callId)}finally{BBMeNative.setCreating(false)};if(stopped){await api('/call',{id:callId,action:'end'});return}status.textContent='Memanggil…'}
while(!stopped){const c=await api('/call?id='+callId);if(c.state==='ended'){stopMedia();return}if(!cfg.id&&c.state==='accepted'&&!pc.remoteDescription){await pc.setRemoteDescription({type:'answer',sdp:c.answer});if(pc.connectionState!=='connected')status.textContent='Menghubungkan…'}await pause(1800)}
 }catch(e){if(stopped)return;const msg=(e.name?e.name+': ':'')+(e.message||String(e));const retry=!mediaReady;stopMedia();status.textContent=retry?'Mikrofon/kamera gagal: '+msg+'. Periksa izin, akses mikrofon sistem, dan tutup aplikasi lain yang memakai audio.':'Panggilan gagal: '+msg;if(retry){start.disabled=false;start.style.display='inline-block';start.textContent='Coba lagi'}else if(callId)try{await api('/call',{id:callId,action:'end'})}catch(_){}}finally{busy=false}}
</script></body></html>
""".trimIndent()

@Composable
private fun ChatMediaDialog(message: OnlineMessage, token: String, ownPin: String, close: () -> Unit) {
    val context=LocalContext.current
    var image by remember(message.id) { mutableStateOf<ImageBitmap?>(null) }
    var video by remember(message.id) { mutableStateOf<File?>(null) }
    var failure by remember(message.id) { mutableStateOf("") }
    LaunchedEffect(message.id) {
        try {
            val row=request("/message-media?id="+message.id,token)
            val content=withContext(Dispatchers.IO){ if(message.mime.startsWith("e2:")) ChatCrypto.decrypt(context,ownPin,message.sender,message.recipient,"media:"+message.mime.removePrefix("e2:"),row.getString("media")) else Base64.decode(row.getString("media"),Base64.DEFAULT) }
            if(message.mime.contains("image/")) image=withContext(Dispatchers.IO) {
                val bytes=content; val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }; BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts); var sample=1; while(maxOf(opts.outWidth,opts.outHeight)/sample>1800) sample*=2; opts.inJustDecodeBounds=false; opts.inSampleSize=sample; BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.asImageBitmap() ?: error("Foto rusak")
            } else video=withContext(Dispatchers.IO) { File.createTempFile("chat-",".mp4",context.cacheDir).apply { writeBytes(content) } }
        } catch(e:CancellationException){throw e} catch(e:Exception){failure=e.message ?: "Gagal membuka media"}
    }
    val file=video
    DisposableEffect(file) { onDispose { file?.delete() } }
    AlertDialog(onDismissRequest=close,title={Text(if(message.mime.contains("image/")) "Foto" else "Video")},text={Column(Modifier.fillMaxWidth()) { if(failure.isNotBlank()) Text(failure) else if(image!=null) Image(image!!,contentDescription="Foto chat",modifier=Modifier.fillMaxWidth().heightIn(max=420.dp),contentScale=ContentScale.Fit) else if(file!=null) AndroidView(factory={c->VideoView(c).apply { setVideoPath(file.absolutePath); val controller=android.widget.MediaController(c); controller.setAnchorView(this); setMediaController(controller); setOnPreparedListener { start() } } },modifier=Modifier.fillMaxWidth().height(300.dp)) else CircularProgressIndicator() }},confirmButton={TextButton(onClick=close){Text("Tutup")}})
}


