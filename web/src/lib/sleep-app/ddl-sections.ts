import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import {needsReview} from "./import-review";
import type { AppDdlItem } from "./types";

/** Future buckets are disjoint. Past unfinished tasks stay visible outside "recent". */
export function groupDdlItems(items: AppDdlItem[], now = new Date()) {
  const todayStart = Date.parse(`${getShanghaiDateStr(now)}T00:00:00+08:00`);
  const definitions = [
    ["review", "导入待核对"], ["today", "今天"], ["twoDays", "未来两天"], ["week", "未来一周"],
    ["later", "更远一些"], ["previous", "之前未完成"], ["unknown", "时间待确认"],
    ["completed", "已完成"],
  ] as const;
  const groups = Object.fromEntries(definitions.map(([key]) => [key, [] as AppDdlItem[]]));
  for (const item of items) {
    const due = Date.parse(item.dueAt || (item.campusItem&&item.eventDate?`${item.eventDate}T23:59:59+08:00`:""));
    const days = Math.floor((due - todayStart) / 86_400_000);
    const key = item.completed ? "completed" : needsReview(item) ? "review" : !Number.isFinite(due) ? "unknown" :
      due < now.getTime() && !(item.campusItem && item.endsAt && Date.parse(item.endsAt)>=now.getTime()) ? "previous" : days === 0 ? "today" : days <= 2 ? "twoDays" : days <= 7 ? "week" : "later";
    groups[key].push(item);
  }
  const orderingTime=(item:AppDdlItem)=>Date.parse(item.dueAt || item.estimatedDueAt || (item.campusItem&&item.eventDate?`${item.eventDate}T23:59:59+08:00`:""))||0;
  for (const [key, list] of Object.entries(groups)) {
    list.sort((a,b) => key === "completed" ? (b.completedAt || b.dueAt).localeCompare(a.completedAt || a.dueAt) :
      key === "previous" ? orderingTime(b)-orderingTime(a) : orderingTime(a)-orderingTime(b));
  }
  return definitions.map(([key,label]) => ({key,label,items:groups[key]})).filter(group => group.items.length > 0);
}
