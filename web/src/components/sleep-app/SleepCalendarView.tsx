"use client";

import { useMemo, useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import {CalendarEffortLabel} from './CalendarEffortLabel';
import {
  buildCalendarCellStatus,
  formatWearableLabel,
} from "@/lib/sleep-app/copy-engine";
import {
  computePersonalBodyFeelProof,
  getMorningEnergyLabel,
} from "@/lib/sleep-app/psychology-loop";
import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import type { AppTheme, SleepDayRecord } from "@/lib/sleep-app/types";

interface SleepCalendarViewProps {
  theme: AppTheme;
  calendarDays: SleepDayRecord[];
}

const WEEKDAYS = ["一", "二", "三", "四", "五", "六", "日"];

export function SleepCalendarView({ calendarDays }: SleepCalendarViewProps) {
  const latestDate =
    calendarDays[calendarDays.length - 1]?.date || getShanghaiDateStr(new Date());
  const [cursorYm, setCursorYm] = useState(latestDate.slice(0, 7));
  const [selectedDate, setSelectedDate] = useState(latestDate);

  const { year, month, cells, stats, recordMap } = useMemo(() => {
    const [yStr, mStr] = cursorYm.split("-");
    const y = Number(yStr) || 2026;
    const m = Number(mStr) || 12;
    const daysInMonth = new Date(Date.UTC(y, m, 0)).getUTCDate();
    const firstDow = (new Date(Date.UTC(y, m - 1, 1)).getUTCDay() + 6) % 7;

    const map = new Map<string, SleepDayRecord>();
    let earlyCount = 0;
    let actionDoneCount = 0;
    let experienceCount = 0;

    for (const r of calendarDays) {
      map.set(r.date, r);
      if (r.date.startsWith(`${yStr}-${mStr}`)) {
        if (r.isEarlySleep) earlyCount += 1;
        if (r.actionCompleted) actionDoneCount += 1;
        else experienceCount += 1;
      }
    }

    const gridCells: Array<{
      key: string;
      dayNum: number | null;
      dateStr: string;
      record: SleepDayRecord | null;
    }> = [];

    for (let i = 0; i < firstDow; i++) {
      gridCells.push({ key: `pad-${i}`, dayNum: null, dateStr: "", record: null });
    }
    for (let d = 1; d <= daysInMonth; d++) {
      const ds = `${yStr}-${mStr}-${String(d).padStart(2, "0")}`;
      gridCells.push({
        key: ds,
        dayNum: d,
        dateStr: ds,
        record: map.get(ds) ?? null,
      });
    }

    return {
      year: y,
      month: m,
      cells: gridCells,
      stats: { earlyCount, actionDoneCount, experienceCount },
      recordMap: map,
    };
  }, [calendarDays, cursorYm]);

  const shiftMonth = (delta: number) => {
    const dt = new Date(year, month - 1 + delta, 1);
    const nextY = dt.getFullYear();
    const nextM = String(dt.getMonth() + 1).padStart(2, "0");
    setCursorYm(`${nextY}-${nextM}`);
  };

  const selectedRecord = recordMap.get(selectedDate) ?? null;
  const personalProof = useMemo(
    () => computePersonalBodyFeelProof(calendarDays),
    [calendarDays],
  );

  const cellTone = (rec: SleepDayRecord | null) => {
    if (!rec) return { background: "var(--bg-subtle)", color: "var(--text-3)", border: "var(--border)" };
    if (rec.isEarlySleep) return { background: "var(--green-soft)", color: "var(--green-text)", border: "transparent" };
    if (rec.isGentleShiftWin || rec.actionCompleted)
      return { background: "var(--amber-soft)", color: "var(--amber-text)", border: "var(--amber-border)" };
    return { background: "var(--amber-soft)", color: "var(--text-2)", border: "transparent" };
  };

  return (
    <div className="min-w-0 space-y-3.5 pb-6" data-testid="calendar-page">
      <section className="card min-w-0 p-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-base font-semibold">日历</h2>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => shiftMonth(-1)}
              aria-label="上个月"
              className="icon-btn h-8 w-8"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="min-w-[82px] text-center text-xs font-medium">
              {year}年{month}月
            </span>
            <button
              type="button"
              onClick={() => shiftMonth(1)}
              aria-label="下个月"
              className="icon-btn h-8 w-8"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </div>

        <div className="mt-3 grid grid-cols-3 gap-2 text-center">
          <div className="rounded-xl px-2 py-2" style={{ background: "var(--green-soft)", color: "var(--green-text)" }}>
            <div className="text-base font-semibold tabular-nums">{stats.earlyCount}</div>
            <div className="text-[11px] opacity-90">早睡</div>
          </div>
          <div className="rounded-xl px-2 py-2" style={{ background: "var(--amber-soft)", color: "var(--amber-text)" }}>
            <div className="text-base font-semibold tabular-nums">{stats.actionDoneCount}</div>
            <div className="text-[11px] opacity-90">完成收尾</div>
          </div>
          <div className="rounded-xl px-2 py-2" style={{ background: "var(--bg-subtle)", color: "var(--text-2)" }}>
            <div className="text-base font-semibold tabular-nums">{stats.experienceCount}</div>
            <div className="text-[11px] opacity-90">记经验</div>
          </div>
        </div>

        <div className="mt-4 grid grid-cols-7 gap-1 text-center text-xs font-medium">
          {WEEKDAYS.map((w) => (
            <div key={w} className="faint py-1">
              {w}
            </div>
          ))}
        </div>

        <div className="mt-1 grid grid-cols-7 gap-1">
          {cells.map((cell) => {
            if (cell.dayNum === null) {
              return <div key={cell.key} className="h-[76px]" />;
            }
            const rec = cell.record;
            const isSelected = cell.dateStr === selectedDate;
            const tone = cellTone(rec);

            return (
              <button
                key={cell.key}
                type="button"
                onClick={() => setSelectedDate(cell.dateStr)}
                data-testid={`calendar-cell-${cell.dateStr}`}
                aria-label={`${cell.dateStr}${rec ? ` ${rec.actionLabel}，${buildCalendarCellStatus(rec)}` : ""}`}
                title={rec?`${rec.actionLabel} · ${buildCalendarCellStatus(rec)}`:undefined}
                className={`flex h-[76px] min-w-0 flex-col items-center justify-center overflow-hidden rounded-xl border text-[13px] transition-transform active:scale-95 ${
                  rec ? "font-medium" : ""
                }`}
                style={{
                  ...tone,
                  boxShadow: isSelected ? `0 0 0 2px var(--green)` : "none",
                }}
              >
                <span className="leading-none">{cell.dayNum}</span>
                {rec && <CalendarEffortLabel record={rec}/>}
              </button>
            );
          })}
        </div>
      </section>

      <section className="card min-w-0 p-4" data-testid="calendar-day-detail">
        {selectedRecord ? (
          <div className="space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-sm font-semibold">{selectedRecord.date.slice(5)} 当晚</h3>
              <span
                className="badge font-medium"
                style={
                  selectedRecord.isEarlySleep
                    ? { background: "var(--green-soft)", color: "var(--green-text)" }
                    : selectedRecord.isGentleShiftWin || selectedRecord.actionCompleted
                      ? { background: "var(--amber-soft)", color: "var(--amber-text)" }
                      : { background: "var(--bg-subtle)", color: "var(--text-2)" }
                }
              >
                {selectedRecord.isEarlySleep
                  ? "早睡"
                  : selectedRecord.isGentleShiftWin
                    ? "顺势前移"
                    : selectedRecord.actionCompleted
                      ? "完成收尾"
                      : "记经验"}{" "}
                · 入睡 {selectedRecord.bedtime}
              </span>
            </div>
            <p className="text-sm break-words">{selectedRecord.actionLabel}</p>
            <p className="muted text-xs">
              {buildCalendarCellStatus(selectedRecord)} · {formatWearableLabel(selectedRecord.wearableSource)}
              {selectedRecord.morningEnergy ? ` · 次日${getMorningEnergyLabel(selectedRecord.morningEnergy)}` : ""}
            </p>
          </div>
        ) : (
          <p className="muted text-sm">{selectedDate.slice(5)} 没有记录</p>
        )}
      </section>

      <section
        className="card min-w-0 p-4"
        data-testid="calendar-personal-proof"
      >
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-sm font-semibold">体感对照</h3>
          <span className="faint text-xs">已记 {personalProof.totalRatedDays} 晚</span>
        </div>
        {personalProof.hasEnoughData &&
        personalProof.goodHabitFreshPct !== null &&
        personalProof.baselineFreshPct !== null ? (
          <>
            <div className="mt-3 grid grid-cols-2 gap-2 text-center">
              <div className="rounded-xl px-2.5 py-2" style={{ background: "var(--green-soft)", color: "var(--green-text)" }}>
                <div className="text-base font-semibold tabular-nums">
                  {personalProof.goodHabitFreshPct}%
                </div>
                <div className="text-[11px] opacity-90">早睡或收尾后 · {personalProof.goodHabitCount}晚</div>
              </div>
              <div className="rounded-xl px-2.5 py-2" style={{ background: "var(--amber-soft)", color: "var(--amber-text)" }}>
                <div className="text-base font-semibold tabular-nums">
                  {personalProof.baselineFreshPct}%
                </div>
                <div className="text-[11px] opacity-90">其余夜晚后 · {personalProof.baselineCount}晚</div>
              </div>
            </div>
            {personalProof.summaryLine?.trim() && (
              <p className="muted mt-2.5 break-words text-xs leading-relaxed">
                {personalProof.summaryLine}
              </p>
            )}
          </>
        ) : (
          <div className="card-sub mt-2.5 space-y-2 px-3 py-2.5">
            <p className="muted break-words text-xs leading-relaxed">
              {personalProof.summaryLine?.trim() || "每晚顺手点一下体感，攒够就能看到你自己的对照"}
            </p>
            <div className="grid grid-cols-6 gap-1.5" aria-hidden="true">
              {[0, 1, 2, 3, 4, 5].map((slot) => {
                const filled = slot < Math.min(6, personalProof.totalRatedDays);
                return (
                  <span
                    key={slot}
                    className="h-1.5 rounded-full transition-colors"
                    style={{ background: filled ? "var(--green)" : "var(--border)" }}
                  />
                );
              })}
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
