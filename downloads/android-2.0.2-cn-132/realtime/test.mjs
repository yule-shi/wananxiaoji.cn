import {DatabaseSync} from "node:sqlite";
import {Room} from "./worker.mjs";
import assert from "node:assert/strict";
import {createServer} from "node:http";
import {randomBytes} from "node:crypto";
const db=new DatabaseSync(":memory:");
const storage={sql:{exec:(s,...args)=>db.prepare(s).all(...args)},transactionSync(fn){
  db.exec("BEGIN");try{let result=fn();db.exec("COMMIT");return result}catch(e){db.exec("ROLLBACK");throw e}
}};
let room=new Room({storage});
const key="0".repeat(64),other="1".repeat(64);
const sample=()=>"v2."+randomBytes(12).toString("base64")+"."+randomBytes(32).toString("base64");
const call=async(since,rows)=>room.fetch(new Request("https://test/v3?since="+since,rows?{method:"PUT",body:JSON.stringify({base:since,rows})}:{}));
assert.equal((await call(0,{[key]:"hello"})).status,400);
assert.equal((await call(0,{[key]:sample()})).status,200);
assert.equal((await call(0,{[other]:sample()})).status,412);
assert.equal((await call(1,{[other]:sample()})).status,200);
room=new Room({storage});
assert.deepEqual(Object.keys((await (await call(1)).json()).rows),[other]);
assert.equal(Object.keys((await (await call(0)).json()).rows).length,2);
db.exec("DELETE FROM messages");
console.log("PASS SQLite revision, conflict, restart, incremental response, rejects plaintext");
if(process.argv.includes("--serve"))createServer(async(req,res)=>{
 let body="";for await(const c of req)body+=c;
 const r=await room.fetch(new Request("https://test"+req.url,{method:req.method,body:body||undefined}));
 const out=await r.text();
 console.log(req.method,r.status,body.length,out.length,Object.keys(JSON.parse(body||out).rows||{}).length);
 res.writeHead(r.status,{"Content-Type":"application/json"});res.end(out)
}).listen(18765,"127.0.0.1");
