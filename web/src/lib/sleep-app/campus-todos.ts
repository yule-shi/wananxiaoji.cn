import type {AppDdlItem,SleepAppState} from "./types";
import {getShanghaiDateStr} from "@/lib/sleep-metrics";
import {isCourse} from "./early-classes";
import {needsReview} from "./import-review";
export function displayTodos(state:SleepAppState,now=new Date()):AppDdlItem[]{
 const todos:AppDdlItem[]=state.ddlItems.filter(i=>!i.hidden&&!(i.syncOrigin&&i.sourceMissing)&&!isCourse(i)).map(i=>({...i,reviewRequired:needsReview(i),kind:i.source==="chaoxing"?"assignment":i.kind}));
 for(const e of state.campusEvents||[]){
  if(isCourse(e)||e.hidden||e.status==="cancelled")continue;
  if(e.kind==='reservation'&&!e.completed&&
    (e.endsAt?Date.parse(e.endsAt)<now.getTime():e.date&&e.date<getShanghaiDateStr(now)))continue;
  if(!needsReview(e)&&!e.completed&&(e.endsAt&&Date.parse(e.endsAt)<now.getTime()||!e.endsAt&&e.date&&e.date<getShanghaiDateStr(now)))continue;
  todos.push({...e,id:e.id,title:e.title,source:"sjtu",courseOrGroup:e.location||"交大",dueAt:e.startsAt||"",completed:!!e.completed,completedAt:e.completedAt||null,
   scheduledAt:e.scheduledAt,scheduledToday:!!e.scheduledToday&&e.scheduledForDate===getShanghaiDateStr(now),reviewRequired:needsReview(e),campusItem:true,eventDate:e.date});
 }return todos;
}
