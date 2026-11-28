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
  }
  async fetch(req) {
    const url=new URL(req.url);
    const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'no-store'}});
    const digest=async s=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s))),b=>b.toString(16).padStart(2,'0')).join('');
    try {
      let p={};
      if(req.method==='POST'){
        const raw=await req.text();
        if(raw.length>12000)return reply({error:'Request too large'},413);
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
      return reply({error:'Not found'},404);
    }catch{return reply({error:'Server error'},500)}
  }
}
