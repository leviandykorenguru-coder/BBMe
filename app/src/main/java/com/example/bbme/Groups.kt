package com.example.bbme

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupsScreen(me: Account, modifier: Modifier = Modifier) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val preferences=remember { context.getSharedPreferences("bbme_groups",Context.MODE_PRIVATE) }
    var groups by remember(me.pin) { mutableStateOf(listOf<JSONObject>()) }
    var group by remember(me.pin) { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var pins by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<JSONObject?>(null) }
    val rows=remember { mutableStateListOf<JSONObject>() }
    val receipts=remember { mutableStateMapOf<Long,Int>() }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var deleteDialog by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var draftBatch by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var draftIdentity by remember { mutableStateOf("") }
    var sendingText by remember { mutableStateOf("") }
    var sendFailed by remember { mutableStateOf(false) }
    var attachment by remember { mutableStateOf<Uri?>(null) }
    var openedMedia by remember { mutableStateOf<OnlineMessage?>(null) }
    val gid=group?.optString("id").orEmpty()
    var hidden by remember(me.pin,gid) { mutableStateOf(preferences.getStringSet("hidden_${me.pin}_$gid",emptySet()).orEmpty().toSet()) }
    val listState=rememberLazyListState()
    fun launchTask(task:suspend ()->Unit) {
        if(busy)return
        busy=true;error=""
        scope.launch {try {task()} catch(e:CancellationException){throw e} catch(e:Exception){error=e.message?:"Permintaan gagal"}finally{busy=false}}
    }
    suspend fun refreshGroups(){groups=request("/groups",me.token).getJSONArray("groups").objects()}
    suspend fun refreshGroup(id:String){group=request("/group?id=$id",me.token)}
    fun open(id:String){launchTask {rows.clear();receipts.clear();selected=emptySet();draft="";sendingText="";sendFailed=false;refreshGroup(id)}}
    fun close(){group=null;details=false;selected=emptySet();rows.clear();draft="";sendingText=""}
    BackHandler(group!=null || details){if(details)details=false else close()}
    LaunchedEffect(me.token){while(true){if(BbmeNotify.visible)try{refreshGroups()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Gagal memuat grup"};delay(120000)}}
    LaunchedEffect(me.token,gid){
        if(gid.isEmpty())return@LaunchedEffect
        var cursor=0L;var lastMembers=0L
        val delivered=mutableSetOf<Long>();val read=mutableSetOf<Long>()
        while(true){
            if(!BbmeNotify.visible){delay(1000);continue}
            try{
                if(System.currentTimeMillis()-lastMembers>60000){refreshGroup(gid);lastMembers=System.currentTimeMillis()}
                val page=request("/group-messages?id=$gid&after=$cursor",me.token).getJSONArray("messages").objects()
                for(row in page){
                    val id=row.getLong("id");cursor=maxOf(cursor,id)
                    if(!row.isNull("removed_id"))rows.removeAll {it.getString("batch_id")==row.getString("batch_id")}
                    else if(rows.none{it.getLong("id")==id})rows.add(row)
                }
                val pending=rows.filter{it.getString("recipient")==me.pin && it.getLong("id") !in delivered}.map{it.getLong("id")}
                for(batch in pending.chunked(100)){request("/receipts",me.token,JSONObject().put("kind","delivered").put("ids",JSONArray(batch)));delivered.addAll(batch)}
                val visible=listState.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}.toSet()
                val reading=rows.filter{it.getString("recipient")==me.pin && it.getString("batch_id") in visible && it.getLong("id") !in read}.map{it.getLong("id")}
                if(!details)for(batch in reading.chunked(100)){request("/receipts",me.token,JSONObject().put("kind","read").put("ids",JSONArray(batch)));read.addAll(batch)}
                val outgoing=rows.filter{it.getString("sender")==me.pin && receipts[it.getLong("id")]!=2}.map{it.getLong("id")}
                for(batch in outgoing.chunked(100))for(r in request("/receipts?ids="+batch.joinToString(","),me.token).getJSONArray("receipts").objects())receipts[r.getLong("id")]=if(r.getLong("read_at")>0)2 else 1
                delay(if(page.size==100)100L else 15000L)
            }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Sinkronisasi grup gagal";delay(60000)}
        }
    }
    suspend fun send(body:String,uri:Uri?=null){
        val current=group?:return
        val id=current.getString("id")
        val recipients=current.getJSONArray("members").objects().map{it.getString("pin")}.filter{it!=me.pin}
        require(recipients.isNotEmpty()){"Tambahkan anggota sebelum mengirim"}
        val mime=uri?.let{context.contentResolver.getType(it)}.orEmpty()
        val bytes=if(uri!=null)withContext(Dispatchers.IO){
            require(mime in listOf("image/jpeg","image/png","image/webp","video/mp4")){"Pilih JPG, PNG, WebP atau MP4"}
            // Each recipient has a separate ciphertext. Bound the total encrypted upload.
            val limit=minOf(8388608,7800000/recipients.size)
            context.contentResolver.openInputStream(uri)?.use{input->
                val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
                while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=limit){"Media terlalu besar untuk ${recipients.size} penerima; maksimal ${limit/1024} KB"};output.write(buffer,0,n)}
                output.toByteArray()
            }?:error("Media tidak dapat dibaca")
        }else null
        val copies=JSONArray()
        for(peer in recipients){
            ChatCrypto.checked(context,me,peer)
            val copy=withContext(Dispatchers.IO){
                JSONObject().put("to",peer).put("body","E2V1:"+ChatCrypto.encrypt(context,me.pin,peer,"group:$id:text",body.toByteArray(Charsets.UTF_8))).apply{
                    if(bytes!=null)put("mime","e2:$mime").put("media",ChatCrypto.encrypt(context,me.pin,peer,"group:$id:media:$mime",bytes))
                }
            };copies.put(copy)
        }
        val result=request("/group-messages",me.token,JSONObject().put("id",id).put("revision",current.getInt("revision")).put("batch",draftBatch).put("copies",copies)).getJSONArray("messages")
        if(group?.optString("id")==id)for(row in result.objects())if(rows.none{it.getLong("id")==row.getLong("id")})rows.add(row)
        draftBatch=UUID.randomUUID().toString();sendingText="";sendFailed=false
    }
    fun sendDraft(body:String,uri:Uri?=null){
        if(busy)return
        val identity="$gid|$body|${uri?.toString().orEmpty()}"
        if(draftIdentity!=identity){draftBatch=UUID.randomUUID().toString();draftIdentity=identity}
        sendingText=body;sendFailed=false
        launchTask {try{send(body,uri);if(draft.trim()==body)draft="";attachment=null}catch(e:Exception){sendFailed=true;throw e}}
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){attachment=it}
    val avatarPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)launchTask{val media=withContext(Dispatchers.IO){profilePhoto(context,uri)};request("/group",me.token,JSONObject().put("id",gid).put("action","avatar").put("media",media));refreshGroup(gid)}}
    Column(modifier.fillMaxWidth().padding(12.dp)){
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        if(group==null){
            Row(verticalAlignment=Alignment.CenterVertically){Text("Grup",modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleLarge);TextButton(enabled=!busy,onClick={name="";pins="";create=true}){Text("+ Buat grup")}}
            LazyColumn{items(groups,key={it.getString("id")}){g->ListItem(headlineContent={Text(g.getString("name"))},supportingContent={Text(if(g.optInt("muted")==1)"Dibisukan" else "Ketuk untuk membuka")},modifier=Modifier.clickable{open(g.getString("id"))})}}
        }else{
            val current=group!!
            Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={close()}){Text("‹")};Text(current.getString("name"),Modifier.weight(1f));TextButton(onClick={details=!details}){Text(if(details)"Chat" else "Info")}}
            if(details){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
                    val avatar=remember(current.optString("avatar")){decodeAvatar(current.optString("avatar"))}
                    avatar?.let{Image(it,null,Modifier.size(96.dp))}
                    Text("${current.getJSONArray("members").length()} anggota")
                    Row(verticalAlignment=Alignment.CenterVertically){Text("Bisukan notifikasi",Modifier.weight(1f));Switch(checked=current.optInt("muted")==1,enabled=!busy,onCheckedChange={v->launchTask{request("/group",me.token,JSONObject().put("id",gid).put("action","mute").put("muted",v));refreshGroup(gid)}})}
                    val admin=current.getString("owner")==me.pin
                    if(admin){
                        OutlinedTextField(name,{name=it.take(80)},label={Text("Nama grup baru")})
                        TextButton(enabled=!busy&&name.isNotBlank(),onClick={launchTask{request("/group",me.token,JSONObject().put("id",gid).put("action","rename").put("name",name));refreshGroup(gid);refreshGroups();name=""}}){Text("Simpan nama")}
                        TextButton(enabled=!busy,onClick={avatarPicker.launch("image/*")}){Text("Ganti foto grup")}
                        OutlinedTextField(pins,{pins=it.uppercase().filter{c->c in "0123456789ABCDEF"}.take(12)},label={Text("PIN anggota baru")})
                        TextButton(enabled=!busy&&pins.length==12,onClick={launchTask{request("/group",me.token,JSONObject().put("id",gid).put("action","add").put("pin",pins));refreshGroup(gid);pins=""}}){Text("Tambah anggota")}
                    }
                    for(member in current.getJSONArray("members").objects()){
                        val pin=member.getString("pin")
                        Text(member.getString("name")+if(pin==current.getString("owner"))" • Admin" else "")
                        Text(pin,style=MaterialTheme.typography.bodySmall)
                        if(admin&&pin!=me.pin)Row{
                            TextButton(enabled=!busy,onClick={confirm=JSONObject().put("action","remove").put("pin",pin).put("label","Keluarkan anggota $pin?")}){Text("Keluarkan")}
                            TextButton(enabled=!busy,onClick={confirm=JSONObject().put("action","admin").put("pin",pin).put("label","Alihkan admin ke $pin?")}){Text("Jadikan admin")}
                        }
                    }
                    TextButton(enabled=!busy,onClick={confirm=JSONObject().put("action","leave").put("label","Keluar dari grup?")}){Text("Keluar grup")}
                    if(admin)TextButton(enabled=!busy,onClick={confirm=JSONObject().put("action","delete").put("label","Tutup grup untuk semua anggota?")}){Text("Hapus grup",color=Color.Red)}
                }
            }else{
                val thread=rows.groupBy{it.getString("batch_id")}.filterKeys{it !in hidden}.values.map{it.first()}.sortedBy{it.getLong("id")}
                if(selected.isNotEmpty())Row{Text("${selected.size} pesan dipilih",Modifier.weight(1f));TextButton(onClick={deleteDialog=true}){Text("Hapus")};TextButton(onClick={selected=emptySet()}){Text("Batal")}}
                LazyColumn(Modifier.weight(1f),state=listState){items(thread,key={it.getString("batch_id")}){row->
                    val batch=row.getString("batch_id");val sender=row.getString("sender");val recipient=row.getString("recipient");val mine=sender==me.pin
                    val plain by produceState("Membuka pesan…",row.getString("body"),gid){
                        value=try{ChatCrypto.checked(context,me,if(mine)recipient else sender);withContext(Dispatchers.IO){String(ChatCrypto.decrypt(context,me.pin,sender,recipient,"group:$gid:text",row.getString("body").removePrefix("E2V1:")),Charsets.UTF_8)}}catch(e:CancellationException){throw e}catch(_:Exception){"Pesan terkunci. Periksa kunci kontak."}
                    }
                    Column(Modifier.fillMaxWidth().background(if(batch in selected)Color(0xFFBAE1F5) else if(mine)Color(0xFFD4EEF9)else Color.White).combinedClickable(onClick={if(selected.isNotEmpty())selected=if(batch in selected)selected-batch else selected+batch},onLongClick={selected=selected+batch}).padding(10.dp)){
                        Text(current.getJSONArray("members").objects().firstOrNull{it.getString("pin")==sender}?.optString("name")?:sender,style=MaterialTheme.typography.labelSmall)
                        Text(if(plain=="PING!")"⚡ PING!" else plain)
                        if(row.optString("mime").isNotBlank())TextButton(onClick={openedMedia=OnlineMessage(row.getLong("id"),sender,recipient,row.getString("body"),row.getString("mime"))}){Text("Buka media")}
                        if(mine){val states=rows.filter{it.getString("batch_id")==batch}.map{receipts[it.getLong("id")]?:0};Text(if(states.all{it==2})"R" else if(states.all{it>=1})"D"else "✓",modifier=Modifier.align(Alignment.End))}
                    };Spacer(Modifier.height(6.dp))
                }}
                if(sendingText.isNotEmpty())Text((if(sendFailed)"! "else "Mengirim… ")+sendingText)
                Row{TextButton(enabled=!busy,onClick={sendDraft("PING!")}){Text("PING!")};TextButton(enabled=!busy,onClick={picker.launch("*/*")}){Text("Lampirkan")}}
                Row(verticalAlignment=Alignment.CenterVertically){OutlinedTextField(draft,{if(it!=draft){draftBatch=UUID.randomUUID().toString()};draft=it.take(4000)},modifier=Modifier.weight(1f),maxLines=4,placeholder={Text("Tulis pesan…")});Button(enabled=!busy&&draft.isNotBlank(),onClick={sendDraft(draft.trim())}){Text("Kirim")}}
            }
        }
    }
    if(create)AlertDialog(onDismissRequest={if(!busy)create=false},title={Text("Buat grup")},text={Column{OutlinedTextField(name,{name=it.take(80)},label={Text("Nama grup")});OutlinedTextField(pins,{pins=it.uppercase()},label={Text("PIN anggota, pisahkan koma")});Text("Maksimal 16 anggota termasuk Anda.")}},confirmButton={TextButton(enabled=!busy,onClick={launchTask{val members=pins.split(',', ' ','\n').filter{it.isNotBlank()};val result=request("/groups",me.token,JSONObject().put("name",name).put("pins",JSONArray(members)));create=false;refreshGroups();rows.clear();refreshGroup(result.getString("id"));pins="";name=""}}){Text("Buat")}},dismissButton={TextButton(enabled=!busy,onClick={create=false}){Text("Batal")}})
    confirm?.let{action->AlertDialog(onDismissRequest={if(!busy)confirm=null},title={Text(action.getString("label"))},confirmButton={TextButton(enabled=!busy,onClick={launchTask{request("/group",me.token,JSONObject(action.toString()).put("id",gid));if(action.getString("action") in listOf("leave","delete"))close()else refreshGroup(gid);refreshGroups();confirm=null}}){Text("Lanjutkan")}},dismissButton={TextButton(enabled=!busy,onClick={confirm=null}){Text("Batal")}})}
    if(deleteDialog)AlertDialog(onDismissRequest={if(!busy)deleteDialog=false},title={Text("Hapus ${selected.size} pesan?")},text={Column{Text("Pilih penghapusan untuk perangkat ini atau semua penerima.");if(rows.filter{it.getString("batch_id") in selected}.all{it.getString("sender")==me.pin})TextButton(enabled=!busy,onClick={launchTask{for(batch in selected)request("/group-retract",me.token,JSONObject().put("id",gid).put("batch",batch));rows.removeAll{it.getString("batch_id") in selected};selected=emptySet();deleteDialog=false}}){Text("Hapus untuk semua orang")}}},confirmButton={TextButton(enabled=!busy,onClick={hidden=hidden+selected;preferences.edit().putStringSet("hidden_${me.pin}_$gid",hidden).apply();selected=emptySet();deleteDialog=false}){Text("Hapus untuk saya")}},dismissButton={TextButton(enabled=!busy,onClick={deleteDialog=false}){Text("Batal")}})
    attachment?.let{uri->OutgoingAttachmentDialog(uri,context.contentResolver.getType(uri).orEmpty(),group?.optString("name").orEmpty(),onCancel={attachment=null}){sendDraft(if(context.contentResolver.getType(uri)?.startsWith("image/")==true)"[Foto]"else "[Video]",uri)}}
    openedMedia?.let{ChatMediaDialog(it,me.token,me.pin,groupId=gid,close={openedMedia=null})}
}

