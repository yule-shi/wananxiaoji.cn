"use client";

import { useEffect, useState } from "react";
import { ImportedReviewEditor } from "./ImportedReviewEditor";
import { imported, needsReview, itemLabel, displayTitle, importedTime, examWeekEnabled } from "@/lib/sleep-app/import-review";
import { Check, Download, Plus, Trash2 } from "lucide-react";
import { formatDueRelativeLabel } from "@/lib/sleep-app/copy-engine";
import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import { groupDdlItems } from "@/lib/sleep-app/ddl-sections";
import type { AppDdlItem, AppTheme, DdlSource, ReviewDetails } from "@/lib/sleep-app/types";

import {PlanTime} from "./SupportLine";
import {localClock} from "@/lib/sleep-app/import-review";
interface DdlTodoViewProps {
  theme: AppTheme;
  ddlItems: AppDdlItem[];
  deleteOnComplete: boolean;
  onToggleDeleteOnComplete: (nextVal: boolean) => Promise<void>;
  onAddDdl: (payload: { title: string; dueAt: string; busyUntil?: string; courseOrGroup: string }) => Promise<void>;
  onToggleDdl: (id: string) => Promise<void>;
  onDeleteDdl: (id: string) => Promise<void>;
  onClearCompleted: () => Promise<void>;
  onScheduleToday: (id: string) => Promise<void>;
  onReviewImported: (id: string, details: ReviewDetails) => Promise<{ ok: boolean; error?: string }>;
  onSetDue: (id: string, dueAt: string) => Promise<void>;
  onOpenImport: () => void;
}

const SOURCE_LABELS: Record<DdlSource, string> = {
  canvas: "Canvas",
  apple: "苹果",
  xiaomi: "小米",
  huawei: "华为",
  manual: "手动",
  chaoxing: "学习通",
  sjtu: "交大",
};

export function DdlTodoView({
  ddlItems,
  deleteOnComplete,
  onToggleDeleteOnComplete,
  onAddDdl,
  onToggleDdl,
  onDeleteDdl,
  onClearCompleted,
  onScheduleToday,
  onReviewImported,
  onSetDue,
  onOpenImport,
}: DdlTodoViewProps) {
  const [newTitle, setNewTitle] = useState("");
  const [dueDate, setDueDate] = useState(() => getShanghaiDateStr(new Date(Date.now() + 86_400_000)));
  const [dueTime, setDueTime] = useState("23:59");
  const [busy, setBusy] = useState(false);
  const [editingTime, setEditingTime] = useState<string | null>(null);
  const [reviewEditing, setReviewEditing] = useState<string | null>(null);
  const [confirmedDate, setConfirmedDate] = useState(() => getShanghaiDateStr(new Date()));
  const [confirmedTime, setConfirmedTime] = useState("23:59");
  const [clock, setClock] = useState(() => new Date());
  useEffect(() => { const timer = window.setInterval(() => setClock(new Date()), 60_000); return () => clearInterval(timer); }, []);

  const visibleItems = ddlItems;
  const [endTime,setEndTime] = useState("");
  const until = endTime ? new Date(Date.parse(dueDate+"T"+endTime+":00+08:00")+(endTime<dueTime?86400000:0)) : null;
  const [showIncomplete, setShowIncomplete] = useState(false);
  const incomplete = visibleItems.filter(i => i.kind === "reservation" && !i.completed && needsReview(i)
    && (!i.title?.trim() || !i.startsAt || !i.endsAt));
  const sections = groupDdlItems(showIncomplete ? visibleItems : visibleItems.filter(i => !incomplete.includes(i)), clock);

  const completedCount = ddlItems.filter((i) => i.completed).length;

  const handleQuickAdd = async (e: React.FormEvent) => {
    e.preventDefault();
    const title = newTitle.trim();
    if (!title) return;
    setBusy(true);
    try {
      await onAddDdl({
        title,
        dueAt: new Date(`${dueDate}T${dueTime}:00+08:00`).toISOString(),
        ...(until ? {busyUntil:until.toISOString()} : {}),
        courseOrGroup: "随手记",
      });
      setNewTitle("");setEndTime("");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="min-w-0 space-y-3.5 pb-6" data-testid="ddl-page">
      {/* 顶部工具条 */}
      <section className="card p-4">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-semibold">待办</h2>
          <button
            type="button"
            onClick={onOpenImport}
            data-testid="open-import-ddl-btn"
            className="btn btn-primary h-8 min-h-0 gap-1.5 text-xs"
          >
            <Download className="h-3.5 w-3.5" />
            <span>导入</span>
          </button>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t pt-3" style={{ borderColor: "var(--border)" }}>
          <button
            type="button"
            onClick={() => onToggleDeleteOnComplete(!deleteOnComplete)}
            data-testid="toggle-delete-on-complete-btn"
            className={`chip h-7 min-h-0 text-xs ${deleteOnComplete ? "chip-on" : ""}`}
          >
            划掉后{deleteOnComplete ? "自动删除" : "先保留"}
          </button>

          {completedCount > 0 && (
            <button
              type="button"
              onClick={() => onClearCompleted()}
              data-testid="clear-completed-ddl-btn"
              className="faint text-xs underline underline-offset-2"
            >
              清除已划掉 ({completedCount})
            </button>
          )}
        </div>
      </section>

      {(window as any).WananNative?.openTodoSources && <button type="button" className="btn btn-outline w-full text-xs" data-testid="todo-sources" onClick={()=>(window as any).WananNative.openTodoSources()}>待办来源 · Canvas、小米日历、笔记</button>}
      {(window as any).WananNative && <button className="faint text-left text-xs underline underline-offset-4" onClick={()=>(window as any).WananNative.openCampusConnections?.()} data-testid="todo-campus-connect">连接考试、预约和学习通</button>}

      {/* 快速添加 */}
      <form onSubmit={handleQuickAdd} className="card p-3.5">
        <div className="flex items-center gap-2">
          <input
            type="text"
            value={newTitle}
            onChange={(e) => setNewTitle(e.target.value)}
            placeholder="添加一条待办…"
            data-testid="quick-add-ddl-input"
            className="field flex-1"
          />
          <button
            type="submit"
            disabled={busy || !newTitle.trim() || endTime===dueTime}
            data-testid="quick-add-ddl-submit"
            className="btn btn-primary h-9 min-h-0 gap-1 text-xs disabled:opacity-40"
          >
            <Plus className="h-4 w-4" />
            <span>添加</span>
          </button>
        </div>

        <div className="mt-2.5 flex items-center gap-1.5 text-xs">
          <span className="muted">{until?"开始":"截止"}</span>
          {[
            { offset: 0 as const, text: "今天" },
            { offset: 1 as const, text: "明天" },
            { offset: 2 as const, text: "后天" },
          ].map((opt) => (
            <button
              key={opt.offset}
              type="button"
              onClick={() => setDueDate(getShanghaiDateStr(new Date(Date.now() + opt.offset * 86_400_000)))}
              className={`rounded-full px-2.5 py-0.5 transition-colors ${
                dueDate === getShanghaiDateStr(new Date(Date.now() + opt.offset * 86_400_000))
                  ? "chip-on"
                  : "faint"
              }`}
            >
              {opt.text}
            </button>
          ))}
        </div>
        <div className="mt-2 flex min-w-0 items-center gap-2">
          <label className="muted min-w-0 flex-1 text-xs">日期
            <input type="date" required value={dueDate} onChange={e => setDueDate(e.target.value)} data-testid="quick-add-ddl-date" className="field mt-1 block" />
          </label>
          <label className="muted min-w-0 flex-1 text-xs">{until?"开始时间":"时间"}
            <input type="time" required value={dueTime} onChange={e => setDueTime(e.target.value)} data-testid="quick-add-ddl-time" className="field mt-1 block" />
          </label>
        </div>
        <div className="mt-2 flex items-center gap-2 text-xs">
          {!endTime ? <button className="btn btn-outline min-h-0 h-9 px-3" type="button" data-testid="add-range" onClick={()=>setEndTime(String((Number(dueTime.slice(0,2))+1)%24).padStart(2,"0")+dueTime.slice(2))}>＋ 结束时间</button> :
            <><label className="flex items-center gap-2">{endTime<dueTime?"次日结束":"结束时间"}<input type="time" required className="field w-auto" data-testid="end-time" value={endTime} onChange={e=>setEndTime(e.target.value)}/></label>
            <button type="button" className="muted underline" onClick={()=>setEndTime("")}>移除</button></>}
        </div>
        {endTime && endTime===dueTime && <p className="text-xs">起止时间不能相同</p>}
      </form>

      {incomplete.length > 0 && (
        <section className="card p-3.5 text-sm" data-testid="incomplete-orders">
          <p>有 {incomplete.length} 条场馆预约缺少名称或时段</p>
          <div className="mt-2 flex flex-wrap items-center gap-3">
            {(window as any).WananNative?.openCampusSource &&
              <button type="button" className="btn btn-tonal min-h-0 h-8 text-xs"
                onClick={() => (window as any).WananNative.openCampusSource('venues')}>重新读取预约</button>}
            <button type="button" className="muted text-xs underline underline-offset-4"
              aria-expanded={showIncomplete} onClick={() => setShowIncomplete(v => !v)}>
              {showIncomplete ? "收起" : "展开核对"}
            </button>
          </div>
        </section>
      )}
      {/* 分组列表 */}
      {sections.length === 0 ? incomplete.length ? null : (
        <div className="card muted p-6 text-center text-sm">
          没有待办，今晚可以轻松收尾了。
        </div>
      ) : (
        sections.map((section) => (
          <section key={section.key} className="space-y-2">
            <h3 className={`px-1 text-xs font-medium ${section.key === "review" ? "" : "muted"}`} style={section.key === "review" ? { color: "var(--amber-text)" } : undefined}>
              {section.label} · {section.items.length}
            </h3>
            <div className="space-y-2">
              {section.items.map((item) => (
                <div
                  key={item.id}
                  data-testid={`ddl-row-${item.id}`}
                  className={`card anim-rise flex items-start justify-between gap-2.5 p-3.5 ${
                    item.completed ? "opacity-60" : ""
                  }`}
                >
                  <button
                    type="button"
                    disabled={item.patternItem || needsReview(item)}
                    onClick={() => onToggleDdl(item.id)}
                    aria-label={`标记完成：${displayTitle(item)}`}
                    data-testid={`ddl-toggle-${item.id}`}
                    className="-m-1.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-full"
                  >
                    <span
                      className="flex h-5 w-5 items-center justify-center rounded-full border transition-colors"
                      style={
                        item.completed
                          ? { borderColor: "var(--green)", background: "var(--green)", color: "var(--on-green)" }
                          : { borderColor: "var(--border-strong)" }
                      }
                    >
                      {item.completed && <Check className="anim-pop h-3 w-3" />}
                    </span>
                  </button>

                  <div className="min-w-0 flex-1">
                    <p
                      className={`text-sm font-medium leading-snug break-words ${
                        item.completed ? "line-through" : ""
                      }`}
                    >
                      {item.kind === 'exam' ? (
                        <strong className="font-semibold" data-testid={'kind-'+item.id}>{displayTitle(item)}</strong>
                      ) : <>
                        {itemLabel(item) && <span className="badge mr-1.5 inline-block no-underline" data-testid={'kind-'+item.id}>{itemLabel(item)}</span>}{displayTitle(item)}
                      </>}
                    </p>

                    <div className="mt-1.5 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs">
                      <span className="muted">{imported(item) ? importedTime(item) : item.busyUntil ?
                        localClock(item.dueAt).replace("T"," ")+" — "+(localClock(item.busyUntil).slice(0,10)===localClock(item.dueAt).slice(0,10)?"":"次日 ")+localClock(item.busyUntil).slice(11)
                        : formatDueRelativeLabel(item.dueAt)}</span>
                      {item.location && <span className="muted">{item.location}</span>}
                      <span className="badge">{item.kind === "exam" ? "学在交大" : item.kind === "reservation" ? "交大场馆" : item.syncOrigin==='android-cal'?'系统日历':item.syncOrigin==='shared-note'?'笔记待办':SOURCE_LABELS[item.source]}</span>
                      {!item.completed && needsReview(item) && <span className="badge badge-amber">待核对</span>}
                      {item.kind === 'exam' && !needsReview(item) && <span className="faint">{examWeekEnabled() ? '考试提前一周提醒' : '考试一周提醒已关闭'}</span>}
                      {item.venueProjectMissing && needsReview(item) && <span className="muted">项目未读到，可在核对时补上</span>}
                      {item.venueIncomplete && !needsReview(item) && <span className="muted">本次详情未读全，沿用已核对记录</span>}
                      {item.sourceMissing && <span className="faint">来源暂未返回</span>}
                    </div>

                    {item.scheduledToday&&!item.completed&&!needsReview(item)&&(window as any).WananNative?.scheduleSupport&&<div className="mt-1 text-xs">
                      {item.scheduledAt&&<strong className="mr-2">今天 {localClock(item.scheduledAt).slice(11)}</strong>}
                      <PlanTime id={item.id} date={getShanghaiDateStr(new Date())} initial={localClock(item.scheduledAt).slice(11)} editing/>
                    </div>}
                    {!imported(item) && !item.campusItem && !item.dueAt && !item.completed && (
                      editingTime === item.id ? <div className="anim-rise mt-2 flex flex-wrap items-center gap-2">
                        <input aria-label="确认截止日期" type="date" value={confirmedDate} onChange={e => setConfirmedDate(e.target.value)} className="field w-auto flex-none text-xs" />
                        <input aria-label="确认截止时间" type="time" value={confirmedTime} onChange={e => setConfirmedTime(e.target.value)} className="field w-auto flex-none text-xs" />
                        <button type="button" disabled={busy || !confirmedDate || !confirmedTime} className="btn btn-outline h-8 min-h-0 text-xs" onClick={async () => {
                          setBusy(true); try { await onSetDue(item.id, new Date(`${confirmedDate}T${confirmedTime}:00+08:00`).toISOString()); setEditingTime(null); } finally { setBusy(false); }
                        }}>保存时间</button>
                        <button type="button" className="faint text-xs underline" onClick={() => setEditingTime(null)}>取消</button>
                      </div> : <button type="button" className="muted mt-2 text-xs underline underline-offset-4" onClick={() => setEditingTime(item.id)}>确认截止时间</button>
                    )}
                    {imported(item) && (reviewEditing === item.id ? <ImportedReviewEditor key={item.id + item.reviewSource} item={item} onSave={onReviewImported} onClose={() => setReviewEditing(null)} /> : <div className="mt-2 flex flex-wrap gap-x-3 gap-y-1.5 text-xs">
                      <button type="button" onClick={() => setReviewEditing(item.id)} data-testid={'review-' + item.id} className="underline underline-offset-4" style={{ color: "var(--green-text)" }}>{item.completed && item.source==='chaoxing' ? '查看或补充时间' : needsReview(item) ? '核对内容与时间' : '修改内容与时间'}</button>
                      {(window as any).WananNative?.openCampusSource && <button type="button" onClick={() => (window as any).WananNative.openCampusSource(item.source === 'chaoxing' ? 'chaoxing' : item.kind === 'exam' ? 'exams' : 'venues')} className="faint underline underline-offset-4">查看官方记录</button>}
                    </div>)}
                  </div>

                  <div className="flex max-w-[42%] shrink-0 flex-wrap items-center justify-end gap-1">
                    {item.patternItem ? <button type="button" className="btn btn-outline h-7 min-h-0 px-2 text-[11px]" onClick={() => (window as any).WananNative?.configureCampusTerm?.()}>确认教学周</button> : !item.completed && !needsReview(item) && (
                      <button
                        type="button"
                        onClick={() => onScheduleToday(item.id)}
                        aria-pressed={item.scheduledToday}
                        aria-label={`${item.scheduledToday ? "撤销排到今天" : "排到今天"}：${displayTitle(item)}`}
                        data-testid={`ddl-schedule-${item.id}`}
                        className={`chip h-7 min-h-0 px-2 text-[11px] ${item.scheduledToday ? "chip-on" : ""}`}
                      >
                        {item.scheduledToday ? "已排进今天" : "排到今天"}
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={() => onDeleteDdl(item.id)}
                      aria-label={`删除 ${displayTitle(item)}`}
                      data-testid={`ddl-delete-${item.id}`}
                      className="rounded-lg p-1.5 faint transition-colors hover:text-[var(--red-text)]"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </section>
        ))
      )}
    </div>
  );
}
