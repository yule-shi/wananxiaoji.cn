import {useState} from 'react';
import {Info} from 'lucide-react';
import type {AppDdlItem,ReviewDetails} from '@/lib/sleep-app/types';
import {localClock,ranged,examWeekEnabled,sourceReadNote} from '@/lib/sleep-app/import-review';
export function ImportedReviewEditor({item,onSave,onClose}:{item:AppDdlItem;onSave:(id:string,details:ReviewDetails)=>Promise<{ok:boolean;error?:string}>;onClose:()=>void}){
 const [title,setTitle]=useState(item.title||''),[location,setLocation]=useState(item.location||''),[start,setStart]=useState(localClock(ranged(item)?item.startsAt:item.dueAt)),[end,setEnd]=useState(localClock(item.endsAt)),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const input='field mt-1 block';
 const note=[sourceReadNote(item),'时间按北京时间填写',item.kind==='exam'?(examWeekEnabled()?'核对后按开始时间提前一周提醒，需允许系统通知':'考试一周提醒已关闭'):''].filter(Boolean).join('；');
 const save=async()=>{
  if(!title.trim()||!start||(ranged(item)&&!end)){setError('请填写名称和完整时间');return;}
  const a=Date.parse(start+':00+08:00'),z=Date.parse(end+':00+08:00');
  if(!Number.isFinite(a)||ranged(item)&&(!Number.isFinite(z)||z<=a)){setError('结束时间需要晚于开始时间');return;}
  setBusy(true);setError('');
  try{const result=await onSave(item.id,{title:title.trim(),location,reviewSource:item.reviewSource||'',...(ranged(item)?{startsAt:new Date(a).toISOString(),endsAt:new Date(z).toISOString()}:{dueAt:new Date(a).toISOString()})});if(result.ok)onClose();else setError(result.error||'这次没有保存，请重试');}catch{setError('这次没有保存，请重试');}finally{setBusy(false);}
 };
 return <div className="card-sub anim-rise mt-3 space-y-2 p-3" data-testid={'review-editor-'+item.id}>
  {note&&<p className="muted flex items-start gap-1.5 text-xs"><Info className="mt-0.5 h-3.5 w-3.5 shrink-0 opacity-70"/><span className="min-w-0">{note}</span></p>}
  <label className="block text-xs">事项名称<input aria-label="事项名称" maxLength={200} value={title} onChange={e=>setTitle(e.target.value)} className={input}/></label>
  <label className="block text-xs">{ranged(item)?item.kind==='exam'?'考试开始':'预约开始':'作业截止'}<input aria-label={ranged(item)?'开始时间':'截止时间'} type="datetime-local" value={start} onChange={e=>setStart(e.target.value)} className={input}/></label>
  {ranged(item)&&<label className="block text-xs">{item.kind==='exam'?'考试结束':'预约结束'}<input aria-label="结束时间" type="datetime-local" value={end} onChange={e=>setEnd(e.target.value)} className={input}/></label>}
  {ranged(item)&&<label className="block text-xs">地点（可选）<input aria-label="地点" maxLength={200} value={location} onChange={e=>setLocation(e.target.value)} className={input}/></label>}
  {error&&<p role="alert" className="text-xs" style={{color:'var(--red-text)'}}>{error}</p>}
  <div className="flex flex-wrap gap-2 text-xs">
   <button type="button" disabled={busy} onClick={save} className="btn btn-tonal h-8 min-h-0">{busy?'正在保存…':'已核对，保存'}</button>
   <button type="button" disabled={busy} onClick={onClose} className="btn btn-ghost">取消</button>
  </div>
 </div>;
}
