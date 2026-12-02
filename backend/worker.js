// Experimental BBMe API. HTTPS, not end-to-end encrypted.
export default { async fetch(req, env) {
  if (new URL(req.url).pathname === '/health' && req.method === 'GET') return Response.json({ok:true,service:'BBMe',version:'1.20'});
  return env.MESSENGER.get(env.MESSENGER.idFromName('v1')).fetch(req);
}};
class ApiError extends Error {
  constructor(status, code, message) { super(message); this.status=status; this.code=code; }
}
const hex = bytes => Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2,'0')).join('');
const randomHex = n => hex(crypto.getRandomValues(new Uint8Array(n)));
const hashPassword = async (password,salt) => {
  const key = await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits']);
  return hex(await crypto.subtle.deriveBits({name:'PBKDF2',hash:'SHA-256',salt:new TextEncoder().encode(salt),iterations:100000},key,256));
};
const validUser = u => /^[a-z0-9._]{3,20}$/.test(u);
const validPass = p => typeof p==='string' && p.length>=6 && p.length<=128;
const same = (a,b) => { if(a.length!==b.length)return false; let d=0; for(let i=0;i<a.length;i++)d|=a.charCodeAt(i)^b.charCodeAt(i); return d===0; };
const b64url = bytes => btoa(String.fromCharCode(...new Uint8Array(bytes))).replaceAll('+','-').replaceAll('/','_').replaceAll('=','');
const enc = str => b64url(new TextEncoder().encode(str));
let cachedAccess = null;
async function firebaseAccess(env) {
  const account=JSON.parse(env.FIREBASE_SERVICE_ACCOUNT||'{}');
  if(account.project_id!=='bbme-177f4'||!account.private_key||!account.client_email)throw Error('FCM configuration missing');
  const now=Math.floor(Date.now()/1000);
  if(cachedAccess && cachedAccess.until>now+60)return cachedAccess.token;
  const unsigned=enc(JSON.stringify({alg:'RS256',typ:'JWT'}))+'.'+enc(JSON.stringify({iss:account.client_email,scope:'https://www.googleapis.com/auth/firebase.messaging',aud:'https://oauth2.googleapis.com/token',iat:now,exp:now+3600}));
  const pem=account.private_key.replace(/-----[^-]+-----/g,'').replace(/\s/g,'');
  const key=await crypto.subtle.importKey('pkcs8',Uint8Array.from(atob(pem),c=>c.charCodeAt(0)),{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['sign']);
  const assertion=unsigned+'.'+b64url(await crypto.subtle.sign('RSASSA-PKCS1-v1_5',key,new TextEncoder().encode(unsigned)));
  const r=await fetch('https://oauth2.googleapis.com/token',{method:'POST',body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion})});
  if(!r.ok)throw Error('FCM authorization failed');
  const d=await r.json();cachedAccess={token:d.access_token,until:now+Math.min(Number(d.expires_in)||3600,3600)};return cachedAccess.token;
}
export class Messenger {
  async chat(action, actor, args = {}) {
    const key = this.env.SUPABASE_SERVICE_ROLE_KEY;
    if (!key) throw new ApiError(503,'SUPABASE_NOT_CONFIGURED','Penyimpanan chat belum dikonfigurasi');
    let response;
    try {
      response = await fetch('https://bzbwwewgyhycexqcvyrs.supabase.co/rest/v1/rpc/bbme_chat', {
        method: 'POST',
        headers: {
          apikey: key,
          Authorization: 'Bearer ' + key,
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({action, actor, args}),
        signal: AbortSignal.timeout(15000)
      });
    } catch (error) {
      const timeout=error?.name==='TimeoutError'||error?.name==='AbortError';
      console.error('Supabase request failed', {action,timeout,message:error?.message});
      throw new ApiError(timeout?504:502,timeout?'SUPABASE_TIMEOUT':'SUPABASE_UNREACHABLE',timeout?'Penyimpanan chat terlalu lama merespons':'Penyimpanan chat tidak dapat dijangkau');
    }
    if (!response.ok) {
      const detail=(await response.text().catch(()=>'' )).slice(0,500);
      console.error('Supabase RPC rejected', {action,status:response.status,detail});
      throw new ApiError(502,'SUPABASE_RPC_FAILED','Penyimpanan chat menolak permintaan');
    }
    try { return await response.json(); }
    catch (error) {
      console.error('Supabase returned invalid JSON', {action,message:error?.message});
      throw new ApiError(502,'SUPABASE_INVALID_RESPONSE','Respons penyimpanan chat tidak valid');
    }
  }

  constructor(ctx,env) {
    this.ctx=ctx;this.env=env;
    this.storage=ctx.storage;
    this.sql=ctx.storage.sql;
    this.sql.exec('CREATE TABLE IF NOT EXISTS chat_groups(id TEXT PRIMARY KEY, name TEXT NOT NULL, owner TEXT NOT NULL, revision INTEGER NOT NULL DEFAULT 1, deleted INTEGER NOT NULL DEFAULT 0)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS group_members(group_id TEXT NOT NULL, pin TEXT NOT NULL, muted INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(group_id,pin))');
    this.sql.exec('CREATE TABLE IF NOT EXISTS now_playing(pin TEXT PRIMARY KEY, title TEXT NOT NULL, expires INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS public_profiles(pin TEXT PRIMARY KEY, public INTEGER NOT NULL DEFAULT 0, last_seen INTEGER NOT NULL DEFAULT 0)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS public_room(id INTEGER PRIMARY KEY AUTOINCREMENT, pin TEXT NOT NULL, username TEXT NOT NULL, body TEXT NOT NULL, buzz INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)');
    try { this.sql.exec("ALTER TABLE public_room ADD COLUMN media TEXT NOT NULL DEFAULT ''"); } catch (_) {}
    this.sql.exec('CREATE TABLE IF NOT EXISTS fcm_devices(pin TEXT PRIMARY KEY, session TEXT NOT NULL, token TEXT UNIQUE NOT NULL, updated INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS migration_challenges(new_pin TEXT PRIMARY KEY, old_pin TEXT NOT NULL, code_hash TEXT NOT NULL, created INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS credentials(pin TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL, salt TEXT NOT NULL, password_hash TEXT NOT NULL, recovery_hash TEXT NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS auth_limits(key TEXT PRIMARY KEY, expires INTEGER NOT NULL, count INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS contacts(owner TEXT NOT NULL, peer TEXT NOT NULL, PRIMARY KEY(owner,peer))');
    this.sql.exec('CREATE TABLE IF NOT EXISTS users(pin TEXT PRIMARY KEY, name TEXT NOT NULL, token TEXT UNIQUE NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT NOT NULL, recipient TEXT NOT NULL, body TEXT NOT NULL, sent INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS encryption_keys(pin TEXT PRIMARY KEY, pub TEXT NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS message_media(id INTEGER PRIMARY KEY, mime TEXT NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS message_media_chunks(id INTEGER NOT NULL, part INTEGER NOT NULL, media TEXT NOT NULL, PRIMARY KEY(id,part))');
    this.sql.exec('CREATE INDEX IF NOT EXISTS recipient_idx ON messages(recipient,id)');
    this.sql.exec('CREATE INDEX IF NOT EXISTS sender_idx ON messages(sender,id)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS receipts(message_id INTEGER PRIMARY KEY, delivered INTEGER NOT NULL, read_at INTEGER NOT NULL DEFAULT 0)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS avatars(pin TEXT PRIMARY KEY, media TEXT NOT NULL, updated INTEGER NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS story_chunks(story_id INTEGER NOT NULL, part INTEGER NOT NULL, media TEXT NOT NULL, PRIMARY KEY(story_id,part))');
    this.sql.exec('CREATE TABLE IF NOT EXISTS stories(id INTEGER PRIMARY KEY AUTOINCREMENT, author TEXT NOT NULL, body TEXT NOT NULL, mime TEXT NOT NULL, media TEXT NOT NULL, created INTEGER NOT NULL, visibility TEXT NOT NULL DEFAULT \'contacts\')');
    try { this.sql.exec("ALTER TABLE stories ADD COLUMN visibility TEXT NOT NULL DEFAULT 'contacts'"); } catch (_) {}
    this.sql.exec("CREATE TABLE IF NOT EXISTS calls(id TEXT PRIMARY KEY, caller TEXT NOT NULL, callee TEXT NOT NULL, mode TEXT NOT NULL, offer TEXT NOT NULL, answer TEXT NOT NULL DEFAULT '', state TEXT NOT NULL, created INTEGER NOT NULL)");
  }
  push(pin,data) {
    if(!this.env.FIREBASE_SERVICE_ACCOUNT)return;
    this.ctx.waitUntil(this.sendPush(pin,data).catch(()=>console.warn('FCM delivery attempt failed')));
  }
  async sendPush(pin,data) {
    const row=this.sql.exec('SELECT d.token,d.session FROM fcm_devices d JOIN users u ON u.pin=d.pin AND u.token=d.session WHERE d.pin=?',pin).toArray()[0];
    if(!row)return;
    const access=await firebaseAccess(this.env);
    const ttl=data.kind==='call'?'90s':data.kind==='call_end'?'120s':'86400s';
    const r=await fetch('https://fcm.googleapis.com/v1/projects/bbme-177f4/messages:send',{method:'POST',headers:{Authorization:'Bearer '+access,'Content-Type':'application/json'},body:JSON.stringify({message:{token:row.token,data:{...data,recipient:pin,session:await (async()=>hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode('bbme-push:'+row.session))))()},android:{priority:'HIGH',ttl,restricted_package_name:'com.example.bbme.messenger'}}})});
    if(!r.ok){const d=await r.json().catch(()=>({}));if(d.error?.details?.some(x=>x.errorCode==='UNREGISTERED'))this.sql.exec('DELETE FROM fcm_devices WHERE pin=? AND token=?',pin,row.token);else throw Error('FCM HTTP '+r.status)}
  }
  async fetch(req) {
    const url=new URL(req.url);
    const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'no-store'}});
    const digest=async s=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s))),b=>b.toString(16).padStart(2,'0')).join('');
    try {
      let p={};
      if(req.method==='POST'){
        const raw=await req.text();
        if(raw.length>((url.pathname==='/stories'||url.pathname==='/message-media'||url.pathname==='/group-messages')?11200000:(url.pathname==='/avatar'||url.pathname==='/group')?600000:120000))return reply({error:'Request too large'},413);
        try{p=JSON.parse(raw)}catch{return reply({error:'Invalid JSON'},400)}
        if(!p||typeof p!=='object')return reply({error:'Invalid JSON'},400);
      }
      const username=typeof p.username==='string'?p.username.trim().toLowerCase():'';
      const password=p.password;
      const authPath=['/register','/login','/recover','/credentials'].includes(url.pathname)&&req.method==='POST';
      if(authPath){
        const now=Date.now();
        const client=await digest(req.headers.get('CF-Connecting-IP')||'unknown');
        this.sql.exec('DELETE FROM auth_limits WHERE expires<=?',now);
        const keys=['ip:'+client]; if(validUser(username))keys.push('user:'+username);
        for(const key of keys){const row=this.sql.exec('SELECT count FROM auth_limits WHERE key=?',key).toArray()[0]; if(row&&row.count>=(key.startsWith('ip:')?30:8))return reply({error:'Terlalu banyak percobaan. Coba lagi 15 menit.'},429);}
        for(const key of keys)this.sql.exec('INSERT INTO auth_limits VALUES (?,?,1) ON CONFLICT(key) DO UPDATE SET count=count+1',key,now+900000);
      }
      if((url.pathname==='/login'||url.pathname==='/recover')&&req.method==='POST'){
        if(!validUser(username)||!validPass(password))return reply({error:'Username atau sandi tidak valid'},400);
        const row=this.sql.exec('SELECT c.*,u.name FROM credentials c JOIN users u ON u.pin=c.pin WHERE username=?',username).toArray()[0];
        const recovering=url.pathname==='/recover';
        const candidate=recovering?await digest(String(p.recovery||'').trim().toUpperCase().replaceAll('-','')):await hashPassword(password,row?.salt||'00000000000000000000000000000000');
        if(!row||!same(candidate,recovering?row.recovery_hash:row.password_hash))return reply({error:'Username, sandi atau kode pemulihan salah'},401);
        const token=crypto.randomUUID()+crypto.randomUUID(), tokenHash=await digest(token);
        let recovery='';
        if(recovering){
          recovery=randomHex(16).toUpperCase(); const salt=randomHex(16), passHash=await hashPassword(password,salt), recoveryHash=await digest(recovery);
          const updated=this.storage.transactionSync(()=>{const current=this.sql.exec('SELECT recovery_hash FROM credentials WHERE pin=?',row.pin).toArray()[0];if(!current||!same(current.recovery_hash,row.recovery_hash))return false;this.sql.exec('UPDATE credentials SET salt=?,password_hash=?,recovery_hash=? WHERE pin=?',salt,passHash,recoveryHash,row.pin);this.sql.exec('UPDATE users SET token=? WHERE pin=?',tokenHash,row.pin);return true;});
          if(!updated)return reply({error:'Kode pemulihan sudah digunakan'},409);
        }else{
          const updated=this.storage.transactionSync(()=>{const current=this.sql.exec('SELECT password_hash FROM credentials WHERE pin=?',row.pin).toArray()[0];if(!current||!same(current.password_hash,row.password_hash))return false;this.sql.exec('UPDATE users SET token=? WHERE pin=?',tokenHash,row.pin);return true;});if(!updated)return reply({error:'Silakan masuk ulang'},409);
        }
        return reply({pin:row.pin,name:row.name,username,token,recovery});
      }
      if(url.pathname==='/register'&&req.method==='POST'){
        const name=String(p.name||'').trim().slice(0,80);
        if(!name)return reply({error:'Name required'},400);
        const token=crypto.randomUUID()+crypto.randomUUID();
        const pin=crypto.randomUUID().replaceAll('-','').slice(0,12).toUpperCase();
        if(!validUser(username)||!validPass(password))return reply({error:'Username 3–20 karakter dan sandi minimal 6 karakter diperlukan'},400);
        const salt=randomHex(16), recovery=randomHex(16).toUpperCase(), passHash=await hashPassword(password,salt), recoveryHash=await digest(recovery), tokenHash=await digest(token);
        const created=this.storage.transactionSync(()=>{if(this.sql.exec('SELECT pin FROM credentials WHERE username=?',username).toArray().length)return false;this.sql.exec('INSERT INTO users VALUES (?,?,?)',pin,name,tokenHash);this.sql.exec('INSERT INTO credentials VALUES (?,?,?,?,?)',pin,username,salt,passHash,recoveryHash);return true;});
        if(!created)return reply({error:'Username sudah dipakai'},409);
        return reply({pin,name,username,token,recovery},201);
      }
      const token=req.headers.get('Authorization')?.replace(/^Bearer /,'')||'';
      if(token.length!==72)return reply({error:'Unauthorized'},401);
      const me=this.sql.exec('SELECT pin,name FROM users WHERE token=?',await digest(token)).toArray()[0];
      if(!me)return reply({error:'Unauthorized'},401);
      if (url.pathname === '/groups') {
        if (req.method === 'GET') return reply({groups:this.sql.exec('SELECT g.*,m.muted FROM chat_groups g JOIN group_members m ON m.group_id=g.id WHERE m.pin=? AND g.deleted=0 ORDER BY g.name',me.pin).toArray()});
        if (req.method === 'POST') {
          const name=typeof p.name==='string'?p.name.trim():'';
          const pins=Array.isArray(p.pins)?[...new Set([me.pin,...p.pins])]:[];
          if (!name || name.length>80 || pins.length<2 || pins.length>16 || !pins.every(pin=>typeof pin==='string' && /^[0-9A-F]{12}$/.test(pin) && this.sql.exec('SELECT 1 FROM users WHERE pin=?',pin).toArray().length)) return reply({error:'Nama dan 2–16 anggota diperlukan'},400);
          if(this.sql.exec('SELECT count(*) n FROM chat_groups WHERE owner=? AND deleted=0',me.pin).toArray()[0].n>=20)return reply({error:'Batas 20 grup tercapai'},409);
          const id=crypto.randomUUID();
          this.storage.transactionSync(()=>{this.sql.exec('INSERT INTO chat_groups(id,name,owner) VALUES(?,?,?)',id,name,me.pin);for(const pin of pins)this.sql.exec('INSERT INTO group_members(group_id,pin) VALUES(?,?)',id,pin);});
          return reply({id},201);
        }
      }
      if (['/group','/group-messages','/group-retract'].includes(url.pathname)) {
        if (!this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({error:'Penyimpanan grup belum aktif'},503);
        const id=String(req.method==='GET'?url.searchParams.get('id')||'':p.id||'');
        const group=this.sql.exec('SELECT g.*,m.muted FROM chat_groups g JOIN group_members m ON m.group_id=g.id WHERE g.id=? AND m.pin=? AND g.deleted=0',id,me.pin).toArray()[0];
        if(!group)return reply({error:'Grup tidak tersedia'},404);
        const members=this.sql.exec('SELECT m.pin,u.name,m.muted FROM group_members m JOIN users u ON u.pin=m.pin WHERE m.group_id=? ORDER BY m.pin',id).toArray();
        if(url.pathname==='/group') {
          if(req.method==='GET') {
            const avatar=await this.chat('avatar-get',me.pin,{pin:'group:'+id});
            return reply({...group,members:members.map(({pin,name})=>({pin,name})),avatar:avatar?.media||''});
          }
          if(req.method==='POST') {
            if(p.action==='mute') { this.sql.exec('UPDATE group_members SET muted=? WHERE group_id=? AND pin=?',p.muted===true?1:0,id,me.pin);return reply({ok:true}); }
            if(p.action==='leave') {
              if(group.owner===me.pin && members.length>1)return reply({error:'Alihkan admin sebelum keluar'},409);
              this.storage.transactionSync(()=>{this.sql.exec('DELETE FROM group_members WHERE group_id=? AND pin=?',id,me.pin);this.sql.exec('UPDATE chat_groups SET revision=revision+1,deleted=? WHERE id=?',members.length===1?1:0,id);});return reply({ok:true});
            }
            if(group.owner!==me.pin)return reply({error:'Hanya admin yang dapat mengubah grup'},403);
            if(p.action==='avatar') {
              const media=typeof p.media==='string'?p.media:'';
              if(media.length>500000 || (media && (!/^[A-Za-z0-9+/]+={0,2}$/.test(media)||!media.startsWith('/9j/'))))return reply({error:'Foto grup tidak valid'},400);
              return reply(await this.chat('avatar-put','group:'+id,{media}));
            }
            if(p.action==='rename') {
              const name=typeof p.name==='string'?p.name.trim():'';
              if(!name || name.length>80)return reply({error:'Nama grup tidak valid'},400);
              this.sql.exec('UPDATE chat_groups SET name=? WHERE id=?',name,id);return reply({ok:true});
            }
            if(p.action==='delete') {this.sql.exec('UPDATE chat_groups SET deleted=1,revision=revision+1 WHERE id=?',id);return reply({ok:true});}
            const pin=typeof p.pin==='string'?p.pin.toUpperCase():'';
            if(p.action==='admin') {
              if(!members.some(m=>m.pin===pin))return reply({error:'Pilih anggota grup'},400);
              this.sql.exec('UPDATE chat_groups SET owner=?,revision=revision+1 WHERE id=?',pin,id);return reply({ok:true});
            }
            if(p.action==='add') {
              if(members.some(m=>m.pin===pin))return reply({ok:true});
              if(members.length>=16 || !this.sql.exec('SELECT 1 FROM users WHERE pin=?',pin).toArray().length)return reply({error:'PIN tidak tersedia atau grup penuh'},400);
              this.storage.transactionSync(()=>{this.sql.exec('INSERT INTO group_members(group_id,pin) VALUES(?,?)',id,pin);this.sql.exec('UPDATE chat_groups SET revision=revision+1 WHERE id=?',id);});return reply({ok:true});
            }
            if(p.action==='remove') {
              if(pin===group.owner)return reply({error:'Alihkan admin terlebih dahulu'},409);
              this.storage.transactionSync(()=>{this.sql.exec('DELETE FROM group_members WHERE group_id=? AND pin=?',id,pin);this.sql.exec('UPDATE chat_groups SET revision=revision+1 WHERE id=?',id);});return reply({ok:true});
            }
            return reply({error:'Tindakan tidak valid'},400);
          }
        }
        if(url.pathname==='/group-messages' && req.method==='GET') {
          const after=Math.max(0,Math.floor(Number(url.searchParams.get('after'))||0));
          return reply({messages:await this.chat('group-list',me.pin,{id,after})});
        }
        if(url.pathname==='/group-messages' && req.method==='POST') {
          if(p.revision!==group.revision)return reply({error:'Anggota grup berubah. Muat ulang grup sebelum mengirim.'},409);
          const recipients=members.filter(m=>m.pin!==me.pin);
          const copies=Array.isArray(p.copies)?p.copies:[];
          if(!/^[a-f0-9-]{36}$/.test(String(p.batch||'')) || !recipients.length || copies.length!==recipients.length || new Set(copies.map(c=>c?.to)).size!==copies.length || !copies.every(c=>c && recipients.some(m=>m.pin===c.to) && typeof c.body==='string' && c.body.startsWith('E2V1:') && c.body.length<=24000 && (!c.media || (typeof c.media==='string' && c.media.length<=11185000 && /^[A-Za-z0-9+/]+={0,2}$/.test(c.media) && ['e2:image/jpeg','e2:image/png','e2:image/webp','e2:video/mp4'].includes(c.mime)))))return reply({error:'Pesan grup terenkripsi tidak valid'},400);
          const messages=await this.chat('group-send',me.pin,{id,batch:p.batch,copies});
          for(const member of recipients)if(!member.muted){const message=messages.find(m=>m.recipient===member.pin);if(message)this.push(member.pin,{kind:'message',id:String(message.id),group:id});}
          return reply({messages},201);
        }
        if(url.pathname==='/group-retract' && req.method==='POST') {
          if(typeof p.batch!=='string' || !/^[a-f0-9-]{36}$/.test(p.batch))return reply({error:'Pesan tidak valid'},400);
          await this.chat('group-retract',me.pin,{id,batch:p.batch});return reply({ok:true});
        }
      }
      if (url.pathname === '/now-playing' && req.method === 'POST') {
        if (typeof p.title !== 'string' || p.title.length > 160) return reply({error:'Judul tidak valid'},400);
        const title = p.title.trim();
        if (!title) this.sql.exec('DELETE FROM now_playing WHERE pin=?',me.pin);
        else this.sql.exec('INSERT OR REPLACE INTO now_playing(pin,title,expires) VALUES (?,?,?)',me.pin,title,Date.now()+120000);
        return reply({ok:true});
      }
      if (url.pathname === '/presence' && req.method === 'POST') {
        this.sql.exec('INSERT INTO public_profiles(pin,last_seen) VALUES (?,?) ON CONFLICT(pin) DO UPDATE SET last_seen=excluded.last_seen',me.pin,Date.now());
        return reply({ok:true});
      }
      if (url.pathname === '/public-profile' && req.method === 'POST') {
        const pub = p.public === true ? 1 : 0;
        this.sql.exec('INSERT INTO public_profiles(pin,public,last_seen) VALUES (?,?,?) ON CONFLICT(pin) DO UPDATE SET public=excluded.public,last_seen=excluded.last_seen',me.pin,pub,Date.now());
        return reply({ok:true,public:pub===1});
      }
      if(url.pathname==='/public-room'){
        const active=this.sql.exec('SELECT COUNT(*) AS n FROM public_profiles WHERE last_seen>?',Date.now()-300000).toArray()[0].n;
        if(req.method==='GET'){
          const after=Number(url.searchParams.get('after')||0)||0;
          const rows=after>0?this.sql.exec('SELECT id,username,body,buzz,created,media FROM public_room WHERE id>? ORDER BY id ASC LIMIT 100',after).toArray():this.sql.exec('SELECT id,username,body,buzz,created,media FROM public_room ORDER BY id DESC LIMIT 100').toArray().reverse();
          return reply({messages:rows.map(r=>({id:r.id,username:r.username,body:r.body,buzz:!!r.buzz,created:r.created,media:r.media||''})),active});
        }
        if(req.method==='POST'){
          const body=typeof p.body==='string'?p.body.trim().slice(0,500):'',buzz=p.buzz===true,media=typeof p.media==='string'?p.media.slice(0,600000):'';
          if(!buzz&&!body&&!media)return reply({error:'Pesan kosong'},400);
          const now=Date.now();
          const last=this.sql.exec('SELECT created,buzz FROM public_room WHERE pin=? ORDER BY id DESC LIMIT 1',me.pin).toArray()[0];
          if(last&&now-last.created<(buzz?8000:1200))return reply({error:'Terlalu cepat, tunggu sebentar'},429);
          const cred=this.sql.exec('SELECT username FROM credentials WHERE pin=?',me.pin).toArray()[0];
          const uname=cred?cred.username:(this.sql.exec('SELECT name FROM users WHERE pin=?',me.pin).toArray()[0]?.name||me.pin);
          this.sql.exec('INSERT INTO public_room(pin,username,body,buzz,created,media) VALUES (?,?,?,?,?,?)',me.pin,uname,buzz?'':body,buzz?1:0,now,buzz?'':media);
          this.sql.exec('DELETE FROM public_room WHERE id<=(SELECT MAX(id) FROM public_room)-500');
          return reply({ok:true});
        }
      }
      if (url.pathname === '/public-users' && req.method === 'GET') {
        const now = Date.now();
        const rows = this.sql.exec('SELECT u.pin,u.name,pp.last_seen,(SELECT title FROM now_playing np WHERE np.pin=u.pin AND np.expires>?) AS playing FROM users u JOIN public_profiles pp ON pp.pin=u.pin WHERE pp.public=1 ORDER BY pp.last_seen DESC LIMIT 200',now).toArray();
        return reply({users:rows.map(r=>({pin:r.pin,name:r.name,last_seen:r.last_seen,playing:r.playing||'',active:now-r.last_seen<300000})),active:rows.filter(r=>now-r.last_seen<300000).length,total:rows.length});
      }
      if(url.pathname==='/push-token'&&req.method==='POST'){
        const session=await digest(token);
        if(p.action==='remove'){this.sql.exec('DELETE FROM fcm_devices WHERE pin=? AND session=?',me.pin,session);return reply({ok:true});}
        const device=typeof p.token==='string'?p.token:'';
        if(device.length<20||device.length>4096)return reply({error:'Invalid FCM token'},400);
        const registered = this.sql.exec('SELECT session,token FROM fcm_devices WHERE pin=?',me.pin).toArray()[0];
        if (registered?.token === device && registered.session === session) return reply({ok:true});
        this.storage.transactionSync(()=>{this.sql.exec('DELETE FROM fcm_devices WHERE token=?',device);this.sql.exec('INSERT OR REPLACE INTO fcm_devices VALUES (?,?,?,?)',me.pin,session,device,Date.now());});
        return reply({ok:true});
      }
      if(url.pathname==='/encryption-key'){
        if(req.method==='POST'){
          const pub=typeof p.pub==='string'?p.pub:'';
          if(pub.length>256||!pub)return reply({error:'Invalid key'},400);
          try{await crypto.subtle.importKey('spki',Uint8Array.from(atob(pub),x=>x.charCodeAt(0)),{name:'ECDH',namedCurve:'P-256'},false,[])}catch{return reply({error:'Invalid key'},400)}
          this.sql.exec('INSERT OR IGNORE INTO encryption_keys VALUES (?,?)',me.pin,pub);
          const saved=this.sql.exec('SELECT pub FROM encryption_keys WHERE pin=?',me.pin).toArray()[0];
          if(saved.pub!==pub)return reply({error:'Kunci perangkat berbeda. Jangan hapus data aplikasi lama.'},409);
          return reply({pub:saved.pub});
        }
        if(req.method==='GET'){
          const pin=String(url.searchParams.get('pin')||me.pin).toUpperCase();
          const row=this.sql.exec('SELECT pub FROM encryption_keys WHERE pin=?',pin).toArray()[0];
          return row?reply(row):reply({error:'Kontak belum mengaktifkan E2EE'},404);
        }
      }
      if(url.pathname==='/migration'&&req.method==='POST'){
        const oldPin=String(p.oldPin||'').trim().toUpperCase(), now=Date.now();
        if(!/^[0-9A-F]{12}$/.test(oldPin)||oldPin===me.pin)return reply({error:'PIN lama tidak valid'},400);
        const old=this.sql.exec('SELECT name FROM users WHERE pin=?',oldPin).toArray()[0];
        const creds=this.sql.exec('SELECT username FROM credentials WHERE pin=?',me.pin).toArray()[0];
        if(!old||!creds||this.sql.exec('SELECT pin FROM credentials WHERE pin=?',oldPin).toArray().length)return reply({error:'PIN lama tidak tersedia untuk migrasi. Jika sudah punya username, masuk langsung.'},409);
        if(p.action==='start'){
          const existing=this.sql.exec('SELECT created FROM migration_challenges WHERE new_pin=?',me.pin).toArray()[0];
          if(existing&&now-existing.created<30000)return reply({error:'Tunggu 30 detik sebelum membuat kode baru'},429);
          const code='MIGRASI BBMe '+randomHex(16).toUpperCase(), hash=await digest(code);
          this.sql.exec('DELETE FROM migration_challenges WHERE created<?',now-600000);
          this.sql.exec('INSERT OR REPLACE INTO migration_challenges VALUES (?,?,?,?)',me.pin,oldPin,hash,now);
          return reply({code,recipient:me.pin});
        }
        if(p.action==='finish'){
          const code=String(p.code||'').trim(); if(!/^MIGRASI BBMe [A-F0-9]{32}$/.test(code))return reply({error:'Kode tidak valid'},400);
          const hash=await digest(code), freshToken=crypto.randomUUID()+crypto.randomUUID(), tokenHash=await digest(freshToken), retiredHash=await digest(crypto.randomUUID()+crypto.randomUUID()), currentHash=await digest(token);
          const challenge = this.sql.exec('SELECT created FROM migration_challenges WHERE new_pin=? AND old_pin=?',me.pin,oldPin).toArray()[0];
          const verified = this.env.SUPABASE_SERVICE_ROLE_KEY && challenge
            && await this.chat('migration-code', me.pin, {from: oldPin, code, since: challenge.created});
          const result=this.storage.transactionSync(()=>{
            const ch=this.sql.exec('SELECT * FROM migration_challenges WHERE new_pin=? AND old_pin=?',me.pin,oldPin).toArray()[0];
            if(!ch||ch.created<now-600000||!same(ch.code_hash,hash))return false;
            if(!(verified && challenge.created === ch.created) && !this.sql.exec('SELECT id FROM messages WHERE sender=? AND recipient=? AND body=? AND sent>=? LIMIT 1',oldPin,me.pin,code,ch.created).toArray().length)return false;
            if(!this.sql.exec('SELECT pin FROM users WHERE pin=? AND token=?',me.pin,currentHash).toArray().length)return false;
            if(this.sql.exec('SELECT pin FROM credentials WHERE pin=?',oldPin).toArray().length||!this.sql.exec('SELECT pin FROM credentials WHERE pin=?',me.pin).toArray().length)return false;
            this.sql.exec('UPDATE credentials SET pin=? WHERE pin=?',oldPin,me.pin);
            this.sql.exec('UPDATE users SET token=? WHERE pin=?',tokenHash,oldPin);
            this.sql.exec('UPDATE users SET token=? WHERE pin=?',retiredHash,me.pin);
            this.sql.exec('DELETE FROM migration_challenges WHERE new_pin=?',me.pin);
            return true;
          });
          return result?reply({pin:oldPin,name:old.name,username:creds.username,token:freshToken}):reply({error:'Kode belum dikirim dari PIN lama, kedaluwarsa, atau sudah digunakan'},409);
        }
        return reply({error:'Invalid migration action'},400);
      }
      if(url.pathname==='/credentials'){
        const existing=this.sql.exec('SELECT username FROM credentials WHERE pin=?',me.pin).toArray()[0];
        if(req.method==='GET')return reply({username:existing?.username||''});
        if(req.method==='POST'){
          if(existing)return reply({error:'Akun sudah mempunyai username'},409);
          if(!validUser(username)||!validPass(password))return reply({error:'Username atau sandi tidak valid'},400);
          const salt=randomHex(16), recovery=randomHex(16).toUpperCase(), passHash=await hashPassword(password,salt), recoveryHash=await digest(recovery);
          const created=this.storage.transactionSync(()=>{if(this.sql.exec('SELECT pin FROM credentials WHERE pin=? OR username=?',me.pin,username).toArray().length)return false;this.sql.exec('INSERT INTO credentials VALUES (?,?,?,?,?)',me.pin,username,salt,passHash,recoveryHash);return true;});
          return created?reply({username,recovery}):reply({error:'Username sudah dipakai atau akun sudah terhubung'},409);
        }
      }
      if(url.pathname==='/avatar'){
        if(req.method==='POST'){
          const media=typeof p.media==='string'?p.media:'';
          if(media.length>500000 || (media && (!/^[A-Za-z0-9+/]+={0,2}$/.test(media)||!media.startsWith('/9j/'))))return reply({error:'Foto profil tidak valid'},400);
          if (this.env.SUPABASE_SERVICE_ROLE_KEY) return reply(await this.chat('avatar-put',me.pin,{media}));
          const updated=Date.now();
          this.sql.exec('INSERT INTO avatars VALUES (?,?,?) ON CONFLICT(pin) DO UPDATE SET media=excluded.media,updated=excluded.updated',me.pin,media,updated);
          return reply({ok:true,updated});
        }
        if(req.method==='GET'){
          const pin=String(url.searchParams.get('pin')||me.pin).toUpperCase();
          if(pin!==me.pin&&!this.sql.exec('SELECT 1 FROM contacts WHERE owner=? AND peer=? UNION ALL SELECT 1 FROM messages WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?) LIMIT 1',me.pin,pin,me.pin,pin,pin,me.pin).toArray().length && !(this.env.SUPABASE_SERVICE_ROLE_KEY && (await this.chat('peers', me.pin)).includes(pin)))return reply({error:'Kontak tidak ditemukan'},404);
          const remote = this.env.SUPABASE_SERVICE_ROLE_KEY ? await this.chat('avatar-get',me.pin,{pin}) : null;
          const row=this.env.SUPABASE_SERVICE_ROLE_KEY ? (remote || {media:'',updated:0}) : (this.sql.exec('SELECT media,updated FROM avatars WHERE pin=?',pin).toArray()[0]||{media:'',updated:0});
          if(url.searchParams.has('since')&&Number(url.searchParams.get('since'))===row.updated)return reply({updated:row.updated,unchanged:true});
          return reply(row);
        }
      }
      if(url.pathname==='/contacts'){
        if(req.method==='GET')return reply({contacts:this.sql.exec('SELECT u.pin,u.name, np.title AS playing FROM contacts c JOIN users u ON u.pin=c.peer LEFT JOIN now_playing np ON np.pin=u.pin AND np.expires>? AND EXISTS(SELECT 1 FROM contacts acl WHERE acl.owner=u.pin AND acl.peer=c.owner) WHERE c.owner=?',Date.now(),me.pin).toArray()});
        if(req.method==='POST'){
          const pins=Array.isArray(p.pins)?p.pins.slice(0,100):[];
          for(const pin of pins)if(typeof pin==='string'&&pin!==me.pin&&/^[0-9A-F]{12}$/.test(pin)&&this.sql.exec('SELECT pin FROM users WHERE pin=?',pin).toArray().length)this.sql.exec('INSERT OR IGNORE INTO contacts VALUES (?,?)',me.pin,pin);
          return reply({ok:true});
        }
      }
      if(url.pathname==='/account'&&req.method==='DELETE'){
        const pin=me.pin;
        if (this.env.SUPABASE_SERVICE_ROLE_KEY) await this.chat('delete-account-chat', pin);
        this.sql.exec('DELETE FROM receipts WHERE message_id IN (SELECT id FROM messages WHERE sender=? OR recipient=?)',pin,pin);
        this.sql.exec('DELETE FROM message_media_chunks WHERE id IN (SELECT id FROM messages WHERE sender=? OR recipient=?)',pin,pin);
        this.sql.exec('DELETE FROM message_media WHERE id IN (SELECT id FROM messages WHERE sender=? OR recipient=?)',pin,pin);
        this.sql.exec('DELETE FROM messages WHERE sender=? OR recipient=?',pin,pin);
        this.sql.exec('DELETE FROM story_chunks WHERE story_id IN (SELECT id FROM stories WHERE author=?)',pin);
        this.sql.exec('DELETE FROM stories WHERE author=?',pin);
        this.sql.exec('DELETE FROM avatars WHERE pin=?',pin);
        this.sql.exec('DELETE FROM now_playing WHERE pin=?',pin);
        this.sql.exec("DELETE FROM calls WHERE caller=? OR callee=?",pin,pin);
        this.sql.exec('DELETE FROM credentials WHERE pin=?',pin);
        this.sql.exec('DELETE FROM contacts WHERE owner=? OR peer=?',pin,pin);
        this.sql.exec('DELETE FROM encryption_keys WHERE pin=?',pin);
        this.sql.exec('DELETE FROM fcm_devices WHERE pin=?',pin);
        this.storage.transactionSync(()=>{
          for(const group of this.sql.exec('SELECT id,owner FROM chat_groups WHERE id IN (SELECT group_id FROM group_members WHERE pin=?)',pin).toArray()){
            const next=this.sql.exec('SELECT pin FROM group_members WHERE group_id=? AND pin<>? ORDER BY pin LIMIT 1',group.id,pin).toArray()[0];
            this.sql.exec('UPDATE chat_groups SET revision=revision+1,owner=?,deleted=CASE WHEN ?=1 THEN 1 ELSE deleted END WHERE id=?',group.owner===pin?(next?.pin||pin):group.owner,next?0:1,group.id);
          }
          this.sql.exec('DELETE FROM group_members WHERE pin=?',pin);
          this.sql.exec('DELETE FROM public_profiles WHERE pin=?',pin);
          this.sql.exec('DELETE FROM users WHERE pin=?',pin);
        });
        return reply({ok:true});
      }
      if(url.pathname==='/contact'&&req.method==='GET'){
        const c=this.sql.exec('SELECT pin,name FROM users WHERE pin=?',String(url.searchParams.get('pin')||'').toUpperCase()).toArray()[0];
        return c?reply(c):reply({error:'PIN not found'},404);
      }
      if(url.pathname==='/message-media'){
        if(req.method==='POST'){
          const to=String(p.to||'').toUpperCase(),mime=String(p.mime||''),media=String(p.media||'');
          if(to===me.pin||!['image/jpeg','image/png','image/webp','video/mp4','e2:image/jpeg','e2:image/png','e2:image/webp','e2:video/mp4'].includes(mime)||!media||media.length>11185000||!/^[A-Za-z0-9+/]+={0,2}$/.test(media))return reply({error:'Media tidak valid atau melebihi 8 MB'},400);
          if(!this.sql.exec('SELECT pin FROM users WHERE pin=?',to).toArray().length)return reply({error:'PIN not found'},404);
          if (this.env.SUPABASE_SERVICE_ROLE_KEY) {
            const item = await this.chat('send', me.pin, {to, mime, media, body: mime.includes('image/') ? '[Foto]' : '[Video]'});
            this.push(to, {kind: 'message', id: String(item.id)});
            return reply(item, 201);
          }
          const item=this.storage.transactionSync(()=>{const m=this.sql.exec('INSERT INTO messages(sender,recipient,body,sent) VALUES (?,?,?,?) RETURNING id,sender,recipient,body,sent',me.pin,to,mime.includes('image/')?'[Foto]':'[Video]',Date.now()).toArray()[0];this.sql.exec('INSERT INTO message_media VALUES (?,?)',m.id,mime);for(let i=0;i<media.length;i+=500000)this.sql.exec('INSERT INTO message_media_chunks VALUES (?,?,?)',m.id,i/500000,media.slice(i,i+500000));return {...m,mime};});this.push(to,{kind:'message',id:String(item.id)});return reply(item,201);
        }
        if(req.method==='GET'){
          const id=Number(url.searchParams.get('id')||0);
          if (this.env.SUPABASE_SERVICE_ROLE_KEY) {
            if (!Number.isSafeInteger(id) || id < 1) return reply({error:'Media tidak ditemukan'},404);
            const media = await this.chat('media', me.pin, {id});
            return media ? reply(media) : reply({error:'Media tidak ditemukan'},404);
          }
          const row=this.sql.exec('SELECT mm.mime FROM message_media mm JOIN messages m ON m.id=mm.id WHERE mm.id=? AND (m.sender=? OR m.recipient=?)',id,me.pin,me.pin).toArray()[0];
          if(!row)return reply({error:'Media tidak ditemukan'},404);
          return reply({mime:row.mime,media:this.sql.exec('SELECT media FROM message_media_chunks WHERE id=? ORDER BY part',id).toArray().map(c=>c.media).join('')});
        }
      }
      if (url.pathname === '/messages/retract' && req.method === 'POST') {
        if (!this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({error:'Penarikan pesan belum aktif'},503);
        if (!Array.isArray(p.ids) || !p.ids.length || p.ids.length > 100 ||
            !p.ids.every(id => Number.isSafeInteger(id) && id > 0) ||
            typeof p.peer !== 'string' || !/^[0-9A-F]{12}$/.test(p.peer))
          return reply({error:'Pilihan pesan tidak valid'},400);
        await this.chat('retract', me.pin, {ids:p.ids, peer:p.peer});
        return reply({ok:true});
      }
      if(url.pathname==='/messages'&&req.method==='POST'){
        const to=String(p.to||'').toUpperCase(),body=typeof p.body==='string'?p.body.trim():'';
        if(!body||body.length>(body.startsWith('E2V1:')?24000:4000)||to===me.pin)return reply({error:'Invalid message'},400);
        if(!this.sql.exec('SELECT pin FROM users WHERE pin=?',to).toArray().length)return reply({error:'PIN not found'},404);
        if (this.env.SUPABASE_SERVICE_ROLE_KEY) {
          const item = await this.chat('send', me.pin, {to, body});
          this.push(to, {kind: body === 'PING!' ? 'ping' : 'message', id: String(item.id)});
          return reply(item, 201);
        }
        const item=this.sql.exec('INSERT INTO messages(sender,recipient,body,sent) VALUES (?,?,?,?) RETURNING id,sender,recipient,body,sent',me.pin,to,body,Date.now()).toArray()[0];this.push(to,{kind:body==='PING!'?'ping':'message',id:String(item.id)});return reply(item,201);
      }
      if(url.pathname==='/messages'&&req.method==='GET'){
        const after=Math.min(Number.MAX_SAFE_INTEGER,Math.max(0,Math.floor(Number(url.searchParams.get('after'))||0)));
        if (this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({messages: await this.chat('list', me.pin, {after})});
        return reply({messages:this.sql.exec('SELECT m.id,m.sender,m.recipient,m.body,m.sent,COALESCE(mm.mime,char()) AS mime FROM messages m LEFT JOIN message_media mm ON mm.id=m.id WHERE m.id>? AND (m.sender=? OR m.recipient=?) ORDER BY m.id LIMIT 100',after,me.pin,me.pin).toArray()});
      }
      // Only the actual recipient may acknowledge receipt or reading.
      if(url.pathname==='/receipts'&&req.method==='POST'){
        if(!Array.isArray(p.ids)||p.ids.length>100||!['delivered','read'].includes(p.kind))return reply({error:'Invalid receipt'},400);
        const now=Date.now();
        if (this.env.SUPABASE_SERVICE_ROLE_KEY) {
          await this.chat('ack', me.pin, {ids: p.ids.filter(id => Number.isSafeInteger(id) && id > 0), kind: p.kind});
          return reply({ok:true});
        }
        for(const id of p.ids){
          if(!Number.isSafeInteger(id)||id<1)continue;
          if(!this.sql.exec('SELECT id FROM messages WHERE id=? AND recipient=?',id,me.pin).toArray().length)continue;
          this.sql.exec('INSERT INTO receipts(message_id,delivered,read_at) VALUES (?,?,?) ON CONFLICT(message_id) DO UPDATE SET read_at=excluded.read_at WHERE receipts.read_at=0 AND excluded.read_at>0',id,now,p.kind==='read'?now:0);
        }
        return reply({ok:true});
      }
      if(url.pathname==='/receipts'&&req.method==='GET'){
        const ids=String(url.searchParams.get('ids')||'').split(',').map(Number).filter(x=>Number.isSafeInteger(x)&&x>0).slice(0,100);
        if (this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({receipts: await this.chat('receipts', me.pin, {ids})});
        const result=[];
        for(const id of ids){const row=this.sql.exec('SELECT r.message_id AS id,r.delivered,r.read_at FROM receipts r JOIN messages m ON m.id=r.message_id WHERE m.id=? AND m.sender=?',id,me.pin).toArray()[0];if(row)result.push(row);}
        return reply({receipts:result});
      }
      // Stories are visible to the author and existing conversation partners only.
      if(url.pathname==='/stories'){
        const cutoff=Date.now()-86400000;
        this.sql.exec('DELETE FROM story_chunks WHERE story_id IN (SELECT id FROM stories WHERE created<=?)',cutoff);
        this.sql.exec('DELETE FROM stories WHERE created<=?',cutoff);
        if(req.method==='POST'){
          const body=typeof p.body==='string'?p.body.trim().slice(0,500):'',mime=String(p.mime||''),media=String(p.media||''),visibility='contacts';
          if(!body&&!media||media.length>11184812||media&&(!['image/jpeg','image/png','image/webp','video/mp4'].includes(mime)||!/^[A-Za-z0-9+/=]+$/.test(media)))return reply({error:'Invalid story or media too large'},400);
          if (this.env.SUPABASE_SERVICE_ROLE_KEY) {
            const existing = await this.chat('story-list',me.pin,{});
            if (existing.filter(item=>item.author===me.pin).length>=5) return reply({error:'Maximum 5 stories per day'},429);
            return reply(await this.chat('story-send',me.pin,{body,mime,media,visibility}),201);
          }
          if(this.sql.exec('SELECT COUNT(*) AS n FROM stories WHERE author=?',me.pin).toArray()[0].n>=5)return reply({error:'Maximum 5 stories per day'},429);
          const item=this.storage.transactionSync(()=>{const item=this.sql.exec('INSERT INTO stories(author,body,mime,media,created,visibility) VALUES (?,?,?,?,?,?) RETURNING id,created',me.pin,body,media?mime:'','',Date.now(),visibility).toArray()[0];for(let i=0;i<media.length;i+=500000)this.sql.exec('INSERT INTO story_chunks VALUES (?,?,?)',item.id,i/500000,media.slice(i,i+500000));return item;});return reply(item,201);
        }
        if(req.method==='GET'){
          const peers = this.env.SUPABASE_SERVICE_ROLE_KEY ? await this.chat('peers', me.pin) : [];
          const visibility='(s.author=? OR s.author IN (SELECT value FROM json_each(?)) OR EXISTS(SELECT 1 FROM messages m WHERE (m.sender=? AND m.recipient=s.author) OR (m.recipient=? AND m.sender=s.author)))';
          const id=Number(url.searchParams.get('id')||0);
          if (this.env.SUPABASE_SERVICE_ROLE_KEY && id) {
            if (!Number.isSafeInteger(id) || id<1) return reply({error:'Story not found'},404);
            const remote=await this.chat('story-media',me.pin,{id});
            return remote?reply(remote):reply({error:'Story not found'},404);
          }
          if(id){const row=this.sql.exec('SELECT s.media,s.mime FROM stories s WHERE s.id=? AND s.created>? AND '+visibility,id,cutoff,me.pin,JSON.stringify(peers),me.pin,me.pin).toArray()[0];if(!row)return reply({error:'Story not found'},404);if(!row.media&&row.mime)row.media=this.sql.exec('SELECT media FROM story_chunks WHERE story_id=? ORDER BY part',id).toArray().map(c=>c.media).join('');return reply(row);}
          if (!this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({stories:this.sql.exec('SELECT s.id,s.author,u.name,s.body,s.mime,s.created,s.visibility FROM stories s JOIN users u ON u.pin=s.author WHERE s.created>? AND '+visibility+' ORDER BY s.created DESC LIMIT 100',cutoff,me.pin,JSON.stringify(peers),me.pin,me.pin).toArray()});
          const remote=await this.chat('story-list',me.pin,{});
          const merged=new Map();
          for(const item of remote){
            const author=this.sql.exec('SELECT name FROM users WHERE pin=?',item.author).toArray()[0];
            if(author)merged.set(item.id,{...item,name:author.name});
          }
          return reply({stories:[...merged.values()].sort((a,b)=>b.created-a.created || b.id-a.id).slice(0,100)});
        }
      }
      if(url.pathname==='/story-comments'){
        if (!this.env.SUPABASE_SERVICE_ROLE_KEY) return reply({error:'Komentar memerlukan penyimpanan Supabase'},503);
        if(req.method==='POST'){
          const storyId=Number(p.story_id||0);
          const body=typeof p.body==='string'?p.body.trim().slice(0,500):'';
          if(!Number.isSafeInteger(storyId)||storyId<1||!body)return reply({error:'Komentar tidak valid'},400);
          const comment=await this.chat('story-comment-send',me.pin,{story_id:storyId,body});
          return reply({comment:{...comment,name:me.name}},201);
        }
        if(req.method==='GET'){
          const storyId=Number(url.searchParams.get('story_id')||0);
          if(!Number.isSafeInteger(storyId)||storyId<1)return reply({error:'Story not found'},404);
          const remote=await this.chat('story-comment-list',me.pin,{story_id:storyId});
          const comments=(Array.isArray(remote)?remote:[]).map(c=>{const author=this.sql.exec('SELECT name FROM users WHERE pin=?',c.author).toArray()[0];return {...c,name:author?author.name:c.author};});
          return reply({comments});
        }
      }
      // WebRTC signaling: offer/answer SDP are shared only between the two PINs.
      if(url.pathname==='/calls'){
        const now=Date.now();
        this.sql.exec("UPDATE calls SET state='ended' WHERE state!='ended' AND ((state='ringing' AND created<?) OR created<?)",now-90000,now-7200000);
        if(req.method==='GET')return reply({calls:this.sql.exec("SELECT c.id,c.caller,c.mode,u.name FROM calls c JOIN users u ON u.pin=c.caller WHERE c.callee=? AND c.state='ringing' ORDER BY c.created DESC LIMIT 5",me.pin).toArray()});
        if(req.method==='POST'){
          const to=String(p.to||'').toUpperCase(),mode=String(p.mode||''),offer=String(p.offer||'');
          if(to===me.pin||!['audio','video'].includes(mode)||!offer.startsWith('v=0')||offer.length>80000)return reply({error:'Invalid call'},400);
          if(!this.sql.exec('SELECT pin FROM users WHERE pin=?',to).toArray().length)return reply({error:'PIN not found'},404);
          if(this.sql.exec("SELECT id FROM calls WHERE state IN ('ringing','accepted') AND (caller IN (?,?) OR callee IN (?,?))",me.pin,to,me.pin,to).toArray().length)return reply({error:'User busy'},409);
          const id=crypto.randomUUID();this.sql.exec("INSERT INTO calls(id,caller,callee,mode,offer,state,created) VALUES (?,?,?,?,?,'ringing',?)",id,me.pin,to,mode,offer,now);this.push(to,{kind:'call',id,mode,created:String(now)});return reply({id},201);
        }
      }
      if(url.pathname==='/call'){
        const id=String(url.searchParams.get('id')||p.id||'');
        const c=this.sql.exec('SELECT * FROM calls WHERE id=? AND (caller=? OR callee=?)',id,me.pin,me.pin).toArray()[0];if(!c)return reply({error:'Call not found'},404);
        if(c.state!=='ended' && (c.created<Date.now()-7200000 || (c.state==='ringing'&&c.created<Date.now()-90000))){this.sql.exec("UPDATE calls SET state='ended' WHERE id=?",id);c.state='ended';}
        if(req.method==='GET')return reply(c);
        if(req.method==='POST'){
          if(p.action==='end'){if(c.state==='ended')return reply({ok:true});this.sql.exec("UPDATE calls SET state='ended' WHERE id=?",id);this.push(c.caller===me.pin?c.callee:c.caller,{kind:'call_end',id});return reply({ok:true});}
          if(p.action==='answer'&&me.pin===c.callee&&c.state==='ringing'&&typeof p.answer==='string'&&p.answer.startsWith('v=0')&&p.answer.length<=80000){this.sql.exec("UPDATE calls SET state='accepted',answer=? WHERE id=?",p.answer,id);return reply({ok:true});}
          return reply({error:'Invalid call state'},409);
        }
      }
      return reply({error:'Not found'},404);
    }catch(error){
      const requestId=req.headers.get('CF-Ray')||crypto.randomUUID();
      const status=error instanceof ApiError?error.status:500;
      const code=error instanceof ApiError?error.code:'WORKER_EXCEPTION';
      console.error('BBMe request failed',{requestId,method:req.method,path:url.pathname,status,code,name:error?.name,message:error?.message,stack:error?.stack});
      return reply({error:error instanceof ApiError?error.message:'Server error',code,requestId},status);
    }
  }
}

