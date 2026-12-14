
const assert=require('node:assert/strict'), fs=require('node:fs'),vm=require('node:vm');
const now=Date.parse("2026-12-27T11:00:00+08:00");
const body=x=>`BEGIN:VCALENDAR\r\n${x}\r\nEND:VCALENDAR`;
const event=(time,status="",extra="",uid="")=>`BEGIN:VEVENT\n${uid?'UID:'+uid+'\n':''}SUMMARY:演示作业\nDTSTART${time}\n${status}\n${extra}\nEND:VEVENT`;
const time=':20261228T000000Z';
const engine=src=>vm.runInNewContext(src+'\n;({readICS,clock,date})');
const test=({readICS,clock,date},daily)=>{
 const read=(...args)=>readICS(body(args.join('\n')),now);
 const e=read(event(time,"","LOCATION:不得保留\nDESCRIPTION:保密\nATTENDEE:PERSON","sample"));
 assert.equal(e.items.length,1);assert.equal(clock(e.items[0].time),'08:00');assert.equal(e.items[0].kind,1);
 assert.equal(e.items[0].ok,false);assert.doesNotMatch(JSON.stringify(e),/保密|不得保留|PERSON|sample/);
 assert.equal(e.items[0].title,daily?'演示作业':undefined);
 assert.equal(read(event(time,'STATUS:CANCELLED')).items.length,0);
 assert.equal(read(event(time,'RRULE:FREQ=DAILY')).items.length,0);
 assert.equal(read(event(';TZID=America/New_York:20261228T000000')).items.length,0);
 assert.equal(read(event(';VALUE=DATE:20261228')).items.length,0);
 assert.equal(read(event(':20261227T100000')).items.length,0);
 assert.equal(read(event(time,'','','abc'),event(time,'STATUS:CANCELLED','','abc')).items.length,0);
 assert.equal(read(event(':20270230T080000')).items.length,0);
 assert.equal(read(event(';TZID=Asia/Shanghai:20261228T080000')).items[0].time,e.items[0].time);
 assert.equal(read(event(time,'BEGIN:VALARM\nTRIGGER:-PT30M\nEND:VALARM')).items.length,1);
 assert.equal(date(read(event(':20261231T163000Z')).items[0].time),'2027-01-01');
 assert.equal(read(event(time).replace('演示作业','期末考\r\n 试')).items[0].kind,2);
 assert.equal(read(event(':20270110T000000')).items.length,daily?1:0);
 assert.throws(()=>readICS("not a calendar",now));assert.throws(()=>readICS("x".repeat(2100000),now));
 if(daily)assert.equal(read('BEGIN:VTODO\nSUMMARY:报告\nDUE:20261227T215900\nEND:VTODO').items.length,1)
}
test(engine(fs.readFileSync("calendar.js","utf8")),false);
if(process.argv[2])test(engine(fs.readFileSync(process.argv[2],"utf8").split("export {")[0]),true);
console.log("PASS: time, duplicates, privacy, filtering, invalid inputs");

