import {getShanghaiDateStr} from "@/lib/sleep-metrics";
export const today=()=>getShanghaiDateStr(new Date());
export const hm=(at:number)=>new Date(at+28800000).toISOString().slice(11,16);
export const stamp=(day:string,time:string)=>Date.parse(day+"T"+time+":00+08:00");
export const shift=(day:string,count:number)=>new Date(Date.parse(day+"T12:00:00Z")+count*86400000).toISOString().slice(0,10);
export function onTime(clock:string,target:string){
 const night=(t:string)=>((Number(t.slice(0,2))+12)%24)*60+Number(t.slice(3));
 return !!clock&&night(clock)<=night(target||"23:30")
}
export function unlocked(days:any[]){
 const keys=[...new Set<string>(days.filter(x=>x.bedtime&&x.isEarlySleep===true).map(x=>x.date))].sort();
 return keys.find((d,i)=>i>1&&shift(d,-2)===keys[i-2])||"";
}
export function belongs(at:number,day:string){
 return at>=stamp(shift(day,-1),"12:00")&&at<stamp(day,"12:00")
}
export const feedback=(d:any)=>{
 if(!d)return "";
 if(d.actionCompleted)return d.bedtime&&!d.isEarlySleep?"睡晚了些，收尾这一步也算数":"昨晚的小动作，你做到了";
 if(d.screenResult===0)return "我们又积累了一次经验";
 if(d.isEarlySleep&&d.bedtime)return "昨晚按时睡了，早上慢慢来";
 if(d.startedAt)return "你给昨天留了一个收尾的时刻";
 return "谢谢你记下这一晚";
};
export function brief(t:string){
 if(!t||t==="未设置动作")return "";
 return /听.*歌/.test(t)?"听歌":/充电/.test(t)?"充电":/写下/.test(t)?"留笔记":/洗漱/.test(t)?"洗漱":Array.from(t).slice(0,3).join("")
}
export function setPlan(d:any,m:number,reason:string,action:string){
 const u=d.quiet;
 u.mode=m;u.plans[m]=[reason,action];
 Object.assign(d.tonightPlan,{reasonId:m?"ddl_rush":"busy_phone",actionId:"night_"+m,actionLabel:action,actionShortTag:brief(action),updatedAt:new Date().toISOString()});
}
