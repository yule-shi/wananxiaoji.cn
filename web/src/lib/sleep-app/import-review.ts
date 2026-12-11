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
    const start=e.startsAt?fullTime(e.startsAt):'时间待核对';
    if(!e.endsAt)return start;
    const sameDay=localClock(e.endsAt).slice(0,10)===localClock(e.startsAt).slice(0,10);
    return `${start} — ${sameDay?localClock(e.endsAt).slice(11):fullTime(e.endsAt)}`;
  }
  return e.dueAt?fullTime(e.dueAt):'时间待核对';
}
export function itemLabel(e:Item){return e.kind==='exam'?'考试':e.kind==='reservation'?'预约':e.source==='chaoxing'?'作业':'';}
export function displayTitle(e:Item){return e.title?.trim()||`${itemLabel(e)||'校园事项'}名称未读取，请核对` ;}
/** 编辑器里的一行补充说明：来源读取时间等，可整体不显示 */
export function sourceReadNote(e:Item){return e.sourceReadAt?`来源读取于 ${fullTime(e.sourceReadAt)}`:'';}
