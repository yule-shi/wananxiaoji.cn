import React,{useEffect,useRef,useState} from "react";
import {ArrowRight,ChevronLeft,ChevronRight,Clock3,Gift,Moon,Sun,SlidersHorizontal,Sunrise,Pencil,Plus,Check,CalendarDays,ArrowUpRight} from "lucide-react";
import {updateSleepAppState,refreshLocalState,getSleepAppState} from "@/native/store";
import {DEFAULT_USER_ID} from "@/native/visitor";
import {displayTodos} from "@/lib/sleep-app/campus-todos";
import {tomorrowEarlyClass} from "@/lib/sleep-app/early-classes";
import {today,stamp,hm,shift,onTime,brief,unlocked,feedback,setPlan} from "./nightRules";
import {DdlTodoView} from "./DdlTodoView";
import {ImportDdlModal} from "./ImportDdlModal";
import {useSupport,PlanTime} from "./SupportLine";
import {pets} from "./pets";
const win=window as any,bridge=()=>win.WananNative;
const presets=[
 [["想多一点自己的时间","听两首歌，再去洗漱"],["躺下就想刷视频","把手机放到书桌充电"],["心情不太好","把心里那句话写下来"],["今天太累了","洗把脸，换上睡衣"]],
 [["怕明天来不及","写下明天接着做的第一步"],["还有东西要交","先把必须交的部分做完"],["总想再改一遍","保存草稿，明早再看"]]
];
function defaults(d:any){
 const old=d.tonightPlan,plans=presets.map(p=>[...p[0]]),mode=old.reasonId==="ddl_rush"?1:0;
 const migrated=!!(d.calendarDays.length||old.actionId?.startsWith("act_")||old.completedAt||d.tonightCapsule||d.ddlItems.length);
 if(migrated&&old.actionLabel)plans[mode]=[d.reasonPresets.find((p:any)=>p.id===old.reasonId)?.label||plans[mode][0],old.actionLabel];
 return {ready:false,mode:migrated?mode:0,plans,large:false,campus:!!(d.campusCoursePatterns?.length||d.campusEvents?.length),watch:d.calendarDays.some((x:any)=>x.xiaomiStart),splash:true,earned:""};
}
function Pet({i=0}:{i?:number}){return <span className="pet180" aria-hidden dangerouslySetInnerHTML={{__html:pets[i]}}/>}
function Choice({items,value,onChange}:{items:string[],value:number,onChange:(i:number)=>void}){
 return <div className="choices180">{items.map((t,i)=><button key={i} aria-pressed={i===value} onClick={()=>onChange(i)}>{t}</button>)}</div>
}
function Time({label,v,onChange}:{label:string,v:string,onChange:(t:string)=>void}){
 return <label className="time180">{label}<span>{v||"— : —"}<input aria-label={label} type="time" value={v} onChange={e=>onChange(e.target.value)}/></span></label>
}
const row=(name:string,fn:()=>void,right="",icon?:React.ReactNode)=><button key={name} className="row180" onClick={fn}>{icon}<span>{name}</span>{right&&<small>{right}</small>}<ChevronRight size={16}/></button>;
const primary=(t:string,fn:()=>void,arrow=false)=><button className="key180" onClick={fn}>{t}{arrow&&<ArrowRight size={19}/>}</button>;
const back=(name:string,fn:()=>void)=><div className="bar180"><button aria-label="返回" onClick={fn}><ChevronLeft/></button><b>{name}</b><i/></div>;
const call=(method:string)=>bridge()?.[method]?.();
function freshScreen(d:any,splash:boolean){
 if(!d.quiet?.ready)return "first";
 if(d.nightPending&&Date.now()-d.nightPending.at<24*3600000)return "rest";
 return splash&&d.quiet.splash&&d.calendarDays.length?"intro":"home"
}
function sleepLabel(d:any){
 if(d.screenResult===1)return "用屏不超过 5 分钟";
 if(d.screenResult===0)return "用屏超过 5 分钟";
 if(d.screenResult===-1&&d.startedAt)return "用屏时长未知";
 return "";
}
export function SleepAppShell({initialState,initialShowSplash}:any){
 const [d,set]=useState<any>(initialState),[page,go]=useState(()=>freshScreen(d,initialShowSplash));
 const [date,setDate]=useState(today()),[focus,setFocus]=useState(today()),[message,tell]=useState(""),[imports,openImport]=useState(false);
 const [source,returnTo]=useState("home"),[sheet,displaySheet]=useState(false);
 const [mode,select]=useState(defaults(d).mode),[large,enlarge]=useState(false),[awake,peek]=useState(false);
 const [permission,allowed]=useState(()=>!!call("usageGranted"));
 const [time,clock]=useState(()=>Date.now()),[startedWake,waking]=useState(0);
 const [saved,setSaved]=useState(false);
 const busy=useRef(false),tip=useSupport();
 const q=d.quiet||defaults(d),profile=d.profile,plan=d.tonightPlan,items=displayTodos(d);
 const days=d.calendarDays,record=days.find((v:any)=>v.date===date);
 const current=d.nightPending,earned=q.earned||unlocked(days);
 const night=page==="rest"||(page!=="morning"&&profile.theme==="night");
 const todo=page==="ddl",splash=page==="intro",agenda=page==="cal"||splash;
 const main=page==="home"||todo||page==="cal";
 const early=q.campus?tomorrowEarlyClass(d):undefined;
 const gift=d.tonightCapsule?.label||"",ready=q.ready;
 const save=async (edit:(draft:any)=>void,after?:string)=>{
  if(busy.current)return false; busy.current=true;
  try{
   refreshLocalState();
   const next=await updateSleepAppState(DEFAULT_USER_ID,(draft:any)=>{
    if(!draft.quiet)draft.quiet=defaults(draft);
    edit(draft);
    if(!draft.quiet.earned)draft.quiet.earned=unlocked(draft.calendarDays);
    return draft;
   });
   set(next);setDate(today());if(after)go(after);return true
  }catch(e){tell(e instanceof Error?e.message:"暂未保存，请重试");return false}finally{busy.current=false}
 };
 const refresh=async()=>{allowed(!!call("usageGranted"));setDate(today());clock(Date.now());if(busy.current)return;
  try{refreshLocalState();set(await getSleepAppState(DEFAULT_USER_ID))}catch{tell("记录刚有更新，请重试")}
 };
 const open=(p:string)=>{if(p==="cal")setFocus(today());go(p)};
 const close=()=>{
  if(imports){openImport(false);return true}
  if(sheet){displaySheet(false);return true}
  if(page==="home"||page==="first")return false;
  go(page==="setup"?"first":page==="morning"&&current?"rest":page==="urgent"?"work":["times","permission","profile","links","gift","edit","history"].includes(page)?source:"home");return true;
 };
 useEffect(()=>{win.QuietBack=close;return()=>{delete win.QuietBack}});
 useEffect(()=>{
  const handle=()=>{const p=call("takeOpenPage");if(p==="ddl"||p==="campus")go("ddl");else if(p==="tonight")go("home");void refresh()};
  win.WananOpenPage=handle;handle();
  document.addEventListener("visibilitychange",refresh);window.addEventListener("wanan-records-changed",refresh);
  const timer=setInterval(()=>{clock(Date.now());if(today()!==date)void refresh()},30000);
  return()=>{delete win.WananOpenPage;document.removeEventListener("visibilitychange",refresh);window.removeEventListener("wanan-records-changed",refresh);clearInterval(timer)}
 },[date]);
 useEffect(()=>{if(splash){const t=setTimeout(()=>go("home"),5000);return()=>clearTimeout(t)}},[splash]);
 useEffect(()=>{if(message){const t=setTimeout(()=>tell(""),3600);return()=>clearTimeout(t)}},[message]);
 useEffect(()=>{bridge()?.nightBars?.(night);document.documentElement.dataset.theme=night?"night":"warm";window.scrollTo(0,0)},[night,page]);
 useEffect(()=>{if(!awake)return;const t=setTimeout(()=>peek(false),1600);return()=>clearTimeout(t)},[awake]);
 const sub=(p:string)=>{returnTo(page);go(p)};
 const openMorning=()=>{waking(Date.now());setDate(today());go("morning")};
 const changeMode=(m:number)=>save(x=>setPlan(x,m,...x.quiet.plans[m] as [string,string]));
 const mark=()=>save(x=>{
  const at=Date.now(),label=x.tonightPlan.actionLabel;
  x.nightPending={at,monitor:!!call("usageGranted"),gift:x.tonightCapsule?.label||"",target:x.profile.targetBedtime,action:label,reason:x.tonightPlan.reasonId,id:x.tonightPlan.actionId};
  Object.assign(x.tonightPlan,{completed:false,completedAt:null,updatedAt:new Date().toISOString()});
 },"rest");
 const dayPlan=q.plans[q.mode];
 const post=async (route:string,body:any)=>{
  try{const r=await fetch("/api/sleep-app/"+route,{method:"POST",headers:{"Content-Type":"application/json",...(body.token?{"x-canvas-token":body.token}:{})},body:JSON.stringify({...body,token:undefined})});
  const result=await r.json();if(!r.ok||result.ok===false)throw Error(result.error||"请重试");if(result.state)set(result.state);return result}
  catch(e){const error=e instanceof Error?e.message:"操作未完成";tell(error);return {ok:false,error}}
 };
 const mutate=async(payload:any)=>{
  const native=bridge();
  const campusItem=payload.id&&items.find(i=>i.id===payload.id)?.campusItem;
  if(campusItem||payload.action==="clear_completed"&&native?.changeCampusItem){
   if(native?.changeCampusItem?.(payload.id||"*",payload.action)!==true){tell("暂未保存");return}
   if(campusItem){await refresh();return}
  }
  await post("ddl",payload)
 };
 const review=async(id:string,details:any)=>{
  const error=bridge()?.reviewImportedItem?.(id,JSON.stringify(details));
  if(error!==""&&error!=null)return {ok:false,error:String(error)};await refresh();return {ok:true}
 };
 const addStep=async(text:string,urgent:boolean)=>{
  const dt=urgent?date:shift(date,1);
  const result=await post("ddl",{action:"add",title:text,dueAt:new Date(stamp(dt,"23:59")).toISOString(),courseOrGroup:"收尾"});
  if(result.ok){setSaved(true);go(urgent?"ddl":"action")}
 };
 const task=items.filter(i=>!i.completed&&!i.reviewRequired&&i.dueAt&&Date.parse(i.dueAt)>=time&&Date.parse(i.dueAt)<time+86400000).sort((a,b)=>Date.parse(a.dueAt)-Date.parse(b.dueAt))[0];
 const prior=current&&time-current.at<24*3600000;
 const hasWatch=q.watch&&record?.xiaomiStart;
 const openLinks=()=>{returnTo("settings");go("links")};
 const pages=()=>{
  if(page==="first")return <div className="stack start180">
   <div className="head180"><b>晚安小记</b><button className="soft" onClick={()=>enlarge(!large)}>{large?"标准字号":"大字"}</button></div>
   <div className="hero180"><Pet i={3}/><h1>今晚，想怎么收尾？</h1></div>
   {["给自己留点时间","放下没做完的事"].map((t,i)=><button className="path180" key={i} onClick={()=>{select(i);go("setup")}}><span>{t}<small>{q.plans[i][1]}</small></span><ArrowRight size={21}/></button>)}
   <button className="soft" onClick={()=>{select(q.mode);go("setup")}}>先设置作息</button></div>;
  if(["setup","times","profile"].includes(page))return <Preferences {...{page,q,profile,mode,large,close,save,permission}}/>;
  if(page==="home")return <>
    <div className="head180"><b>晚安小记</b><div><button aria-label="切换明暗" onClick={()=>save(x=>{x.profile.theme=night?"warm":"night"})}>{night?<Sun/>:<Moon/>}</button><button aria-label="设置" onClick={()=>go("settings")}><SlidersHorizontal/></button></div></div>
    <div className="hero180">
     <button aria-label="小刺猬" onClick={()=>peek(true)}><Pet i={awake?2:earned?1:0}/></button>
     <h1>{q.mode?"没做完，难免挂心":"这一会儿，留给自己"}</h1>
     <div className="mood180">{["想歇一会儿","事没做完"].map((t,i)=><button key={i} aria-pressed={q.mode===i} onClick={()=>changeMode(i)}>{t}</button>)}</div>
    </div>
    {early?<button className="hint180" onClick={()=>call("openCampusConnections")}>明早 8:00 有课 · {early.title}</button>:tip.message?<button className="hint180" onClick={()=>go("support")}>{tip.message}</button>:task?<button className="hint180" onClick={()=>go("ddl")}>{task.title} · {hm(Date.parse(task.dueAt))} 到期</button>:null}
    <div className="action180"><button className="plan180" onClick={()=>sub("edit")}><span><small>{dayPlan[0]}</small><b>{plan.actionLabel}</b></span><em><Pencil size={15}/>编辑</em></button>
    {primary(prior?"继续休息":q.mode?"安排剩下的事":"开始收尾",()=>{setSaved(false);go(prior?"rest":q.mode?"work":"action")},true)}</div>
    <section className="rows180">
    {row("收尾时间",()=>sub("times"),profile.windDownTime,<Clock3/>)}
    {row("给明天留个小礼物",()=>sub("gift"),gift?"已留好":"",<Gift/>)}
    {row(record?.morningSaved?"今早的记录":"记昨晚",openMorning,hasWatch?"小米 · "+record.wakeTime:record?.wakeTime||"",<Sunrise/>)}
    {q.watch&&row("小米运动健康",()=>call("openXiaomi"),hasWatch?"已同步":"",<ArrowUpRight/>)}
    </section></>;
  if(page==="settings")return <div className="stack settings180">
    {back("设置",close)}
    <section>{row("作息与提醒时间",()=>sub("times"),profile.windDownTime)}{row("收尾核对",()=>sub("permission"),permission?"已授权":"去授权")}{row("通知与提醒",()=>call("openNotifications"))}</section>
    <section>{row("使用偏好",()=>sub("profile"))}{row("数据来源",openLinks)}{row("日程小部件",()=>call("addAgendaWidget"))}{row("云端同步与换机",()=>call("openCloud"))}{row("主动建议",()=>call("openSupport"))}</section>
    <section>{row("使用条款与隐私",()=>call("openPrivacy"))}{row("检查更新",()=>call("checkVersion"),"1.8.1")}</section>
    </div>;
  if(page==="links")return <div className="stack settings180">{back("数据来源",close)}
     <section>{row("小米运动健康",()=>call("openXiaomi"))}{row("长期健康记录",()=>call("openHealthArchive"))}</section>
     <section>{row("Canvas、日历与笔记",()=>call("openTodoSources"))}{row("交大校园与学习通",()=>call("openCampusConnections"))}</section></div>;
  if(page==="permission")return <div className="stack">{back("收尾核对",close)}<div className="hero180"><Pet i={3}/><h1>放下手机的那一刻</h1></div>
    <div className="quiettext"><p>从收尾到起床，累计解锁亮屏超过 5 分钟，这晚就记为一次尝试。</p><p>可选「使用情况访问权限」。只在本机核对屏幕状态，不保存应用清单。没有数据就留空。</p></div>
    {primary(permission?"管理使用权限":"去系统授权",()=>call("usageSettings"))}</div>;
  if(page==="edit"||page==="gift")return <Editor {...{page,q,d,save,close,gift}}/>;
  if(page==="support")return <div className="stack">{back("今天",close)}<div className="hero180"><Pet i={2}/><h2>{tip.message}</h2></div>{tip.fact&&<p>{tip.fact}</p>}{tip.id&&<><b>{tip.title}</b><PlanTime id={tip.id} date={date}/></>}{tip.week?.message&&<p>{tip.week.message}</p>}{primary("知道了",close)}</div>;
  if(page==="work"||page==="urgent")return <Work urgent={page==="urgent"} {...{close,go,addStep}}/>;
  if(page==="action")return <div className="stack center180">{back("今晚",close)}<div className="hero180"><Pet i={3}/><h1>{saved?"下一步已经记下了":plan.actionLabel}</h1><p>{saved?"明天接着做":"做完，就把手机放下"}</p></div>
    {!permission&&<button className="soft" onClick={()=>sub("permission")}>开启用屏核对</button>}
    {primary("记下收尾时间",mark)}</div>;
  if(page==="rest")return <div className="stack center180">
    <div className="hero180 resting"><Pet i={earned?1:0}/><small>{hm(current?.at||time)} 开始收尾</small><h1>晚安，明早见</h1>{current?.gift&&<p>明早还有一份小礼物</p>}</div>
    {primary("我起床了",openMorning)}</div>;
  if(page==="morning")return <Morning {...{record,current,date,startedWake,permission,d,save,close,tell,setFocus}}/>;
  if(agenda)return <Calendar {...{d,focus,setFocus,splash,earned,openMorning,go}}/>;
  return <div className="todo180">
    <DdlTodoView theme={profile.theme} ddlItems={items} deleteOnComplete={profile.ddlDeleteOnComplete}
      onToggleDeleteOnComplete={async v=>{await save(x=>{x.profile.ddlDeleteOnComplete=v})}}
      onAddDdl={p=>mutate({action:"add",...p})} onToggleDdl={id=>mutate({action:"toggle",id})}
      onDeleteDdl={id=>mutate({action:"delete",id})} onClearCompleted={()=>mutate({action:"clear_completed"})}
      onScheduleToday={id=>mutate({action:"schedule_today",id})} onReviewImported={review}
      onSetDue={(id,dueAt)=>mutate({action:"set_due",id,dueAt})} onOpenImport={()=>displaySheet(true)}/>
    {sheet&&<div className="veil180" onClick={()=>displaySheet(false)}><div className="tray180" onClick={e=>e.stopPropagation()}>{row("Canvas、日历与笔记",()=>{displaySheet(false);call("openTodoSources")})}{q.campus&&row("交大校园与学习通",()=>{displaySheet(false);call("openCampusConnections")})}{row("文件或粘贴导入",()=>{displaySheet(false);openImport(true)})}{row("添加桌面小部件",()=>{displaySheet(false);call("addAgendaWidget")})}</div></div>}
    <ImportDdlModal open={imports} theme={profile.theme} onClose={()=>openImport(false)} onImport={async p=>{const r=await post("ddl/import",p);return {ok:!!r.ok,message:r.message,error:r.error}}}/>
    </div>
 };
 return <div data-testid="sleep-app-shell" className={"quiet180 "+((ready?q.large:large)?"large180 ":"")+(main?"withnav ":"")+"v-"+page} data-theme={night?"night":"warm"}>
  <div className="body180" key={page}>{pages()}</div>
  {main&&<nav aria-label="页面导航" data-testid="nav-scheme-dots" className="nav180">{["home","cal","ddl"].map((p,i)=><button key={p} aria-current={p===page?"page":undefined} onClick={()=>open(p)}><i/>{["今晚","日历","待办"][i]}</button>)}</nav>}
  {message&&<div className="toast180" role="alert">{message}</div>}
 </div>
}

function Preferences({page,q,profile,mode,large,save,close,permission}:any){
 const setup=page==="setup",pref=page==="profile";
 const [a,A]=useState(profile.windDownTime||"23:00"),[b,B]=useState(profile.targetBedtime||"23:30"),[c,C]=useState(profile.wakeTimeTarget||"06:30");
 const [w,W]=useState(q.watch),[s,S]=useState(q.campus),[l,L]=useState(setup?large:q.large),[k,K]=useState(q.splash);
 const toggle=(t:string,v:boolean,set:any)=><button role="switch" aria-checked={v} className="switch180" onClick={()=>set(!v)}>{t}<i/></button>;
 const done=async()=>{
  const ok=await save((x:any)=>{
   Object.assign(x.quiet,{ready:true,watch:w,campus:s,large:l,splash:k});
   Object.assign(x.profile,{wakeTimeTarget:c||"06:30",windDownTime:a||"23:00",targetBedtime:b||"23:30",navScheme:"dots",wearableBrand:w?"xiaomi_band":"phone_wakeup"});
   if(setup)setPlan(x,mode,...x.quiet.plans[mode] as [string,string])
  },setup?"home":undefined);
  if(ok&&!setup)close()
 };
 return <div className="stack">{back(setup?"初次设置":pref?"使用偏好":"作息时间",close)}
 {setup&&<div className="hero180 compact"><Pet i={2}/><h1>按你的节奏来</h1></div>}
 <div className="fields180">
 {!pref&&<><div className="twins180"><Time label="开始收尾" v={a} onChange={A}/><Time label="想几点睡" v={b} onChange={B}/></div>
 {!setup&&<Time label="计划起床" v={c} onChange={C}/>}</>}
 {(pref||setup)&&<section>{toggle("使用小米运动健康",w,W)}{toggle("显示交大校园入口",s,S)}
 {pref&&<>{toggle("大字模式",l,L)}{toggle("每日首次打开显示日历",k,K)}</>}</section>}
 {!pref&&!setup&&row("通知与提醒",()=>call("openNotifications"))}
 </div>
 <div className="push180"/>{setup&&!permission&&<button className="soft" onClick={()=>call("usageSettings")}>允许用屏核对 · 可选</button>}
 {primary(setup?"进入今晚":"保存",done)}</div>
}
function Editor({page,q,d,save,close,gift}:any){
 const present=page==="gift",m=q.mode;
 const [r,R]=useState(q.plans[m][0]),[a,A]=useState(present?gift:q.plans[m][1]);
 const done=async()=>{
  if(!present&&(!r.trim()||!a.trim()))return;
  if(await save((x:any)=>{
   if(present)x.tonightCapsule=a.trim()?{date:today(),capsuleId:"custom",label:a.trim(),shortTag:brief(a.trim()),savedAt:new Date().toISOString(),unsealedAt:null}:null;
   else {
    const history=x.quiet.history||[];
    x.quiet.history=[[r.trim(),a.trim()],...history.filter((v:any)=>v[1]!==a.trim())].slice(0,30);
    setPlan(x,m,r.trim(),a.trim());
   }
  }))close()
 };
 const previous=[...(q.history||[]),...d.reasonPresets.flatMap((p:any)=>p.actions.filter((a:any)=>p.id.startsWith("own_")||a.id==="act_custom"||a.id.length>32).map((a:any)=>[p.label,a.label]))];
 const choices=present?[["","早餐时听一首喜欢的歌"],["","买一杯热豆浆"],["","绕远一点，去看看树"]]:[...presets[m],...previous.filter((e:any,n:number)=>previous.findIndex((v:any)=>v[1]===e[1])===n&&!presets[m].some(v=>v[1]===e[1]))];
 return <div className="stack">{back(present?"给明天留个小礼物":"编辑今晚",close)}
 <div className="fields180">
 {!present&&<label>可能遇到的阻碍<input maxLength={40} value={r} onChange={e=>R(e.target.value)}/></label>}
 <label>{present?"明早想做什么？":"我的小动作"}<input placeholder={present?"写一件期待的小事":"写下一个小动作"} value={a} maxLength={60} onChange={e=>A(e.target.value)}/></label>
 <section>{choices.map(([x,y]:string[])=><button key={y} className="row180" onClick={()=>{if(!present)R(x);A(y)}}><span>{y}</span>{a===y&&<Check size={18}/>}</button>)}</section>
 </div><div className="push180"/><button className="key180" disabled={!a.trim()&&(!present||!gift)||!present&&!r.trim()} onClick={done}>{present&&!a.trim()&&gift?"移除礼物":"保存"}</button></div>
}
function Work({urgent,close,go,addStep}:any){
 const [t,T]=useState(""),[lock,L]=useState(false);
 return <div className="stack center180">{back("收尾",close)}
 <div className="hero180"><Pet i={3}/><h1>{urgent?"今晚只做哪一步？":"明天从哪儿接着做？"}</h1></div>
 <input aria-label="下一步" placeholder={urgent?"例如，把草稿交上去":"例如，从第 3 题接着写"} maxLength={96} value={t} onChange={e=>T(e.target.value)}/>
 <button className="soft" onClick={()=>go(urgent?"work":"urgent")}>{urgent?"可以留到明天":"有件事今晚必须做"}</button>
 {t.trim()?<button className="key180" disabled={lock} onClick={async()=>{L(true);await addStep(t.trim(),urgent);L(false)}}>{urgent?"加入今天的待办":"放进明天的待办"}</button>:primary("直接收尾",()=>go("action"))}</div>
}

function Morning({record,current,date,startedWake,d,save,close,tell,setFocus}:any){
 const now=startedWake||Date.now(),pending=current&&now>=current.at&&now-current.at<=86400000?current:null;
 const gift=pending?.gift||record?.gift||(d.pendingMorningCapsule?.date===shift(date,-1)?d.pendingMorningCapsule.label:"");
 const [bed,B]=useState(record?.bedtime||""),[wake,W]=useState(record?.wakeTime||hm(now));
 const energies=["groggy","okay","fresh"];
 const [energy,E]=useState(energies.indexOf(record?.morningEnergy||d.morningFeels?.[date]));
 const done=async()=>{
  if(date!==today()){tell("已经跨天，请重新打开晨起记录");return}
  if(!wake||stamp(date,wake)>Date.now()){tell("请核对起床时间");return}
  if(bed&&bed>=wake&&bed<"12:00"&&wake<"12:00"){tell("请核对入睡和起床时间");return}
  const end=record?.xiaomiEnd&&wake===hm(record.xiaomiEnd*1000)?record.xiaomiEnd*1000:wake===hm(now)?now:stamp(date,wake);
  if(pending&&end<=pending.at){tell("起床时间应晚于收尾");return}
  let verdict=record?.screenResult??-1;
  if(pending){
    verdict=-1;
    try{if(pending.monitor&&call("usageGranted")){const v=bridge().winddownResult(pending.at,end);if(v===1||v===0)verdict=v}}catch{}
  }
  const ok=await save((x:any)=>{
    if(pending&&x.nightPending?.at!==pending.at)throw Error("收尾记录已更新，请重新打开");
    const old=x.calendarDays.find((r:any)=>r.date===date);
    const target=pending?.target||old?.target||x.profile.targetBedtime;
    const label=pending?.action||old?.actionLabel||"";
    const day={...old,date,target,bedtime:bed,wakeTime:wake,manualClock:!!(old?.manualClock||old?.xiaomiStart&&(bed!==old.bedtime||wake!==old.wakeTime)),
      isEarlySleep:onTime(bed,target),startedAt:pending?.at||old?.startedAt,screenResult:verdict,
      actionCompleted:pending?verdict===1:!!old?.actionCompleted,actionShortTag:brief(label),actionLabel:label,
      actionId:pending?.id||old?.actionId||"",reasonId:pending?.reason||old?.reasonId||"busy_phone",
      sleepQuality:old?.sleepQuality||"suboptimal",wearableSource:old?.wearableSource||"phone_wakeup",
      morningEnergy:energies[energy],morningSaved:true,gift};
    day.statusNote=feedback(day);
    x.calendarDays=[...x.calendarDays.filter((r:any)=>r.date!==date),day].sort((a,b)=>a.date.localeCompare(b.date));
    x.latestWakeEvent={...x.latestWakeEvent,date,bedtime:bed,wakeTime:wake,isEarlySleep:day.isEarlySleep,sleepQuality:day.sleepQuality,wearableSource:day.wearableSource,
     sourceDeviceLabel:day.xiaomiStart?"小米运动健康":"晨起记录",yesterdayActionLabel:label,yesterdayActionCompleted:day.actionCompleted,
     headline:day.statusNote,supportingCopy:"今天也按自己的节奏来",achievementTag:day.actionCompleted?"做到了":"已记录",morningEnergy:day.morningEnergy};
    if(day.morningEnergy)x.morningFeels={...x.morningFeels,[date]:day.morningEnergy};
    if(pending&&x.tonightCapsule?.label===gift)x.tonightCapsule=null;
    if(gift&&x.pendingMorningCapsule?.label===gift)x.pendingMorningCapsule=null;
    if(current&&current.at===x.nightPending?.at)delete x.nightPending;
  },"cal");
  if(ok)setFocus(date)
 };
 return <div className="stack morning180">{back("早安",close)}
 <div className="hero180 compact"><Pet i={2}/>{gift&&<strong><Gift size={17}/>今天的小礼物</strong>}<h1>{gift||"昨晚睡得怎么样？"}</h1></div>
 <div className="twins180"><Time label="大概几点睡着" v={bed} onChange={B}/><Time label="几点起床" v={wake} onChange={W}/></div>
 <div className="feel180">现在感觉怎么样？<Choice items={["昏昏沉沉","一般","精神不错"]} value={energy} onChange={E}/></div>
 <div className="push180"/>{primary("保存晨起记录",done)}</div>
}
function Calendar({d,focus,setFocus,splash,earned,openMorning,go}:any){
 const [y,m]=focus.split("-").map(Number),num=new Date(Date.UTC(y,m,0)).getUTCDate(),prefix=focus.slice(0,8);
 const start=(new Date(Date.UTC(y,m-1,1)).getUTCDay()+6)%7;
 const days=new Map<string,any>(d.calendarDays.map((day:any)=>[day.date,day]));
 const record=days.get(focus),isToday=focus===today();
 const month=(delta:number)=>{const v=new Date(Date.UTC(y,m-1+delta,1)).toISOString().slice(0,10);setFocus(v.slice(0,7)===today().slice(0,7)?today():v)};
 return <div className="stack cal180"><div className="head180"><b>睡眠日历</b>
 {splash?<button className="soft" onClick={()=>go("home")}>跳过</button>:<button className="soft" onClick={()=>setFocus(today())}>今天</button>}</div>
 <div className="month180"><button aria-label="上个月" onClick={()=>month(-1)}><ChevronLeft/></button><b>{y} 年 {m} 月</b><button aria-label="下个月" onClick={()=>month(1)}><ChevronRight/></button></div>
 <div className="grid180">{Array.from("一二三四五六日").map(t=><small key={t}>{t}</small>)}
 {Array.from({length:start},(_,i)=><i key={i}/>)}
 {Array.from({length:num},(_,i)=>{
   const date=prefix+String(i+1).padStart(2,"0"),r=days.get(date);
   return <button key={date} aria-label={date} aria-pressed={date===focus} onClick={()=>setFocus(date)} className={r?.bedtime?r.isEarlySleep?"early180":"late180":r?"logged180":""}>
    <span>{i+1}{r?.actionCompleted&&<Check size={11}/>}</span><em>{r?.actionShortTag?.slice(0,3)}</em></button>
 })}</div>
 <div className="legend180"><i className="early180"/>按时<i className="late180"/>晚一些<Check size={14}/>收尾完成</div>
 {record?<div className="detail180"><small>{m} 月 {+focus.slice(-2)} 日醒来 · {record.bedtime||"—"} → {record.wakeTime||"—"}</small>
 <h2>{feedback(record)}</h2>{record.actionShortTag&&<p>{record.actionLabel}</p>}
 <small>{[sleepLabel(record),({fresh:"精神不错",okay:"一般",groggy:"昏昏沉沉"} as any)[record.morningEnergy]].filter(Boolean).join(" · ")}</small></div>:
 <div className="detail180"><small>{m} 月 {+focus.slice(-2)} 日</small><h2>{focus>today()?"这一天还没到":"还没有记录"}</h2></div>}
 {isToday&&!splash&&row(record?.morningSaved?"编辑晨起记录":"记昨晚",openMorning,"",<Sunrise/>)}</div>
}
