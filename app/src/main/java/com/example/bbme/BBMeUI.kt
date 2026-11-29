package com.example.bbme

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =====================================================================
//  BBMe - UI messenger terang dengan identitas BBMe sendiri
//  Semua data bersifat lokal/simulasi, belum ada server.
// =====================================================================

// ---------- Warna ----------
private val Bg = Color(0xFFFFFFFF)
private val TopBar = Color(0xFF0099CC)
private val Line = Color(0xFFE1E7EE)
private val BubbleIn = Color(0xFFFFFFFF)
private val BubbleOut = Color(0xFFD9ECFF)
private val Accent = Color(0xFF0099CC)
private val TextMain = Color(0xFF202C39)
private val TextSub = Color(0xFF66778A)
private val HeaderText = Color(0xFFFFFFFF)

private const val MY_NAME = "Saya"
private const val MY_PIN = "3E8A5C10"

// ---------- Model ----------
enum class Status { SENDING, DELIVERED, READ }              // 🕒, D, R
enum class Kind { TEXT, PING, EMOJI, LOCATION, FILE, MONEY }

data class Msg(
    val text: String,
    val mine: Boolean,
    val time: String,
    val status: Status = Status.READ,
    val kind: Kind = Kind.TEXT,
    val sender: String? = null,
    val id: Long = System.nanoTime()
) {
    fun preview(): String = when (kind) {
        Kind.PING -> "PING!!!"
        Kind.LOCATION -> "📍 Lokasi dibagikan"
        Kind.FILE -> "📎 $text"
        Kind.MONEY -> "💰 $text"
        else -> text
    }
}

class Chat(
    val name: String,
    val isGroup: Boolean = false,
    initial: List<Msg> = emptyList(),
    unreadInit: Int = 0
) {
    val msgs = mutableStateListOf<Msg>().apply { addAll(initial) }
    var unread by mutableIntStateOf(unreadInit)
    val lastText: String get() = msgs.lastOrNull()?.preview() ?: ""
    val lastTime: String get() = msgs.lastOrNull()?.time ?: ""
}

enum class Presence(val color: Color, val label: String) {
    ONLINE(Color(0xFF4CAF50), "Online"),
    AWAY(Color(0xFFFFC107), "Away"),
    BUSY(Color(0xFFF44336), "Sibuk"),
    OFFLINE(Color(0xFF757575), "Offline")
}

data class Contact(
    val name: String,
    val pin: String,
    val note: String,
    val presence: Presence,
    val nowPlaying: String? = null
)

class Post(val author: String, val text: String, val time: String, val nowPlaying: String? = null, likesInit: Int = 0) {
    var likes by mutableIntStateOf(likesInit)
    var liked by mutableStateOf(false)
}

class Channel(val name: String, val desc: String) {
    var followed by mutableStateOf(false)
}

sealed interface Overlay {
    class ChatOpen(val chat: Chat) : Overlay
    object Broadcast : Overlay
    object Game : Overlay
}

// ---------- Data contoh ----------
private fun sampleChats() = listOf(
    Chat(
        "Rani", false, listOf(
            Msg("Halo, lagi apa?", false, "21:02"),
            Msg("Lagi nostalgia sama aplikasi chat jaman dulu", true, "21:05"),
            Msg("Hahaha, masih ingat tanda D sama R?", false, "21:07"),
            Msg("Ingat banget! D itu terkirim, R itu dibaca", true, "21:08", Status.DELIVERED),
            Msg("Jadi nanti malam?", false, "21:10")
        ), 2
    ),
    Chat("Budi", false, listOf(Msg("File-nya sudah aku kirim ya", true, "19:40"), Msg("Oke siap", false, "19:44")), 0),
    Chat(
        "Grup Keluarga", true, listOf(
            Msg("Jangan lupa makan", false, "17:30", sender = "Ibu"),
            Msg("Siap, Bu", false, "17:32", sender = "Adik")
        ), 5
    )
)

private fun sampleContacts() = listOf(
    Contact("Rani", "2A4F91C7", "Lagi nostalgia", Presence.ONLINE, "Senja di Pantai - Nada Biru"),
    Contact("Budi", "5B20E3D1", "Kerja dulu", Presence.BUSY),
    Contact("Dewi", "7C19A0B4", "Di jalan", Presence.AWAY, "Jalan Pulang - Trio Malam"),
    Contact("Eko", "9D3366F2", "", Presence.OFFLINE)
)

private fun samplePosts() = listOf(
    Post("Rani", "Lagi dengerin lagu lama, jadi kangen jaman dulu", "20:15", "Senja di Pantai - Nada Biru", 3),
    Post("Budi", "Lembur lagi malam ini 😅", "18:02", null, 1)
)

private fun sampleChannels() = listOf(
    Channel("Berita Teknologi", "Kabar gadget dan aplikasi terbaru"),
    Channel("Musik Nostalgia", "Lagu-lagu era 2010-an"),
    Channel("Humor Harian", "Cerita dan gambar lucu")
)

// ---------- Helper kirim pesan (D / R otomatis) ----------
private fun now(): String =
    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

private fun setStatus(chat: Chat, id: Long, s: Status) {
    val i = chat.msgs.indexOfFirst { it.id == id }
    if (i >= 0) chat.msgs[i] = chat.msgs[i].copy(status = s)
}

fun sendMsg(chat: Chat, text: String, kind: Kind, scope: CoroutineScope) {
    val m = Msg(text, true, now(), Status.SENDING, kind)
    chat.msgs.add(m)
    scope.launch {
        delay(800); setStatus(chat, m.id, Status.DELIVERED)
        delay(1500); setStatus(chat, m.id, Status.READ)
    }
}

// ---------- Activity ----------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Accent, background = Bg, surface = Color(0xFFFFFFFF), onSurface = TextMain, onBackground = TextMain)) { BBMeApp() } }
    }
}

// ---------- Root ----------
@Composable
fun BBMeApp() {
    val scope = rememberCoroutineScope()
    val chats = remember { mutableStateListOf<Chat>().apply { addAll(sampleChats()) } }
    val contacts = remember { mutableStateListOf<Contact>().apply { addAll(sampleContacts()) } }
    val stories = remember { mutableStateListOf<LocalStory>() }
    val posts = remember { mutableStateListOf<Post>().apply { addAll(samplePosts()) } }
    val channels = remember { mutableStateListOf<Channel>().apply { addAll(sampleChannels()) } }
    var tab by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var best by remember { mutableIntStateOf(0) }
    val profile = remember { DemoProfile() }

    fun chatFor(name: String): Chat =
        chats.firstOrNull { it.name == name } ?: Chat(name).also { chats.add(0, it) }

    BackHandler(enabled = overlay != null) { overlay = null }

    when (val o = overlay) {
        is Overlay.ChatOpen -> ChatScreen(o.chat, scope) { overlay = null }
        is Overlay.Broadcast -> BroadcastScreen(contacts, scope, { chatFor(it) }) { overlay = null }
        is Overlay.Game -> GameScreen(best, { if (it > best) best = it }) { overlay = null }
        null -> Scaffold(
            containerColor = Bg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = Color(0xFFFFFFFF), tonalElevation = 0.dp) {
                    listOf("chat" to "Chat", "contacts" to "Kontak", "feed" to "Feed", "explore" to "Jelajah", "profile" to "Profil")
                        .forEachIndexed { i, (icon, label) ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { NavGlyph(icon, if (tab == i) Accent else TextSub) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = Accent,
                                    unselectedTextColor = TextSub,
                                    indicatorColor = Color(0xFFE1F0FF)
                                )
                            )
                        }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad)) {
                when (tab) {
                    0 -> ChatListScreen(chats, { it.unread = 0; overlay = Overlay.ChatOpen(it) }, { overlay = Overlay.Broadcast }, { name -> val group = Chat(name, true); chats.add(0, group); overlay = Overlay.ChatOpen(group) })
                    1 -> ContactsScreen(contacts, { c ->
                        val ch = chatFor(c.name); ch.unread = 0; overlay = Overlay.ChatOpen(ch)
                    }, { contacts.add(it) })
                    2 -> TimelineScreen(posts, stories)
                    3 -> ExploreScreen(channels, best) { overlay = Overlay.Game }
                    else -> ProfileScreen(profile)
                }
            }
        }
    }
}

// ---------- Komponen umum ----------
@Composable
fun Header(title: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(TopBar).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = HeaderText, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        action()
    }
}

@Composable
fun Avatar(name: String, size: Int = 46, presence: Presence? = null, photo: ImageBitmap? = null) {
    Box(Modifier.size(size.dp)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFFDBEAF8)),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(name.firstOrNull()?.uppercase() ?: "?", color = Accent, fontSize = (size / 2.2).sp, fontWeight = FontWeight.Bold)
            }
        }
        if (presence != null) {
            val dot = (size / 4).coerceAtLeast(10)
            Box(
                Modifier.align(Alignment.BottomEnd).size(dot.dp).clip(CircleShape)
                    .background(Bg).padding(2.dp).clip(CircleShape).background(presence.color)
            )
        }
    }
}

// ---------- Tab 1: daftar chat ----------
@Composable
fun ChatListScreen(chats: List<Chat>, onOpen: (Chat) -> Unit, onBroadcast: () -> Unit, onGroup: (String) -> Unit) {
    var groupDialog by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Bg)) {
        Header("BBMe") {
            TextButton(onClick = { groupDialog = true }) { Text("+ Grup", color = Color.White) }
            TextButton(onClick = onBroadcast) { Text("Broadcast", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF0F4F8)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NavGlyph("search", TextSub)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Cari percakapan", color = TextSub, fontSize = 14.sp)
                BasicTextField(value = query, onValueChange = { query = it }, textStyle = TextStyle(color = TextMain, fontSize = 14.sp), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Percakapan", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextMain, modifier = Modifier.weight(1f))
            Text("Mode demo", fontSize = 11.sp, color = TextSub)
        }
        LazyColumn {
            items(chats.filter { it.name.contains(query, ignoreCase = true) || it.lastText.contains(query, ignoreCase = true) }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(c.name)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(c.lastText, color = TextSub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(c.lastTime, color = TextSub, fontSize = 12.sp)
                        if (c.unread > 0) {
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.clip(CircleShape).background(Accent).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                Text("${c.unread}", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
                HorizontalDivider(color = Line)
            }
        }
    } 
    if (groupDialog) AlertDialog(
        onDismissRequest = { groupDialog = false },
        title = { Text("Buat grup lokal") },
        text = { OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Nama grup") }) },
        confirmButton = { TextButton(enabled = groupName.isNotBlank(), onClick = { onGroup(groupName.trim()); groupDialog = false; groupName = "" }) { Text("Buat") } },
        dismissButton = { TextButton(onClick = { groupDialog = false }) { Text("Batal") } }
    )
}

// ---------- Layar percakapan ----------
private val emojis = listOf("😀", "😂", "😍", "😎", "😢", "😡", "👍", "🙏", "❤️", "🎉", "🔥", "🤔")
private val stickers = listOf("🥳", "😴", "🤣", "😘", "🙌", "💯")

@Composable
fun ChatScreen(chat: Chat, scope: CoroutineScope, onBack: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var panel by remember { mutableIntStateOf(0) }          // 0 tutup, 1 lampiran, 2 emoji
    var calling by remember { mutableStateOf(false) }
    var showMoney by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val listState = rememberLazyListState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
            sendMsg(chat, name, Kind.FILE, scope)
        }
    }

    // Auto-scroll + efek layar bergetar tiap ada PING baru
    LaunchedEffect(chat.msgs.size) {
        if (chat.msgs.isNotEmpty()) listState.animateScrollToItem(chat.msgs.size - 1)
        if (chat.msgs.lastOrNull()?.kind == Kind.PING) {
            repeat(6) {
                shake.animateTo(12f, tween(40))
                shake.animateTo(-12f, tween(40))
            }
            shake.animateTo(0f, tween(40))
        }
    }

    fun ping() {
        sendMsg(chat, "PING!!!", Kind.PING, scope)
        scope.launch {                                   // simulasi balasan PING dari teman
            delay(1800)
            chat.msgs.add(Msg("PING!!!", false, now(), kind = Kind.PING, sender = if (chat.isGroup) "Teman" else null))
        }
    }

    BackHandler(enabled = calling) { calling = false }
    if (calling) {
        CallScreen(chat.name) { calling = false }
    } else {
        Column(Modifier.fillMaxSize().background(Color(0xFFF1F5F9)).imePadding().offset(x = shake.value.dp)) {
            // Bar atas
            Row(
                Modifier.fillMaxWidth().background(TopBar).statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
                Avatar(chat.name, 36)
                Spacer(Modifier.width(10.dp))
                Text(chat.name, color = HeaderText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { ping() }) { Text("PING!", color = Color.White, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { calling = true }) { NavGlyph("phone", Color.White) }
            }

            // Pesan
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(chat.msgs, key = { it.id }) { Bubble(it, chat.isGroup) }
            }

            // Panel bawah
            Column(Modifier.background(Color(0xFFFFFFFF)).navigationBarsPadding()) {
                when (panel) {
                    1 -> Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        AttachItem("📍", "Lokasi") {
                            sendMsg(chat, "Berbagi lokasi 15 menit (simulasi)", Kind.LOCATION, scope); panel = 0
                        }
                        AttachItem("📎", "File") { panel = 0; filePicker.launch("*/*") }
                        AttachItem("💰", "Uang") { panel = 0; showMoney = true }
                    }
                    2 -> EmojiPanel(
                        onEmoji = { input += it },
                        onSticker = { sendMsg(chat, it, Kind.EMOJI, scope); panel = 0 }
                    )
                    else -> {}
                }
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { panel = if (panel == 1) 0 else 1 }) { Text("+", color = Accent, fontSize = 24.sp) }
                    TextButton(onClick = { panel = if (panel == 2) 0 else 2 }) { Text("😀", fontSize = 20.sp) }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFFF0F4F8))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (input.isEmpty()) Text("Ketik pesan", color = TextSub)
                        BasicTextField(
                            value = input, onValueChange = { input = it },
                            textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                            cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable {
                            if (input.isNotBlank()) {
                                sendMsg(chat, input.trim(), Kind.TEXT, scope)
                                input = ""
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { NavGlyph("send", Color.White) }
                }
            }
        }
    }

    if (showMoney) {
        MoneyDialog(onDismiss = { showMoney = false }) { amt ->
            sendMsg(chat, "Kirim uang Rp $amt (simulasi)", Kind.MONEY, scope)
            showMoney = false
        }
    }
}

@Composable
fun AttachItem(icon: String, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 26.sp)
        Text(label, color = TextSub, fontSize = 11.sp)
    }
}

@Composable
fun EmojiPanel(onEmoji: (String) -> Unit, onSticker: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        Text("Emotikon", color = TextSub, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            emojis.forEach { Text(it, fontSize = 26.sp, modifier = Modifier.clickable { onEmoji(it) }.padding(6.dp)) }
        }
        Text("Stiker besar", color = TextSub, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            stickers.forEach { Text(it, fontSize = 40.sp, modifier = Modifier.clickable { onSticker(it) }.padding(6.dp)) }
        }
    }
}

@Composable
fun MoneyDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kirim uang (simulasi)") },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter(Char::isDigit) },
                label = { Text("Jumlah (Rp)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = { TextButton(onClick = { if (amount.isNotBlank()) onSend(amount) }) { Text("Kirim") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

// ---------- Gelembung + tanda 🕒 / D / R ----------
@Composable
fun Bubble(m: Msg, isGroup: Boolean) {
    if (m.kind == Kind.PING) {
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                if (m.mine) "Kamu mengirim PING!!!" else "PING!!! diterima",
                color = Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
        ) {
            val shape = if (m.mine) RoundedCornerShape(14.dp, 14.dp, 2.dp, 14.dp)
            else RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp)
            val big = m.kind == Kind.EMOJI
            Column(
                Modifier.widthIn(max = 280.dp).clip(shape)
                    .background(if (big) Color.Transparent else if (m.mine) BubbleOut else BubbleIn)
                    .padding(10.dp, 7.dp)
            ) {
                if (isGroup && !m.mine && m.sender != null) {
                    Text(m.sender, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                val label = when (m.kind) {
                    Kind.LOCATION -> "📍 Lokasi\n${m.text}"
                    Kind.FILE -> "📎 ${m.text}"
                    Kind.MONEY -> "💰 ${m.text}"
                    else -> m.text
                }
                if (big) Text(m.text, fontSize = 56.sp) else Text(label, color = TextMain, fontSize = 15.sp)
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.time, color = TextSub, fontSize = 10.sp)
                    if (m.mine) {
                        Spacer(Modifier.width(6.dp))
                        val tag = when (m.status) {
                            Status.SENDING -> "🕒"
                            Status.DELIVERED -> "D"
                            Status.READ -> "R"
                        }
                        val tagColor = if (m.status == Status.READ) Accent else Color(0xFF9E9E9E)
                        Text(tag, color = tagColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ---------- Panggilan suara (simulasi) ----------
@Composable
fun CallScreen(name: String, onEnd: () -> Unit) {
    var seconds by remember { mutableIntStateOf(-2) }
    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) { delay(1000); seconds++ }
    }
    val label = if (seconds < 0) "Memanggil..." else "%02d:%02d".format(seconds / 60, seconds % 60)
    Column(
        Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Avatar(name, 120)
        Spacer(Modifier.height(16.dp))
        Text(name, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Accent, fontSize = 16.sp)
        Text("Simulasi: belum ada audio sungguhan", color = TextSub, fontSize = 11.sp)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(if (muted) Accent else Color(0xFFE1EAF3))
                    .clickable { muted = !muted },
                contentAlignment = Alignment.Center
            ) { Text(if (muted) "🔇" else "🎤", fontSize = 24.sp) }
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFF44336)).clickable(onClick = onEnd),
                contentAlignment = Alignment.Center
            ) { Text("✕", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ---------- Tab 2: kontak (+ tambah lewat PIN, Now Playing) ----------
@Composable
fun ContactsScreen(contacts: List<Contact>, onOpen: (Contact) -> Unit, onAdd: (Contact) -> Unit) {
    var showAdd by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Bg)) {
        Header("Kontak") {
            TextButton(onClick = { showAdd = true }) { Text("+ PIN", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        LazyColumn {
            items(contacts) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(c.name, presence = c.presence)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(c.name, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(if (c.note.isBlank()) c.presence.label else c.note, color = TextSub, fontSize = 13.sp)
                        if (c.nowPlaying != null) {
                            Text("♪ ${c.nowPlaying}", color = Accent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider(color = Line)
            }
        }
    }
    if (showAdd) AddPinDialog(onDismiss = { showAdd = false }) { onAdd(it); showAdd = false }
}

@Composable
fun AddPinDialog(onDismiss: () -> Unit, onAdd: (Contact) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var nm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah kontak lewat PIN") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8) },
                    label = { Text("PIN (8 karakter)") }, singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = nm, onValueChange = { nm = it }, label = { Text("Nama") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = pin.length == 8, onClick = {
                onAdd(Contact(nm.ifBlank { "Kontak " + pin.take(4) }, pin, "", Presence.OFFLINE))
            }) { Text("Tambah") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

// ---------- Tab 3: Timeline (status + like) ----------
@Composable
fun TimelineScreen(posts: MutableList<Post>, stories: MutableList<LocalStory>) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Bg)) {
        Header("Feed")
        StoryStrip(stories)
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFFF0F4F8)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (draft.isEmpty()) Text("Apa yang kamu pikirkan?", color = TextSub)
                BasicTextField(
                    value = draft, onValueChange = { draft = it },
                    textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                    cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth()
                )
            }
            TextButton(onClick = {
                if (draft.isNotBlank()) { posts.add(0, Post(MY_NAME, draft.trim(), now())); draft = "" }
            }) { Text("Kirim", color = Accent, fontWeight = FontWeight.Bold) }
        }
        HorizontalDivider(color = Line)
        LazyColumn {
            items(posts) { p ->
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.author, 36)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(p.author, color = TextMain, fontWeight = FontWeight.SemiBold)
                            Text(p.time, color = TextSub, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(p.text, color = TextMain, fontSize = 15.sp)
                    if (p.nowPlaying != null) Text("♪ ${p.nowPlaying}", color = Accent, fontSize = 12.sp)
                    TextButton(onClick = {
                        p.liked = !p.liked
                        p.likes += if (p.liked) 1 else -1
                    }) {
                        Text(
                            (if (p.liked) "👍 Disukai" else "👍 Suka") + "  ·  ${p.likes}",
                            color = if (p.liked) Accent else TextSub
                        )
                    }
                }
                HorizontalDivider(color = Line)
            }
        }
    }
}

// ---------- Tab 4: Jelajah (Games + Channels) ----------
@Composable
fun ExploreScreen(channels: List<Channel>, best: Int, onGame: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(Bg)) {
        item { Header("Jelajah") }
        item { Text("Instant Games", color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(14.dp, 14.dp, 14.dp, 4.dp)) }
        item {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onGame).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🎮", fontSize = 30.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tap Cepat", color = TextMain, fontWeight = FontWeight.SemiBold)
                    Text("Skor terbaikmu: $best", color = TextSub, fontSize = 12.sp)
                }
                Text("Main", color = Accent, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = Line)
        }
        item { Text("Channels", color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(14.dp, 14.dp, 14.dp, 4.dp)) }
        items(channels) { ch ->
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(ch.name, 40)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(ch.name, color = TextMain, fontWeight = FontWeight.SemiBold)
                    Text(ch.desc, color = TextSub, fontSize = 12.sp)
                }
                TextButton(onClick = { ch.followed = !ch.followed }) {
                    Text(if (ch.followed) "Mengikuti" else "Ikuti", color = if (ch.followed) TextSub else Accent)
                }
            }
            HorizontalDivider(color = Line)
        }
    }
}

// ---------- Game: Tap Cepat ----------
@Composable
fun GameScreen(best: Int, onScore: (Int) -> Unit, onBack: () -> Unit) {
    var time by remember { mutableIntStateOf(10) }
    var taps by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        if (running) {
            while (time > 0) { delay(1000); time-- }
            onScore(taps)
            running = false
        }
    }

    val board = listOf("Rani" to 42, "Budi" to 35, "Kamu" to maxOf(best, taps)).sortedByDescending { it.second }

    Column(Modifier.fillMaxSize().background(Bg).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Header("Tap Cepat") { TextButton(onClick = onBack) { Text("Tutup", color = Color.White) } }
        Spacer(Modifier.height(20.dp))
        Text("Waktu: $time   Tap: $taps", color = TextMain, fontSize = 18.sp)
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier.size(180.dp).clip(CircleShape).background(if (running) Accent else Color(0xFFE1EAF3))
                .clickable { if (running) taps++ },
            contentAlignment = Alignment.Center
        ) { Text(if (running) "TAP!" else "Siap?", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(20.dp))
        Button(onClick = { if (!running) { taps = 0; time = 10; running = true } }, enabled = !running) { Text("Mulai") }
        Spacer(Modifier.height(24.dp))
        Text("Papan skor", color = TextSub, fontSize = 12.sp)
        board.forEachIndexed { i, (n, s) ->
            Text("${i + 1}. $n  —  $s", color = if (n == "Kamu") Accent else TextMain, fontSize = 15.sp, modifier = Modifier.padding(4.dp))
        }
        Text("Skor Rani dan Budi hanya contoh", color = TextSub, fontSize = 10.sp)
    }
}

// ---------- Broadcast ----------
@Composable
fun BroadcastScreen(contacts: List<Contact>, scope: CoroutineScope, chatFor: (String) -> Chat, onBack: () -> Unit) {
    val selected = remember { mutableStateListOf<String>() }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }

    fun toggle(n: String) { if (n in selected) selected.remove(n) else selected.add(n) }

    Column(Modifier.fillMaxSize().background(Bg).imePadding()) {
        Header("Broadcast") { TextButton(onClick = onBack) { Text("Tutup", color = Color.White) } }
        LazyColumn(Modifier.weight(1f)) {
            items(contacts) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { toggle(c.name) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = c.name in selected, onCheckedChange = { toggle(c.name) })
                    Avatar(c.name, 36)
                    Spacer(Modifier.width(10.dp))
                    Text(c.name, color = TextMain)
                }
                HorizontalDivider(color = Line)
            }
        }
        result?.let { Text(it, color = Accent, modifier = Modifier.padding(12.dp)) }
        Row(Modifier.fillMaxWidth().background(Color(0xFFFFFFFF)).navigationBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFFF0F4F8)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (text.isEmpty()) Text("Pesan broadcast", color = TextSub)
                BasicTextField(
                    value = text, onValueChange = { text = it },
                    textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                    cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth()
                )
            }
            TextButton(onClick = {
                if (text.isNotBlank() && selected.isNotEmpty()) {
                    val n = selected.size
                    selected.forEach { sendMsg(chatFor(it), text.trim(), Kind.TEXT, scope) }
                    result = "Simulasi broadcast ke $n kontak (lokal)"
                    text = ""
                    selected.clear()
                }
            }) { Text("Kirim", color = Accent, fontWeight = FontWeight.Bold) }
        }
    }
}

class DemoProfile {
    var presence by mutableStateOf(Presence.ONLINE)
    var note by mutableStateOf("Halo, pakai BBMe")
    var showMusic by mutableStateOf(true)
    var photo by mutableStateOf<ImageBitmap?>(null)
}

// ---------- Tab 5: Profil (DP, PIN, status, Now Playing) ----------
@Composable
fun ProfileScreen(profile: DemoProfile) {
    val ctx = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
            if (bmp != null) profile.photo = bmp
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())) {
        Header("Profil")
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.clickable { picker.launch("image/*") }) { Avatar(MY_NAME, 96, profile.presence, profile.photo) }
            TextButton(onClick = { picker.launch("image/*") }) { Text("Ganti foto profil", color = Accent) }
            Text(MY_NAME, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("PIN demo: $MY_PIN", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF0F4F8)).padding(12.dp)) {
                BasicTextField(
                    value = profile.note, onValueChange = { profile.note = it },
                    textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                    cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tampilkan lagu contoh (demo)", color = TextMain, fontSize = 14.sp)
                    if (profile.showMusic) Text("♪ Malam Tenang - Band Contoh", color = Accent, fontSize = 12.sp)
                }
                Switch(checked = profile.showMusic, onCheckedChange = { profile.showMusic = it })
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Presence.values().forEach { p ->
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp))
                            .background(if (p == profile.presence) Accent else Color(0xFFF0F4F8))
                            .clickable { profile.presence = p }.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(p.color))
                        Spacer(Modifier.width(5.dp))
                        Text(p.label, color = if (p == profile.presence) Color.White else TextMain, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}


data class LocalStory(val uri: Uri, val isVideo: Boolean, val created: Long = System.currentTimeMillis())

@Composable
fun StoryStrip(stories: MutableList<LocalStory>) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf<LocalStory?>(null) }
    var error by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val video = mime.startsWith("video/")
            val duration = if (video) runCatching {
                val r = MediaMetadataRetriever()
                try { r.setDataSource(ctx, uri); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L } finally { r.release() }
            }.getOrDefault(-1L) else 0L
            if (!mime.startsWith("image/") && !video) error = "Pilih foto atau video."
            else if (video && duration !in 1L..30_000L) error = "Video harus maksimal 30 detik dan dapat dibaca."
            else { stories.add(0, LocalStory(uri, video)); error = "" }
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = { picker.launch(arrayOf("image/*", "video/*")) }) { Text("+ Story") }
        stories.filter { System.currentTimeMillis() - it.created < 86_400_000L }.forEach { story ->
            OutlinedButton(onClick = { selected = story }) { Text(if (story.isVideo) "▶ Video" else "▣ Foto") }
        }
    }
    if (error.isNotEmpty()) Text(error, color = Color(0xFFB42318), modifier = Modifier.padding(horizontal = 12.dp))
    selected?.let { story ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text("Story lokal") }, text = {
            if (story.isVideo) AndroidView(factory = { context -> VideoView(context).apply { setVideoURI(story.uri); setOnPreparedListener { start() } } }, modifier = Modifier.fillMaxWidth().height(240.dp))
            else {
                val photo = remember(story.uri) { runCatching { ctx.contentResolver.openInputStream(story.uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 }) }?.asImageBitmap() }.getOrNull() }
                if (photo != null) Image(photo, contentDescription = "Story foto", modifier = Modifier.fillMaxWidth().height(240.dp), contentScale = ContentScale.Fit)
                else Text("Foto tidak dapat dibuka.")
            }
        }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Tutup") } }, dismissButton = { TextButton(onClick = { stories.remove(story); selected = null }) { Text("Hapus") } })
    }
}

@Composable
private fun NavGlyph(kind: String, tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, Offset(x1*u,y1*u), Offset(x2*u,y2*u), strokeWidth=1.8f*u)
        fun circle(x: Float,y: Float,r: Float) = drawCircle(tint,r*u,Offset(x*u,y*u),style=Stroke(1.8f*u))
        fun rect(x: Float,y:Float,w:Float,h:Float) = drawRoundRect(tint,Offset(x*u,y*u),Size(w*u,h*u),CornerRadius(2.5f*u),style=Stroke(1.8f*u))
        when(kind) {
            "chat" -> { rect(3f,4f,18f,13f); line(6f,17f,5f,21f); line(5f,21f,11f,17f); line(7f,9f,17f,9f); line(7f,12f,14f,12f) }
            "contacts" -> { circle(9f,7f,3f); circle(17f,8f,2.5f); rect(2f,13f,14f,8f); line(17f,13f,22f,14f); line(22f,14f,22f,21f) }
            "feed" -> { rect(3f,3f,18f,18f); rect(6f,6f,5f,5f); line(14f,7f,18f,7f); line(14f,10f,18f,10f); line(6f,15f,18f,15f); line(6f,18f,16f,18f) }
            "explore" -> { rect(3f,3f,7f,7f); rect(14f,3f,7f,7f); rect(3f,14f,7f,7f); rect(14f,14f,7f,7f) }
            "profile" -> { circle(12f,7f,4f); rect(4f,14f,16f,8f) }
            "search" -> { circle(10f,10f,6f); line(14.5f,14.5f,21f,21f) }
            "phone" -> { line(5f,4f,9f,8f); line(9f,8f,7f,11f); line(7f,11f,13f,17f); line(13f,17f,16f,15f); line(16f,15f,20f,19f); line(20f,19f,17f,22f); line(17f,22f,8f,18f); line(8f,18f,2f,8f); line(2f,8f,5f,4f) }
            "send" -> { line(3f,4f,21f,12f); line(21f,12f,3f,20f); line(3f,20f,7f,12f); line(7f,12f,3f,4f); line(7f,12f,21f,12f) }
        }
    }
}
