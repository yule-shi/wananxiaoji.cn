// UTC instants internally, China Standard Time for display. Never keep event text.
const DAY=86400000, CST=8*3600000;
function day(t){return Math.floor((t+CST)/DAY)*DAY-CST}
function date(t){return new Date(t+CST).toISOString().slice(0,10)}
function clock(t){return new Date(t+CST).toISOString().slice(11,16)}
function parseTime(key,value){
  let m=/^(20\d\d)(\d\d)(\d\d)T(\d\d)(\d\d)(?:([0-5]\d))?(Z?)$/i.exec(value);
  if(!m)return NaN;
  let [,year,mo,d,h,min,sec,z]=m;
  let zone=key.match(/;TZID=([^;]+)/i);
  if(zone && (z || !/^"?(Asia\/Shanghai|Asia\/Chongqing|China Standard Time|PRC)"?$/i.test(zone[1])))return NaN;
  let t=Date.parse(year+'-'+mo+'-'+d+'T'+h+':'+min+':'+(sec||'00')+(z?'Z':'+08:00'));
  if(!Number.isFinite(t)||new Date(t+(z?0:CST)).toISOString().slice(0,16)!==year+'-'+mo+'-'+d+'T'+h+':'+min)return NaN;
  return t
}
function readICS(input,now){
  if(input.length>1048576 || input.includes('\0'))throw Error('file');
  const rows=input.replace(/^\uFEFF/,'').replace(/\r\n?/g,'\n').replace(/\n[ \t]/g,'').trim().split('\n');
  if(rows.length>40000 || rows[0].toUpperCase()!=='BEGIN:VCALENDAR'||rows[rows.length-1].toUpperCase()!=='END:VCALENDAR')throw Error('format');
  const seen=new Map(), list=[]; let ev=null,skip=0,expired=0,repeat=0,inner=0;
  for(let line of rows){
    if(line.length>65536)throw Error('line');
    let j=line.indexOf(':');if(j<1)continue;
    let key=line.slice(0,j),field=key.split(';',1)[0].toUpperCase(),value=line.slice(j+1).trim();
    if(field==='BEGIN'&&/^VEVENT$/i.test(value)){
      if(ev)throw Error('bad');
      ev={kind:0};inner=0;continue
    }
    if(!ev)continue;
    if(field==='BEGIN'){inner++;continue}
    if(field==='END'&&inner){inner--;continue}
    if(field==='END'&&/^VEVENT$/i.test(value)){
      const t=ev.time;
      if(ev.uid && seen.has(ev.uid)){
        // Multiple versions or cancellations require a manual check. Don't keep an older copy.
        let old=seen.get(ev.uid); if(old)old.drop=true;
        repeat++;ev=null;continue
      }
      if(ev.uid)seen.set(ev.uid,ev);
      if(ev.bad||!Number.isFinite(t))skip++;
      else if(t<now||t>=day(now)+14*DAY)expired++;
      else list.push(ev);
      ev=null;continue
    }
    if(inner)continue;
    if(field==='UID')ev.uid=value;
    if(field==='RECURRENCE-ID'||field==='RRULE'||field==='RDATE'||field==='EXDATE'||(field==='STATUS'&&/^CANCELLED$/i.test(value)))ev.bad=true;
    if(field==='DTSTART'){if('time' in ev)ev.bad=true;ev.time=parseTime(key,value)}
    if(field==='SUMMARY'){
      if(/取消|已撤销|已作废|cancelled|canceled/i.test(value))ev.bad=true;
      if(/考试|期中考|期末考|\bexam\b/i.test(value))ev.kind=2;
      else if(/预约|预订/.test(value))ev.kind=3;
      else if(/上课|课表/.test(value))ev.kind=4;
      else if(/作业|截止|assignment/i.test(value))ev.kind=1;
    }
  }
  if(ev)throw Error('incomplete');
  const valid=list.filter(x=>!x.drop).sort((a,b)=>a.time-b.time);
  return {items:valid.slice(0,40).map(x=>({time:x.time,kind:x.kind,ok:false})),skip,expired,repeat,more:Math.max(0,valid.length-40)}
}
