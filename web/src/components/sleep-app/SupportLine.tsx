import {useEffect,useState} from "react";
import {getShanghaiDateStr} from "@/lib/sleep-metrics";
import {localClock} from "@/lib/sleep-app/import-review";
import type {AppDdlItem} from "@/lib/sleep-app/types";

type Tip={scene?:string;message?:string;fact?:string;date?:string;title?:string;id?:string;slot?:string;week?:{fact?:string;message?:string;movement?:string}};
const bridge=()=> (window as any).WananNative;
export function useSupport(){
  const read=():Tip=>{try{return JSON.parse(bridge()?.supportHome?.()||'{}')}catch{return {}}};
  const [tip,set]=useState<Tip>(read);
  useEffect(()=>{
    const refresh=()=>set(read());const timer=window.setInterval(refresh,60000);
    window.addEventListener("wanan-records-changed",refresh);document.addEventListener("visibilitychange",refresh);
    return ()=>{window.clearInterval(timer);window.removeEventListener("wanan-records-changed",refresh);document.removeEventListener("visibilitychange",refresh)};
  },[]);
  return tip;
}
export function PlanTime({id,date,initial="",editing=false}:{id:string;date:string;initial?:string;editing?:boolean}){
  const [open,show]=useState(false),[clock,set]=useState(initial),[error,warn]=useState("");
  function save(when:string){
    try{
      const result=bridge().scheduleSupport(id,when,date);
      if(result){warn(result);return}
      show(false);warn("");window.dispatchEvent(new Event("wanan-records-changed"));
    }catch{warn("请稍后重试")}
  }
  return open?<div className="mt-2 flex flex-wrap items-center gap-2 text-xs" data-testid="choose-plan-time">
    <span className="muted w-full">选个开始时间，预留 25 分钟</span>
    <input type="time" aria-label="今天的安排时间" value={clock} className="field w-auto max-w-full" onChange={e=>{set(e.target.value);warn("")}}/>
    <button type="button" className="btn btn-tonal h-8 min-h-0" disabled={!clock} onClick={()=>save(clock)}>确认时间</button>
    <button type="button" className="underline" onClick={()=>save("")}>只排今天</button>
    <button type="button" onClick={()=>show(false)}>取消</button>
    {error&&<p role="alert" className="w-full" style={{color:"var(--red-text)"}}>{error}</p>}
  </div>:<button type="button" className="mt-1 text-xs font-medium underline underline-offset-4" style={{color:"var(--green-text)"}} onClick={()=>{set(initial);show(true)}}>{editing?(initial?'修改时间':'选时间'):'排到今天'}</button>;
}
export function SupportLine({tip,items}:{tip:Tip;items:AppDdlItem[]}){
  const today=getShanghaiDateStr(new Date());
  const planned=items.filter(i=>i.scheduledToday&&!i.completed&&!i.reviewRequired&&!i.sourceMissing&&i.scheduledAt&&i.scheduledForDate===today&&Date.parse(i.scheduledAt)>Date.now()).sort((a,b)=>a.scheduledAt!.localeCompare(b.scheduledAt!))[0];
  const task=items.find(i=>i.id===tip.id&&!i.completed&&!i.reviewRequired&&!i.scheduledToday&&!i.sourceMissing);
  const display=tip.date===today&&(!tip.id||task);
  if(!display&&!planned&&!tip.week)return null;
  return <div className="mt-3 space-y-2 break-words text-sm" data-testid="support-line">
    {planned&&<p><strong className="mr-2 tabular-nums" style={{color:"var(--green-text)"}}>{localClock(planned.scheduledAt).slice(11)}</strong>{planned.title}</p>}
    {display&&<div>
      {tip.fact&&tip.scene!=="night"&&<strong>{tip.fact}　</strong>}
      {task&&<p className="font-semibold"><span className="mr-2 tabular-nums" style={{color:"var(--green-text)"}}>{tip.slot}</span>{task.title}</p>}
      <span className="muted">{tip.message}</span>
      {task&&<div><PlanTime key={task.id} id={task.id} date={today} initial={tip.slot}/></div>}
    </div>}
    {tip.week?.fact&&<div className="border-t pt-2 text-xs" style={{borderColor:"var(--border)"}}><strong>{tip.week.fact}</strong><p className="muted mt-1">{tip.week.message}</p>{tip.week.movement&&<p className="muted mt-1">{tip.week.movement}</p>}</div>}
  </div>
}
