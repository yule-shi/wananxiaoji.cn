import type {AppDdlItem} from './types';
type Item=Partial<AppDdlItem>;
export function examWeekEnabled(){return typeof window==='undefined'||(window as any).WananNative?.examWeekReminderEnabled?.()!==false;}
export const imported=(e:Item)=>e.source==='chaoxing'||e.origin==='exams'||e.origin==='venues'||e.kind==='exam'||e.kind==='reservation';
export const ranged=(e:Item)=>e.kind==='exam'||e.kind==='reservation';
export function needsReview(e:Item){
  if(!imported(e))return false;
  const a=Date.parse(ranged(e)?e.startsAt||'':e.dueAt||''),z=Date.parse(e.endsAt||'');
  return !e.title?.trim()||['作业','考试','预约','场馆预约','名称未读取'].includes(e.title.trim())||/^[\d\s:年月日./-]+$/.test(e.title)||!Number.isFinite(a)||(ranged(e)&&(!Number.isFinite(z)||z<=a))||!e.reviewedAt||!e.reviewSource||e.reviewSource!==e.reviewedSource;
}
export function localClock(iso?:string){const n=Date.parse(iso||'');return Number.isFinite(n)?new Date(n+8*3600000).toISOString().slice(0,16):'';}
export function fullTime(iso?:string){return localClock(iso).replace('T',' ');}
export function importedTime(e:Item){
  if(ranged(e)){
    const start=e.startsAt?fullTime(e.startsAt):e.eventDate?e.eventDate+' · 时段待补全':'时间待核对';
    if(!e.endsAt)return start;
    const sameDay=localClock(e.endsAt).slice(0,10)===localClock(e.startsAt).slice(0,10);
    return `${start} — ${sameDay?localClock(e.endsAt).slice(11):fullTime(e.endsAt)}`;
  }
  if(e.dueAt)return fullTime(e.dueAt);
  if(e.source==='chaoxing'&&e.completed)return '已完成';
  if(e.partialDeadline)return '截止 '+e.partialDeadline+'（年份待核对）';
  if(e.estimatedDueAt)return '预计截止 '+fullTime(e.estimatedDueAt)+'（倒计时推算）';
  return '时间待核对';
}
export function itemLabel(e:Item){return e.kind==='exam'?'考试':e.kind==='reservation'?'预约':e.source==='chaoxing'?'作业':'';}
export function displayTitle(e:Item){
  const title=e.title?.trim()||'';
  if(e.kind==='exam'||e.origin==='exams'){
    const subject=title.replace(/^(?:【考试】|考试[·：: ])\s*/, '').trim();
    return '【考试】'+(subject||'科目待补全');
  }
  if(!title&&e.kind==='reservation'){
    const suffix=e.sourceId?.slice(-4);
    return suffix?'场馆订单 · 尾号 '+suffix:'场馆订单待补全';
  }
  return title||`${itemLabel(e)||'校园事项'}名称未读取，请核对`;
}
/** 编辑器里的一行补充说明：来源读取时间等，可整体不显示 */
export function sourceReadNote(e:Item){return e.sourceReadAt?`来源读取于 ${fullTime(e.sourceReadAt)}`:'';}
