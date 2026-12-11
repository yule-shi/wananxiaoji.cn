"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import {CalendarEffortLabel} from './CalendarEffortLabel';
import type { AppTheme, SleepDayRecord } from "@/lib/sleep-app/types";

interface SplashCalendarGateProps {
  calendarDays: SleepDayRecord[];
  theme: AppTheme;
  durationMs?: number;
  onFinish: () => void;
}

const WEEKDAYS = ["一", "二", "三", "四", "五", "六", "日"];

export function SplashCalendarGate({
  calendarDays,
  theme,
  durationMs = 5000,
  onFinish,
}: SplashCalendarGateProps) {
  const [elapsedMs, setElapsedMs] = useState(0);
  const onFinishRef = useRef(onFinish);
  useEffect(() => {
    onFinishRef.current = onFinish;
  }, [onFinish]);

  useEffect(() => {
    const startedAt = Date.now();
    const timer = window.setInterval(() => {
      const next = Date.now() - startedAt;
      if (next >= durationMs) {
        window.clearInterval(timer);
        setElapsedMs(durationMs);
        onFinishRef.current();
      } else {
        setElapsedMs(next);
      }
    }, 100);
    return () => window.clearInterval(timer);
  }, [durationMs]);

  const remainingSec = Math.max(1, Math.ceil((durationMs - elapsedMs) / 1000));
  const progressPct = Math.min(100, Math.round((elapsedMs / durationMs) * 100));

  const { yearMonthLabel, cells } = useMemo(() => {
    const latest = calendarDays[calendarDays.length - 1]?.date || getShanghaiDateStr(new Date());
    const [yearStr, monthStr] = latest.split("-");
    const year = Number(yearStr) || 2026;
    const month = Number(monthStr) || 12;
    const daysInMonth = new Date(Date.UTC(year, month, 0)).getUTCDate();
    const firstDowRaw = new Date(Date.UTC(year, month - 1, 1)).getUTCDay();
    const leadingBlanks = (firstDowRaw + 6) % 7;

    const recordMap = new Map<string, SleepDayRecord>();
    for (const r of calendarDays) {
      recordMap.set(r.date, r);
    }

    const built: Array<{
      key: string;
      dayNum: number | null;
      record: SleepDayRecord | null;
    }> = [];

    for (let i = 0; i < leadingBlanks; i++) {
      built.push({ key: `blank-${i}`, dayNum: null, record: null });
    }
    for (let d = 1; d <= daysInMonth; d++) {
      const dateStr = `${yearStr}-${monthStr}-${String(d).padStart(2, "0")}`;
      built.push({
        key: dateStr,
        dayNum: d,
        record: recordMap.get(dateStr) ?? null,
      });
    }

    return {
      yearMonthLabel: `${year}年${month}月`,
      cells: built,
    };
  }, [calendarDays]);

  const cellTone = (rec: SleepDayRecord | null): { bg: string; fg: string; border: string } => {
    if (!rec) return { bg: "var(--bg-surface)", fg: "var(--text-3)", border: "var(--border)" };
    if (rec.isEarlySleep) return { bg: "var(--green-soft)", fg: "var(--green-text)", border: "transparent" };
    if (rec.actionCompleted || rec.isGentleShiftWin)
      return { bg: "var(--amber-soft)", fg: "var(--amber-text)", border: "var(--amber-border)" };
    return { bg: "var(--amber-soft)", fg: "var(--text-2)", border: "transparent" };
  };

  return (
    <div
      data-testid="splash-calendar"
      onClick={onFinish}
      className="anim-fade flex min-h-[100dvh] w-full cursor-pointer flex-col justify-between overflow-x-clip px-5 py-7"
    >
      <div>
        <div className="flex items-center justify-between">
          <div>
            <p className="muted text-xs">{yearMonthLabel}</p>
            <h1 className="mt-1 text-xl font-semibold tracking-tight">每晚一点小记录</h1>
          </div>
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onFinish();
            }}
            data-testid="skip-splash-btn"
            className="btn btn-outline h-8 min-h-0 rounded-full px-3 text-xs"
          >
            跳过 {remainingSec}s
          </button>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-4 text-xs">
          <span className="inline-flex items-center gap-1.5">
            <span className="inline-block h-2.5 w-2.5 rounded-full" style={{ background: "var(--green)" }} />
            <span className="muted">早睡</span>
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="inline-block h-2.5 w-2.5 rounded-full" style={{ background: "var(--amber-border)" }} />
            <span className="muted">收尾或前移</span>
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="inline-block h-2.5 w-2.5 rounded-full" style={{ background: "var(--border-strong)" }} />
            <span className="muted">记下经验</span>
          </span>
        </div>

        <div className="mt-5 grid grid-cols-7 gap-1.5 text-center text-xs font-medium">
          {WEEKDAYS.map((w) => (
            <div key={w} className="faint py-1">
              {w}
            </div>
          ))}
        </div>

        <div className="grid grid-cols-7 gap-1.5">
          {cells.map((cell, i) => {
            if (cell.dayNum === null) {
              return <div key={cell.key} className="h-[76px]" />;
            }
            const rec = cell.record;
            const tone = cellTone(rec);
            return (
              <div
                key={cell.key}
                className={`flex h-[76px] min-w-0 flex-col items-center justify-center overflow-hidden rounded-xl border ${rec ? "font-medium" : ""}`}
                style={{
                  background: tone.bg,
                  borderColor: tone.border,
                  color: tone.fg,
                  animation: `pop-in var(--dur-2) var(--ease) ${Math.min(i * 12, 260)}ms backwards`,
                }}
              >
                <span className="text-[13px] leading-none">{cell.dayNum}</span>
                {rec && <CalendarEffortLabel record={rec}/>}
              </div>
            );
          })}
        </div>
      </div>

      <div className="mt-6 space-y-3">
        <div
          className="h-1 w-full overflow-hidden rounded-full"
          style={{ background: "var(--border)" }}
        >
          <div
            className="h-full transition-all duration-100 ease-linear"
            style={{ width: `${progressPct}%`, background: "var(--green)" }}
          />
        </div>
        <div className="flex items-center justify-between text-xs">
          <span className="muted">点击任意位置进入</span>
          <button type="button" onClick={onFinish} className="font-medium underline underline-offset-2" style={{ color: "var(--green-text)" }}>
            进入今晚
          </button>
        </div>
      </div>
    </div>
  );
}
