package com.example.bbme

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val API = "https://bbme-api.bbme-levi.workers.dev"
private data class Account(val pin: String, val name: String, val token: String)
private data class Peer(val pin: String, val name: String)
private data class OnlineMessage(val id: Long, val sender: String, val recipient: String, val body: String)

private suspend fun request(path: String, token: String = "", payload: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(API + path).openConnection() as HttpsURLConnection
    try {
        c.connectTimeout = 12000
        c.readTimeout = 12000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json")
        if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer " + token)
        if (payload != null) {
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

class OnlineActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1675C1))) { OnlineRoot() } }
    }
}

@Composable
private fun OnlineRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("online_account", Context.MODE_PRIVATE) }
    var account by remember { mutableStateOf(prefs.getString("token", null)?.let { Account(prefs.getString("pin", "").orEmpty(), prefs.getString("name", "").orEmpty(), it) }) }
    var name by remember { mutableStateOf("") }
    var pinEntry by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var active by remember { mutableStateOf<Peer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var connected by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<Peer?>(null) }
    var pinned by remember { mutableStateOf(prefs.getStringSet("pinned", emptySet()).orEmpty().toSet()) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet()) }
    var statusText by remember { mutableStateOf(prefs.getString("status", "").orEmpty()) }
    fun setPinned(pin: String) { pinned = if (pin in pinned) pinned - pin else pinned + pin; prefs.edit().putStringSet("pinned", pinned).apply() }
    fun showChat(peer: Peer) { hidden = hidden - peer.pin; prefs.edit().putStringSet("hidden", hidden).apply(); active = peer; draft = ""; error = "" }
    val peers = remember { mutableStateListOf<Peer>().apply { prefs.getStringSet("peers", emptySet()).orEmpty().forEach { line -> val parts = line.split("|", limit=2); if (parts.size == 2) add(Peer(parts[0], parts[1])) } } }
    val messages = remember { mutableStateListOf<OnlineMessage>() }
    val scope = rememberCoroutineScope()
    val me = account
    fun addPeer(peer: Peer) {
        val index = peers.indexOfFirst { it.pin == peer.pin }
        if (index == -1) peers.add(peer) else peers[index] = peer
        prefs.edit().putStringSet("peers", peers.map { it.pin + "|" + it.name }.toSet()).apply()
    }
    BackHandler(active != null || tab != 0) { if (active != null) { active = null; draft = "" } else { tab = 0; search = "" } }
    LaunchedEffect(me?.token) {
        if (me == null) return@LaunchedEffect
        var cursor = 0L
        while (true) {
            try {
                val array = request("/messages?after=" + cursor, me.token).getJSONArray("messages")
                for (i in 0 until array.length()) {
                    val j = array.getJSONObject(i)
                    val m = OnlineMessage(j.getLong("id"), j.getString("sender"), j.getString("recipient"), j.getString("body"))
                    if (messages.none { it.id == m.id }) messages.add(m)
                    val other = if (m.sender == me.pin) m.recipient else m.sender
                    if (peers.none { it.pin == other }) {
                        val contact = request("/contact?pin=" + other, me.token)
                        addPeer(Peer(other, contact.getString("name")))
                    }
                    cursor = maxOf(cursor, m.id)
                }
                connected = true
                delay(if (array.length() == 100) 100L else 2500L)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { connected = false; delay(5000) }
        }
    }
    Surface(Modifier.fillMaxSize(), color = Color.White) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF1675C1)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (active != null) Text("‹  ", color = Color.White, modifier = Modifier.clickable { active = null; draft = "" })
                Column(Modifier.weight(1f)) {
                    Text(active?.name ?: "BBMe", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (me == null) "Registrasi PIN" else if (connected) "Terhubung ke server" else "Menghubungkan / offline", color = Color.White)
                }
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            if (me == null) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Buat PIN BBMe", style = MaterialTheme.typography.headlineSmall)
                    Text("Gunakan nama panggilan. Versi uji coba: pesan belum terenkripsi end-to-end.")
                    OutlinedTextField(name, { name = it.take(80) }, label = { Text("Nama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && name.isNotBlank(), onClick = {
                        busy = true; error = ""
                        scope.launch {
                            try {
                                val j = request("/register", payload = JSONObject().put("name", name.trim()))
                                val a = Account(j.getString("pin"), j.getString("name"), j.getString("token"))
                                prefs.edit().putString("pin", a.pin).putString("name", a.name).putString("token", a.token).apply()
                                account = a
                            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Koneksi gagal" } finally { busy = false }
                        }
                    }) { Text(if (busy) "Mendaftarkan..." else "Buat PIN") }

                }
            } else if (active == null) {
                val labels = listOf("Chat", "Kontak", "Story", "Profil")
                val glyphs = listOf("●", "▤", "◉", "◈")
                Row(Modifier.fillMaxWidth().background(Color(0xFFF3F7FA))) {
                    labels.forEachIndexed { index, label ->
                        Column(Modifier.weight(1f).clickable { tab = index; search = ""; error = "" }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(glyphs[index], color = if (tab == index) Color(0xFF1675C1) else Color.Gray, fontSize = 22.sp)
                            Text(label, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal, color = if (tab == index) Color(0xFF1675C1) else Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider()
                when (tab) {
                    0, 1 -> {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (tab == 0) "Percakapan" else "Kontak saya", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showAdd = true; pinEntry = "" }) { Text("+ Tambah PIN") }
                        }
                        OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, placeholder = { Text(if (tab == 0) "Cari percakapan" else "Cari nama atau PIN") }, shape = RoundedCornerShape(24.dp))
                        val candidates = peers.filter { (tab == 1 || it.pin !in hidden) && (it.name.contains(search, true) || it.pin.contains(search, true)) }.sortedWith(compareByDescending<Peer> { it.pin in pinned }.thenByDescending { p -> messages.filter { it.sender == p.pin || it.recipient == p.pin }.maxOfOrNull { it.id } ?: 0L }.thenBy { it.name })
                        if (candidates.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(if (search.isNotBlank()) "Tidak ada hasil" else if (tab == 0) "Belum ada percakapan" else "Belum ada kontak", style = MaterialTheme.typography.titleMedium)
                                    Text(if (search.isNotBlank()) "Coba kata pencarian lain." else "Tambahkan PIN teman untuk mulai mengobrol.", color = Color.Gray)
                                    if (search.isBlank()) Button(onClick = { showAdd = true; pinEntry = "" }) { Text("Tambah teman") }
                                }
                            }
                        } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(candidates, key = { it.pin }) { p ->
                                val last = messages.filter { it.sender == p.pin || it.recipient == p.pin }.maxByOrNull { it.id }
                                Row(Modifier.fillMaxWidth().clickable { showChat(p) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(50.dp).background(Color(0xFFE0EDF7), CircleShape), contentAlignment = Alignment.Center) { Text(p.name.take(1).uppercase(), color = Color(0xFF1675C1), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text((if (p.pin in pinned) "📌 " else "") + p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (tab == 1) p.pin else last?.body ?: "Mulai percakapan", color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(onClick = { options = p }) { Text("⋮", fontSize = 23.sp) }
                                }
                                HorizontalDivider(Modifier.padding(start = 78.dp))
                            }
                        }
                    }
                    2 -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Story", style = MaterialTheme.typography.headlineSmall)
                            Text("Story online belum tersedia pada versi ini.", color = Color.Gray)
                        }
                    }
                    3 -> Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(80.dp).background(Color(0xFFE0EDF7), CircleShape), contentAlignment = Alignment.Center) { Text(me.name.take(1).uppercase(), color = Color(0xFF1675C1), fontSize = 32.sp) }
                        Text(me.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("PIN BBMe", color = Color.Gray)
                        Text(me.pin, style = MaterialTheme.typography.titleLarge)
                        Button(onClick = { val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; cm.setPrimaryClip(android.content.ClipData.newPlainText("BBMe PIN", me.pin)) }) { Text("Salin PIN") }
                        OutlinedTextField(statusText, { statusText = it.take(100); prefs.edit().putString("status", statusText).apply() }, label = { Text("Status pribadi (lokal)") }, modifier = Modifier.fillMaxWidth())
                        Text("BBMe 1.1 Beta • Pesan melalui HTTPS; belum E2EE.", color = Color.Gray)
                        Text("Panggilan, grup dan foto profil online belum tersedia.", color = Color.Gray)
                    }
                }
                if (showAdd) AlertDialog(onDismissRequest = { showAdd = false }, title = { Text("Tambah teman") }, text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Masukkan PIN BBMe teman (12 karakter).")
                        OutlinedTextField(pinEntry, { pinEntry = it.uppercase().filter { c -> c in '0'..'9' || c in 'A'..'F' }.take(12) }, label = { Text("PIN teman") }, singleLine = true)
                        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }, confirmButton = {
                    TextButton(enabled = !busy && pinEntry.length == 12 && pinEntry != me.pin, onClick = {
                        val entered = pinEntry; busy = true; error = ""
                        scope.launch {
                            try { val j = request("/contact?pin=" + entered, me.token); val p = Peer(j.getString("pin"), j.getString("name")); addPeer(p); pinEntry = ""; showAdd = false; tab = 0; showChat(p) }
                            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Gagal menambah kontak" } finally { busy = false }
                        }
                    }) { Text(if (busy) "Mencari..." else "Tambah") }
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
                val thread = messages.filter { (it.sender == me.pin && it.recipient == p.pin) || (it.sender == p.pin && it.recipient == me.pin) }.sortedBy { it.id }
                val listState = rememberLazyListState()
                LaunchedEffect(thread.size, p.pin) { if (thread.isNotEmpty()) listState.scrollToItem(thread.lastIndex) }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(thread, key = { it.id }) { m ->
                        val mine = m.sender == me.pin
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            Column(Modifier.widthIn(max = 300.dp).background(if (mine) Color(0xFFD9ECFF) else Color(0xFFF0F2F4), RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Text(m.body)
                                if (mine) Text("✓ Tersimpan di server", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.align(Alignment.End))
                            }
                        }
                    }
                }
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(draft, { draft = it.take(4000) }, modifier = Modifier.weight(1f), placeholder = { Text("Tulis pesan...") }, maxLines = 4)
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = !busy && draft.isNotBlank(), onClick = {
                        val body = draft.trim(); busy = true; error = ""
                        scope.launch {
                            try { val j = request("/messages", me.token, JSONObject().put("to", p.pin).put("body", body)); val m = OnlineMessage(j.getLong("id"), j.getString("sender"), j.getString("recipient"), j.getString("body")); if (messages.none { it.id == m.id }) messages.add(m); if (active?.pin == p.pin && draft.trim() == body) draft = "" }
                            catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Pesan belum terkirim" } finally { busy = false }
                        }
                    }) { Text("Kirim") }
                }
            }
        }
    }
}
