// Experimental BBMe API. HTTPS, not end-to-end encrypted.
export default { async fetch(req, env) {
  if (new URL(req.url).pathname === '/health' && req.method === 'GET') return Response.json({ok:true,service:'BBMe'});
  return env.MESSENGER.get(env.MESSENGER.idFromName('v1')).fetch(req);
}};
export class Messenger {
  constructor(ctx) {
    this.sql=ctx.storage.sql;
    this.sql.exec('CREATE TABLE IF NOT EXISTS users(pin TEXT PRIMARY KEY, name TEXT NOT NULL, token TEXT UNIQUE NOT NULL)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT NOT NULL, recipient TEXT NOT NULL, body TEXT NOT NULL, sent INTEGER NOT NULL)');
    this.sql.exec('CREATE INDEX IF NOT EXISTS recipient_idx ON messages(recipient,id)');
    this.sql.exec('CREATE INDEX IF NOT EXISTS sender_idx ON messages(sender,id)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS receipts(message_id INTEGER PRIMARY KEY, delivered INTEGER NOT NULL, read_at INTEGER NOT NULL DEFAULT 0)');
    this.sql.exec('CREATE TABLE IF NOT EXISTS stories(id INTEGER PRIMARY KEY AUTOINCREMENT, author TEXT NOT NULL, body TEXT NOT NULL, mime TEXT NOT NULL, media TEXT NOT NULL, created INTEGER NOT NULL)');
    this.sql.exec("CREATE TABLE IF NOT EXISTS calls(id TEXT PRIMARY KEY, caller TEXT NOT NULL, callee TEXT NOT NULL, mode TEXT NOT NULL, offer TEXT NOT NULL, answer TEXT NOT NULL DEFAULT '', state TEXT NOT NULL, created INTEGER NOT NULL)");
  }
  async fetch(req) {
    const url=new URL(req.url);
    const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'no-store'}});
    const digest=async s=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s))),b=>b.toString(16).padStart(2,'0')).join('');
    try {
      let p={};
      if(req.method==='POST'){
        const raw=await req.text();
        if(raw.length>(url.pathname==='/stories'?1000000:120000))return reply({error:'Request too large'},413);
        try{p=JSON.parse(raw)}catch{return reply({error:'Invalid JSON'},400)}
        if(!p||typeof p!=='object')return reply({error:'Invalid JSON'},400);
      }
      if(url.pathname==='/register'&&req.method==='POST'){
        const name=String(p.name||'').trim().slice(0,80);
        if(!name)return reply({error:'Name required'},400);
        const token=crypto.randomUUID()+crypto.randomUUID();
        const pin=crypto.randomUUID().replaceAll('-','').slice(0,12).toUpperCase();
        this.sql.exec('INSERT INTO users VALUES (?,?,?)',pin,name,await digest(token));
        return reply({pin,name,token},201);
      }
      const token=req.headers.get('Authorization')?.replace(/^Bearer /,'')||'';
      if(token.length!==72)return reply({error:'Unauthorized'},401);
      const me=this.sql.exec('SELECT pin,name FROM users WHERE token=?',await digest(token)).toArray()[0];
      if(!me)return reply({error:'Unauthorized'},401);
      if(url.pathname==='/account'&&req.method==='DELETE'){
        const pin=me.pin;
        this.sql.exec('DELETE FROM receipts WHERE message_id IN (SELECT id FROM messages WHERE sender=? OR recipient=?)',pin,pin);
        this.sql.exec('DELETE FROM messages WHERE sender=? OR recipient=?',pin,pin);
        this.sql.exec('DELETE FROM stories WHERE author=?',pin);
        this.sql.exec("DELETE FROM calls WHERE caller=? OR callee=?",pin,pin);
        this.sql.exec('DELETE FROM users WHERE pin=?',pin);
        return reply({ok:true});
      }
      if(url.pathname==='/contact'&&req.method==='GET'){
        const c=this.sql.exec('SELECT pin,name FROM users WHERE pin=?',String(url.searchParams.get('pin')||'').toUpperCase()).toArray()[0];
        return c?reply(c):reply({error:'PIN not found'},404);
      }
      if(url.pathname==='/messages'&&req.method==='POST'){
        const to=String(p.to||'').toUpperCase(),body=typeof p.body==='string'?p.body.trim():'';
        if(!body||body.length>4000||to===me.pin)return reply({error:'Invalid message'},400);
        if(!this.sql.exec('SELECT pin FROM users WHERE pin=?',to).toArray().length)return reply({error:'PIN not found'},404);
        return reply(this.sql.exec('INSERT INTO messages(sender,recipient,body,sent) VALUES (?,?,?,?) RETURNING id,sender,recipient,body,sent',me.pin,to,body,Date.now()).toArray()[0],201);
      }
      if(url.pathname==='/messages'&&req.method==='GET'){
        const after=Math.max(0,Math.floor(Number(url.searchParams.get('after'))||0));
        return reply({messages:this.sql.exec('SELECT id,sender,recipient,body,sent FROM messages WHERE id>? AND (sender=? OR recipient=?) ORDER BY id LIMIT 100',after,me.pin,me.pin).toArray()});
      }
      // Only the actual recipient may acknowledge receipt or reading.
      if(url.pathname==='/receipts'&&req.method==='POST'){
        if(!Array.isArray(p.ids)||p.ids.length>100||!['delivered','read'].includes(p.kind))return reply({error:'Invalid receipt'},400);
        const now=Date.now();
        for(const id of p.ids){
          if(!Number.isSafeInteger(id)||id<1)continue;
          if(!this.sql.exec('SELECT id FROM messages WHERE id=? AND recipient=?',id,me.pin).toArray().length)continue;
          this.sql.exec('INSERT INTO receipts(message_id,delivered,read_at) VALUES (?,?,?) ON CONFLICT(message_id) DO UPDATE SET read_at=MAX(read_at,excluded.read_at)',id,now,p.kind==='read'?now:0);
        }
        return reply({ok:true});
      }
      if(url.pathname==='/receipts'&&req.method==='GET'){
        const ids=String(url.searchParams.get('ids')||'').split(',').map(Number).filter(x=>Number.isSafeInteger(x)&&x>0).slice(0,100);
        const result=[];
        for(const id of ids){const row=this.sql.exec('SELECT r.message_id AS id,r.delivered,r.read_at FROM receipts r JOIN messages m ON m.id=r.message_id WHERE m.id=? AND m.sender=?',id,me.pin).toArray()[0];if(row)result.push(row);}
        return reply({receipts:result});
      }
      // Stories are visible to the author and existing conversation partners only.
      if(url.pathname==='/stories'){
        const cutoff=Date.now()-86400000;
        this.sql.exec('DELETE FROM stories WHERE created<=?',cutoff);
        if(req.method==='POST'){
          const body=typeof p.body==='string'?p.body.trim().slice(0,500):'',mime=String(p.mime||''),media=String(p.media||'');
          if(!body&&!media||media.length>900000||media&&(!['image/jpeg','image/png','image/webp','video/mp4'].includes(mime)||!/^[A-Za-z0-9+/=]+$/.test(media)))return reply({error:'Invalid story or media too large'},400);
          if(this.sql.exec('SELECT COUNT(*) AS n FROM stories WHERE author=?',me.pin).toArray()[0].n>=5)return reply({error:'Maximum 5 stories per day'},429);
          const item=this.sql.exec('INSERT INTO stories(author,body,mime,media,created) VALUES (?,?,?,?,?) RETURNING id,created',me.pin,body,media?mime:'',media,Date.now()).toArray()[0];return reply(item,201);
        }
        if(req.method==='GET'){
          const visibility='(s.author=? OR EXISTS(SELECT 1 FROM messages m WHERE (m.sender=? AND m.recipient=s.author) OR (m.recipient=? AND m.sender=s.author)))';
          const id=Number(url.searchParams.get('id')||0);
          if(id){const row=this.sql.exec('SELECT s.media,s.mime FROM stories s WHERE s.id=? AND s.created>? AND '+visibility,id,cutoff,me.pin,me.pin,me.pin).toArray()[0];return row?reply(row):reply({error:'Story not found'},404);}
          return reply({stories:this.sql.exec('SELECT s.id,s.author,u.name,s.body,s.mime,s.created FROM stories s JOIN users u ON u.pin=s.author WHERE s.created>? AND '+visibility+' ORDER BY s.created DESC LIMIT 100',cutoff,me.pin,me.pin,me.pin).toArray()});
        }
      }
      // WebRTC signaling: offer/answer SDP are shared only between the two PINs.
      if(url.pathname==='/calls'){
        const now=Date.now();
        this.sql.exec("UPDATE calls SET state='ended' WHERE (state='ringing' AND created<?) OR created<?",now-90000,now-7200000);
        if(req.method==='GET')return reply({calls:this.sql.exec("SELECT c.id,c.caller,c.mode,u.name FROM calls c JOIN users u ON u.pin=c.caller WHERE c.callee=? AND c.state='ringing' ORDER BY c.created DESC LIMIT 5",me.pin).toArray()});
        if(req.method==='POST'){
          const to=String(p.to||'').toUpperCase(),mode=String(p.mode||''),offer=String(p.offer||'');
          if(to===me.pin||!['audio','video'].includes(mode)||!offer.startsWith('v=0')||offer.length>80000)return reply({error:'Invalid call'},400);
          if(!this.sql.exec('SELECT pin FROM users WHERE pin=?',to).toArray().length)return reply({error:'PIN not found'},404);
          if(this.sql.exec("SELECT id FROM calls WHERE state IN ('ringing','accepted') AND (caller IN (?,?) OR callee IN (?,?))",me.pin,to,me.pin,to).toArray().length)return reply({error:'User busy'},409);
          const id=crypto.randomUUID();this.sql.exec("INSERT INTO calls(id,caller,callee,mode,offer,state,created) VALUES (?,?,?,?,?,'ringing',?)",id,me.pin,to,mode,offer,now);return reply({id},201);
        }
      }
      if(url.pathname==='/call'){
        const id=String(url.searchParams.get('id')||p.id||'');
        const c=this.sql.exec('SELECT * FROM calls WHERE id=? AND (caller=? OR callee=?)',id,me.pin,me.pin).toArray()[0];if(!c)return reply({error:'Call not found'},404);
        if(c.created<Date.now()-7200000 || (c.state==='ringing'&&c.created<Date.now()-90000)){this.sql.exec("UPDATE calls SET state='ended' WHERE id=?",id);c.state='ended';}
        if(req.method==='GET')return reply(c);
        if(req.method==='POST'){
          if(p.action==='end'){this.sql.exec("UPDATE calls SET state='ended' WHERE id=?",id);return reply({ok:true});}
          if(p.action==='answer'&&me.pin===c.callee&&c.state==='ringing'&&typeof p.answer==='string'&&p.answer.startsWith('v=0')&&p.answer.length<=80000){this.sql.exec("UPDATE calls SET state='accepted',answer=? WHERE id=?",p.answer,id);return reply({ok:true});}
          return reply({error:'Invalid call state'},409);
        }
      }
      return reply({error:'Not found'},404);
    }catch{return reply({error:'Server error'},500)}
  }
}
