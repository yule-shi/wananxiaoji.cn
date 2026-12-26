// One SQLite-backed Durable Object per opaque pair. No decryption keys or plaintext IDs.
const json=(body,status=200)=>Response.json(body,{status,headers:{"Cache-Control":"no-store"}});
export default {
  async fetch(request,env){
    const u=new URL(request.url),room=u.searchParams.get("room");
    if(u.pathname!=="/v3"||!/^[a-f0-9]{32}$/.test(room||""))return json({},404);
    const id=env.ROOMS.idFromName(room);
    return env.ROOMS.get(id).fetch(request);
  }
};
export class Room {
  constructor(ctx){
    this.store=ctx.storage;
    this.sql=ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS messages(k TEXT PRIMARY KEY,rev INTEGER NOT NULL,body TEXT NOT NULL)");
    this.sql.exec("CREATE INDEX IF NOT EXISTS revisions ON messages(rev)");
  }
  rev(){return [...this.sql.exec("SELECT coalesce(max(rev),0) AS n FROM messages")][0].n}
  async fetch(request){
    if(request.method==="GET"){
      const since=Number(new URL(request.url).searchParams.get("since")||0);
      if(!Number.isSafeInteger(since)||since<0)return json({},400);
      const rev=this.rev();
      if(since>rev)return json({rev},409);
      const rows=Object.fromEntries([...this.sql.exec("SELECT k,body FROM messages WHERE rev>?",since)].map(r=>[r.k,r.body]));
      return json({rev,rows});
    }
    if(request.method!=="PUT")return json({},405);
    if(Number(request.headers.get("Content-Length"))>6000000)return json({},413);
    const body=await request.text();
    if(body.length>6000000)return json({},413);
    let doc;
    try{doc=JSON.parse(body)}catch{return json({},400)}
    const entries=Object.entries(doc?.rows||{});
    if(!entries.length||entries.length>5000||!Number.isSafeInteger(doc.base)||
      entries.some(([k,v])=>!/^[a-f0-9]{64}$/.test(k)||typeof v!=="string"||v.length>500000||
        !/^v2\.[A-Za-z0-9+/]{16}\.[A-Za-z0-9+/]{23,}={0,2}$/.test(v)))return json({},400);
    try{
      const rev=this.store.transactionSync(()=>{
        const current=this.rev();
        if(current!==doc.base)return null;
        for(const [k,v] of entries)this.sql.exec("INSERT OR REPLACE INTO messages(k,rev,body) VALUES(?,?,?)",k,current+1,v);
        const stats=[...this.sql.exec("SELECT count(*) AS n,sum(length(body)) AS size FROM messages")][0];
        if(stats.size+stats.n*72>6500000||stats.n>5000)throw Error("room full");
        return current+1;
      });
      return rev===null?json({rev:this.rev()},412):json({rev});
    }catch{return json({},413)}
  }
}
