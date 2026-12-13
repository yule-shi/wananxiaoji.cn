import { randomUUID } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import { buildAllDailyNotifications } from "@/lib/sleep-app/copy-engine";
import { updateSleepAppState } from "@/lib/sleep-app/store";
import type { AppDdlItem, DdlSource } from "@/lib/sleep-app/types";
import { isValidDdlSource } from "@/lib/sleep-app/validation";
import { attachVisitorCookie, resolveVisitorContext } from "@/lib/visitor";

export async function POST(request: NextRequest) {
  const visitor = resolveVisitorContext(request);
  const body = (await request.json().catch(() => ({}))) as {
    action: "add" | "toggle" | "delete" | "clear_completed" | "schedule_today" | "set_due";
    id?: string;
    title?: string;
    courseOrGroup?: string;
    dueAt?: string;
    busyUntil?: string;
    source?: DdlSource;
  };

  const now = new Date();

  try {
    const nextState = await updateSleepAppState(
      visitor.userId,
      (current) => {
        let ddlItems = [...current.ddlItems];

        if (body.action === "add") {
          const title = (body.title || "").trim();
          if (!title) {
            throw new Error("请填写待办或 DDL 名称");
          }
          const dueAt =
            body.dueAt && Number.isFinite(Date.parse(body.dueAt))
              ? new Date(body.dueAt).toISOString()
              : new Date(now.getTime() + 24 * 3600 * 1000).toISOString();
          if(body.busyUntil && !(Date.parse(body.busyUntil)>Date.parse(dueAt)))throw new Error("结束时间需要晚于开始时间");
          const newItem: AppDdlItem = {
            ...(body.busyUntil ? {busyUntil:new Date(body.busyUntil).toISOString()} : {}),
            id: `ddl_${randomUUID().slice(0, 8)}`,
            title: title.slice(0, 140),
            courseOrGroup: (body.courseOrGroup || "手动添加").trim().slice(0, 48),
            dueAt,
            source: isValidDdlSource(body.source) ? body.source : "manual",
            completed: false,
            completedAt: null,
            scheduledToday: false,
          };
          ddlItems = [...ddlItems, newItem].sort((a, b) => a.dueAt.localeCompare(b.dueAt));
        } else if (body.action === "toggle" && typeof body.id === "string" && body.id.trim()) {
          const target = ddlItems.find((item) => item.id === body.id);
          if (target) {
            const nextCompleted = !target.completed;
            if (nextCompleted && current.profile.ddlDeleteOnComplete) {
              ddlItems = ddlItems.flatMap(item => item.id !== body.id ? [item] : (item.source === "chaoxing" || !!item.syncOrigin) ? [{...item,hidden:true}] : []);
            } else {
              ddlItems = ddlItems.map((item) =>
                item.id === body.id
                  ? {
                      ...item,
                      completed: nextCompleted,
                      completedAt: nextCompleted ? now.toISOString() : null,
                    }
                  : item,
              );
            }
          }
        } else if (body.action === "delete" && typeof body.id === "string" && body.id.trim()) {
          ddlItems = ddlItems.flatMap(item => item.id !== body.id ? [item] : (item.source === "chaoxing" || !!item.syncOrigin) ? [{...item,hidden:true}] : []);
        } else if (body.action === "clear_completed") {
          ddlItems = ddlItems.flatMap(item => !item.completed ? [item] : (item.source === "chaoxing" || !!item.syncOrigin) ? [{...item,hidden:true}] : []);
        } else if (body.action === "schedule_today" && typeof body.id === "string" && body.id.trim()) {
          ddlItems = ddlItems.map((item) =>
            item.id === body.id && !item.completed ? { ...item, scheduledToday: !item.scheduledToday, scheduledAt:undefined, scheduledForDate:new Date(now.getTime()+28800000).toISOString().slice(0,10) } : item,
          );
        } else if (body.action === "set_due" && body.id && body.dueAt && Number.isFinite(Date.parse(body.dueAt))) {
          ddlItems = ddlItems.map(item=>item.id===body.id?{...item,dueAt:new Date(body.dueAt!).toISOString()}:item);
        } else {
          throw new Error("不支持的待办操作或缺少条目 ID");
        }

        return {
          ...current,
          ddlItems,
        };
      },
      now,
    );

    const response = NextResponse.json({
      ok: true,
      state: nextState,
      notifications: buildAllDailyNotifications(nextState, now),
    });
    return attachVisitorCookie(response, visitor);
  } catch (err) {
    return NextResponse.json(
      { ok: false, error: err instanceof Error ? err.message : "待办操作失败" },
      { status: 400 },
    );
  }
}
