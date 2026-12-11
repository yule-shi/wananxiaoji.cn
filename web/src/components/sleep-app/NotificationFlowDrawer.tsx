"use client";

import { useEffect, useState } from "react";
import { Bell, Calendar, Check, Coffee, Download, Gift, Moon, Watch, Wind } from "lucide-react";
import { formatPushChannelLabel } from "@/lib/sleep-app/copy-engine";
import type {
  AppTheme,
  ExperienceBlockerId,
  SleepAppNotificationsBundle,
  SleepAppProfile,
  TonightCapsuleState,
  TonightPlan,
  WearableSource,
} from "@/lib/sleep-app/types";
import { Sheet, SheetHeader, SheetPanel } from "./ui";

const BREATH_TOTAL_SECONDS = 15;

function computeRemainingSecondsFromIso(
  iso: string | null | undefined,
  nowMs: number,
): number | null {
  if (!iso) return null;
  const targetMs = Date.parse(iso);
  if (!Number.isFinite(targetMs)) return null;
  return Math.max(0, Math.ceil((targetMs - nowMs) / 1000));
}

function describeBreathPhase(elapsedSec: number): {
  label: string;
  scale: number;
  durationMs: number;
  holdGlow: boolean;
  done: boolean;
} {
  if (elapsedSec >= BREATH_TOTAL_SECONDS) {
    return {
      label: "完成",
      scale: 1,
      durationMs: 800,
      holdGlow: false,
      done: true,
    };
  }
  if (elapsedSec < 4) {
    return {
      label: "吸气 4 秒",
      scale: 1.15,
      durationMs: 4000,
      holdGlow: false,
      done: false,
    };
  }
  if (elapsedSec < 8) {
    return {
      label: "停 4 秒",
      scale: 1.15,
      durationMs: 600,
      holdGlow: true,
      done: false,
    };
  }
  return {
    label: "呼气 7 秒",
    scale: 0.84,
    durationMs: 7000,
    holdGlow: false,
    done: false,
  };
}

interface NotificationFlowDrawerProps {
  open: boolean;
  initialStage?: 1 | 2 | 3 | 4;
  theme: AppTheme;
  profile: SleepAppProfile;
  tonightPlan: TonightPlan;
  tonightCapsule?: TonightCapsuleState | null;
  latestWakeTime?: string;
  notifications: SleepAppNotificationsBundle;
  onClose: () => void;
  onSimulateWake: (payload: {
    brand: WearableSource;
    perceivedQuality: "good" | "suboptimal";
    yesterdayActionCompleted: boolean;
  }) => Promise<void>;
  onSelectTonightPlan: (reasonId: string, actionId: string) => Promise<void>;
  onScheduleDdlToday: (ddlId: string) => Promise<void>;
  onCompleteWinddown: (payload: {
    action: "complete" | "experience" | "snooze_10m" | "guilt_free_20m";
    experienceBlocker?: ExperienceBlockerId;
  }) => Promise<{
    message?: string;
    isGentleShiftWin?: boolean;
    leisureAllowanceUntil?: string;
  }>;
  onSendRealPush: (moment: "morning_wake" | "morning_plan" | "ddl_nudge" | "bedtime") => Promise<{
    delivered: Array<{ channel: string; ok: boolean; detail: string }>;
  }>;
}

export function NotificationFlowDrawer({
  open,
  initialStage = 4,
  profile,
  tonightPlan,
  tonightCapsule,
  latestWakeTime,
  notifications,
  onClose,
  onSimulateWake,
  onSelectTonightPlan,
  onScheduleDdlToday,
  onCompleteWinddown,
  onSendRealPush,
}: NotificationFlowDrawerProps) {
  const [stage, setStage] = useState<1 | 2 | 3 | 4>(initialStage);
  const [selectedReasonId, setSelectedReasonId] = useState(tonightPlan.reasonId);
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const [showBlockerChips, setShowBlockerChips] = useState(false);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const [suppressedUntil, setSuppressedUntil] = useState<{
    snoozedUntil?: string | null;
    leisureAllowanceUntil?: string | null;
  }>({});
  const [optimisticUntil, setOptimisticUntil] = useState<{
    kind: "leisure" | "snooze";
    untilMs: number;
    basePlanUpdatedAt: string;
  } | null>(null);
  const [breathingOpen, setBreathingOpen] = useState(false);
  const [breathElapsedSec, setBreathElapsedSec] = useState(0);
  const [breathAnimReady, setBreathAnimReady] = useState(false);
  const [busy, setBusy] = useState(false);

  const snoozeSecondsLeft = (() => {
    if (tonightPlan.completed) return null;
    if (
      tonightPlan.snoozedUntil &&
      tonightPlan.snoozedUntil !== suppressedUntil.snoozedUntil
    ) {
      return computeRemainingSecondsFromIso(tonightPlan.snoozedUntil, nowMs);
    }
    if (
      optimisticUntil?.kind === "snooze" &&
      tonightPlan.updatedAt === optimisticUntil.basePlanUpdatedAt
    ) {
      return Math.max(0, Math.ceil((optimisticUntil.untilMs - nowMs) / 1000));
    }
    return null;
  })();

  const leisureSecondsLeft = (() => {
    if (tonightPlan.completed) return null;
    if (
      tonightPlan.leisureAllowanceUntil &&
      tonightPlan.leisureAllowanceUntil !== suppressedUntil.leisureAllowanceUntil
    ) {
      return computeRemainingSecondsFromIso(tonightPlan.leisureAllowanceUntil, nowMs);
    }
    if (
      optimisticUntil?.kind === "leisure" &&
      tonightPlan.updatedAt === optimisticUntil.basePlanUpdatedAt
    ) {
      return Math.max(0, Math.ceil((optimisticUntil.untilMs - nowMs) / 1000));
    }
    return null;
  })();

  const countdownActive =
    (snoozeSecondsLeft !== null && snoozeSecondsLeft > 0) ||
    (leisureSecondsLeft !== null && leisureSecondsLeft > 0);

  useEffect(() => {
    if (!open) return;
    const syncOnce = window.setTimeout(() => setNowMs(Date.now()), 0);
    if (!countdownActive) {
      return () => window.clearTimeout(syncOnce);
    }
    const timer = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => {
      window.clearTimeout(syncOnce);
      window.clearInterval(timer);
    };
  }, [open, countdownActive, tonightPlan.snoozedUntil, tonightPlan.leisureAllowanceUntil]);

  useEffect(() => {
    if (!breathingOpen) return;
    const kick = window.setTimeout(() => setBreathAnimReady(true), 40);
    const timer = window.setInterval(() => {
      setBreathElapsedSec((prev) =>
        prev < BREATH_TOTAL_SECONDS ? prev + 1 : BREATH_TOTAL_SECONDS,
      );
    }, 1000);
    return () => {
      window.clearTimeout(kick);
      window.clearInterval(timer);
    };
  }, [breathingOpen]);

  const reasonOptions = notifications.morningPlanPrompt.reasons;
  const activeReason =
    reasonOptions.find((r) => r.id === selectedReasonId) ?? reasonOptions[0];

  const handleBrowserNotify = async (title: string, body: string) => {
    if (typeof window !== "undefined" && "Notification" in window) {
      if (Notification.permission === "default") {
        await Notification.requestPermission();
      }
      if (Notification.permission === "granted") {
        new Notification(title, { body });
      }
    }
  };

  const triggerExternalPush = async (
    moment: "morning_wake" | "morning_plan" | "ddl_nudge" | "bedtime",
    title: string,
    body: string,
  ) => {
    setBusy(true);
    setStatusNotice(null);
    try {
      await handleBrowserNotify(title, body);
      const res = await onSendRealPush(moment);
      setStatusNotice(
        res.delivered
          .map((d) => `${formatPushChannelLabel(d.channel)}：${d.detail}`)
          .join(" | "),
      );
    } finally {
      setBusy(false);
    }
  };

  const stageTabs = [
    { id: 1 as const, label: "晨起" },
    { id: 2 as const, label: "定今晚" },
    { id: 3 as const, label: "待办" },
    { id: 4 as const, label: "睡前" },
  ];

  return (
    <Sheet open={open} onClose={onClose} testId="notification-flow-drawer">
      <SheetPanel testId="flow-panel">
        <SheetHeader title="消息预览" onClose={onClose} />

        <div className="mt-3 grid grid-cols-4 gap-1.5">
          {stageTabs.map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => {
                setStage(tab.id);
                setStatusNotice(null);
              }}
              data-testid={`flow-stage-btn-${tab.id}`}
              className={`chip h-9 min-h-0 justify-center px-1 text-xs ${
                stage === tab.id ? "chip-on" : ""
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        {/* 晨起 */}
        {stage === 1 && (
          <div className="anim-rise mt-4 space-y-3" data-testid="flow-stage-1">
            <div className="card-sub p-3.5">
              <div className="faint flex items-center justify-between text-xs">
                <span className="inline-flex items-center gap-1">
                  <Watch className="h-3.5 w-3.5" />
                  <span>{notifications.morningWake.sourceLabel}</span>
                </span>
                <span>{latestWakeTime || profile.wakeTimeTarget || "07:30"}</span>
              </div>
              <p className="mt-2 text-sm font-semibold">{notifications.morningWake.title}</p>
              <p className="muted mt-1 text-xs leading-relaxed">{notifications.morningWake.body}</p>
            </div>

            <div className="space-y-1.5">
              <p className="muted text-xs font-medium">模拟不同的昨晚</p>
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    setBusy(true);
                    try {
                      await onSimulateWake({
                        brand: "apple_watch",
                        perceivedQuality: "good",
                        yesterdayActionCompleted: true,
                      });
                    } finally {
                      setBusy(false);
                    }
                  }}
                  data-testid="sim-wake-good-btn"
                  className="chip h-auto min-h-[38px] whitespace-normal"
                >
                  睡得很好
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    setBusy(true);
                    try {
                      await onSimulateWake({
                        brand: "xiaomi_band",
                        perceivedQuality: "suboptimal",
                        yesterdayActionCompleted: true,
                      });
                    } finally {
                      setBusy(false);
                    }
                  }}
                  data-testid="sim-wake-effort-btn"
                  className="chip h-auto min-h-[38px] whitespace-normal"
                >
                  睡晚了但收尾了
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    setBusy(true);
                    try {
                      await onSimulateWake({
                        brand: "huawei_band",
                        perceivedQuality: "suboptimal",
                        yesterdayActionCompleted: false,
                      });
                    } finally {
                      setBusy(false);
                    }
                  }}
                  data-testid="sim-wake-experience-btn"
                  className="chip h-auto min-h-[38px] whitespace-normal"
                >
                  晚睡没收尾
                </button>
              </div>
            </div>

            <button
              type="button"
              onClick={() =>
                triggerExternalPush(
                  "morning_wake",
                  notifications.morningWake.title,
                  notifications.morningWake.body,
                )
              }
              className="btn btn-outline w-full"
            >
              <Bell className="h-3.5 w-3.5" />
              <span>发一条测试通知</span>
            </button>
          </div>
        )}

        {/* 定今晚 */}
        {stage === 2 && (
          <div className="anim-rise mt-4 space-y-3" data-testid="flow-stage-2">
            <div className="card-sub p-3.5">
              <p className="text-sm font-semibold">{notifications.morningPlanPrompt.title}</p>
              <p className="muted mt-1 text-xs">{notifications.morningPlanPrompt.body}</p>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {reasonOptions.map((r) => (
                <button
                  key={r.id}
                  type="button"
                  onClick={() => setSelectedReasonId(r.id)}
                  className={`chip ${activeReason?.id === r.id ? "chip-on" : ""}`}
                >
                  {r.shortLabel}
                </button>
              ))}
            </div>

            <div className="space-y-1.5">
              {activeReason?.actions.map((act) => {
                const isChosen =
                  tonightPlan.reasonId === activeReason.id && tonightPlan.actionId === act.id;
                return (
                  <button
                    key={act.id}
                    type="button"
                    onClick={async () => {
                      await onSelectTonightPlan(activeReason.id, act.id);
                      setStatusNotice(`今晚就做：${act.label}`);
                    }}
                    className={`chip h-auto min-h-[38px] w-full justify-between py-1.5 ${
                      isChosen ? "chip-on" : ""
                    }`}
                  >
                    <span className="min-w-0 whitespace-normal break-words">{act.label}</span>
                    {isChosen && <Check className="h-3.5 w-3.5 shrink-0" />}
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* 待办提醒 */}
        {stage === 3 && (
          <div className="anim-rise mt-4 space-y-3" data-testid="flow-stage-3">
            <div className="card-sub p-3.5">
              <div className="faint flex items-center gap-1.5 text-xs">
                <Calendar className="h-3.5 w-3.5" />
                <span>待办提醒</span>
              </div>
              <p className="mt-2 text-sm font-semibold">{notifications.ddlNudge.title}</p>
              <p className="muted mt-1 text-xs leading-relaxed">{notifications.ddlNudge.body}</p>
            </div>

            {notifications.ddlNudge.hasUrgent && notifications.ddlNudge.ddlId && (
              <button
                type="button"
                onClick={async () => {
                  await onScheduleDdlToday(notifications.ddlNudge.ddlId!);
                  setStatusNotice("已排到今天");
                }}
                className="btn btn-primary w-full"
              >
                今天先做一点
              </button>
            )}
          </div>
        )}

        {/* 睡前 */}
        {stage === 4 && (() => {
          const breathPhase = describeBreathPhase(breathElapsedSec);
          const breathRemain = Math.max(0, BREATH_TOTAL_SECONDS - breathElapsedSec);
          const adaptive = notifications.adaptiveWindow;
          return (
          <div className="anim-rise mt-4 space-y-3" data-testid="flow-stage-4">
            <div className="card-sub p-4">
              <div className="faint flex flex-wrap items-center justify-between gap-1.5 text-xs">
                <span className="inline-flex items-center gap-1">
                  <Moon className="h-3.5 w-3.5 shrink-0" />
                  <span>{profile.windDownTime} · 该收尾了</span>
                </span>
                <span className="min-w-0 truncate">{notifications.bedtimeCompanion.channelsSummary}</span>
              </div>

              <h4 className="mt-2.5 text-base font-semibold leading-snug">
                {notifications.bedtimeCompanion.title}
              </h4>

              {adaptive?.isSteppingStone && (
                <p
                  className="mt-2 rounded-lg px-2.5 py-1 text-xs"
                  style={{ background: "var(--green-soft)", color: "var(--green-text)" }}
                >
                  {adaptive.coachCopy}
                </p>
              )}

              <div
                className="mt-3 rounded-xl border p-3 text-sm font-medium break-words"
                style={{ background: "var(--green-soft)", borderColor: "transparent", color: "var(--green-text)" }}
              >
                早上说好的：{notifications.bedtimeCompanion.actionLabel}
              </div>

              {tonightCapsule && !tonightCapsule.unsealedAt && (
                <div
                  className="mt-2 inline-flex max-w-full items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs"
                  style={{ background: "var(--amber-soft)", color: "var(--amber-text)" }}
                >
                  <Gift className="h-3.5 w-3.5 shrink-0" />
                  <span className="truncate">明早拆：{tonightCapsule.shortTag}</span>
                </div>
              )}

              <div className="muted mt-3 space-y-1.5 text-xs leading-relaxed">
                <p>{notifications.bedtimeCompanion.regretLine}</p>
              </div>
            </div>

            {/* 15 秒慢呼吸 */}
            <div
              className="rounded-2xl border"
              style={{ background: "var(--amber-soft)", borderColor: "var(--amber-border)" }}
            >
              <button
                type="button"
                data-testid="breathing-ramp-toggle"
                aria-expanded={breathingOpen}
                onClick={() => {
                  if (breathingOpen) {
                    setBreathingOpen(false);
                    setBreathAnimReady(false);
                    setBreathElapsedSec(0);
                  } else {
                    setBreathElapsedSec(0);
                    setBreathAnimReady(false);
                    setBreathingOpen(true);
                  }
                }}
                className="flex min-h-[48px] w-full items-center justify-between gap-2.5 px-3.5 py-2.5 text-left"
              >
                <span className="flex min-w-0 flex-1 items-center gap-2.5">
                  <span
                    className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full"
                    style={{ background: "var(--amber-border)", color: "var(--amber-text)" }}
                  >
                    <Wind className="h-3.5 w-3.5" />
                  </span>
                  <span className="min-w-0 flex-1 text-xs font-semibold leading-snug break-words">
                    先做 15 秒慢呼吸
                  </span>
                </span>
                <span
                  className="badge shrink-0 font-medium"
                  style={{ background: "var(--amber-border)", color: "var(--amber-text)" }}
                >
                  {breathingOpen ? "收起" : "开始"}
                </span>
              </button>

              {breathingOpen && (
                <div
                  data-testid="breathing-ramp-panel"
                  className="anim-rise flex flex-col items-center border-t px-3 py-4 text-center"
                  style={{ borderColor: "var(--amber-border)" }}
                >
                  <div className="flex h-32 w-full items-center justify-center">
                    <div
                      style={{
                        transform: `scale(${breathAnimReady ? breathPhase.scale : 0.88})`,
                        transitionProperty: "transform, opacity, box-shadow",
                        transitionDuration: `${breathPhase.durationMs}ms`,
                        transitionTimingFunction: "ease-in-out",
                      }}
                      className="flex h-24 w-24 flex-col items-center justify-center rounded-full border px-2"
                      style={{
                        borderColor: "var(--amber-border)",
                        background: "var(--bg-elevated)",
                        color: "var(--amber-text)",
                        boxShadow: breathPhase.holdGlow ? "0 0 24px rgba(212,167,106,0.35)" : "none",
                      }}
                    >
                      <span className="text-xs font-semibold leading-tight break-words">
                        {breathPhase.label}
                      </span>
                      <span className="mt-0.5 text-xs opacity-80">
                        {breathPhase.done ? "" : `${breathRemain}s`}
                      </span>
                    </div>
                  </div>

                  <div className="mt-2.5 flex flex-wrap items-center justify-center gap-3 text-xs">
                    {breathPhase.done && (
                      <button
                        type="button"
                        onClick={() => {
                          setBreathAnimReady(false);
                          setBreathElapsedSec(0);
                          window.setTimeout(() => setBreathAnimReady(true), 40);
                        }}
                        className="underline underline-offset-2 opacity-85"
                      >
                        再来一轮
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setBreathingOpen(false);
                        setBreathAnimReady(false);
                        setBreathElapsedSec(0);
                      }}
                      className="underline underline-offset-2 opacity-75"
                    >
                      跳过
                    </button>
                  </div>
                </div>
              )}
            </div>

            {leisureSecondsLeft !== null && leisureSecondsLeft > 0 && (
              <div
                data-testid="leisure-countdown-banner"
                className="banner banner-amber anim-pop"
              >
                <span>
                  放心玩到 {String(Math.floor(leisureSecondsLeft / 60)).padStart(2, "0")}
                  :{String(leisureSecondsLeft % 60).padStart(2, "0")}
                </span>
              </div>
            )}

            {snoozeSecondsLeft !== null && snoozeSecondsLeft > 0 && (
              <div
                data-testid="snooze-countdown-banner"
                className="banner banner-amber anim-pop"
              >
                <span>
                  缓冲 {String(Math.floor(snoozeSecondsLeft / 60)).padStart(2, "0")}
                  :{String(snoozeSecondsLeft % 60).padStart(2, "0")}，慢慢收尾就好
                </span>
              </div>
            )}

            <div className="space-y-2">
              <button
                type="button"
                disabled={busy}
                onClick={async () => {
                  setBusy(true);
                  setShowBlockerChips(false);
                  try {
                    const res = await onCompleteWinddown({ action: "complete" });
                    setSuppressedUntil({
                      snoozedUntil: tonightPlan.snoozedUntil,
                      leisureAllowanceUntil: tonightPlan.leisureAllowanceUntil,
                    });
                    setOptimisticUntil(null);
                    setNowMs(Date.now());
                    setStatusNotice(res.message || "今晚收尾完成");
                  } finally {
                    setBusy(false);
                  }
                }}
                data-testid="complete-winddown-yes-btn"
                className="btn btn-primary min-h-[44px] w-full text-sm"
              >
                完成了，去睡
              </button>

              <button
                type="button"
                disabled={busy}
                onClick={async () => {
                  setBusy(true);
                  setShowBlockerChips(false);
                  try {
                    const res = await onCompleteWinddown({ action: "guilt_free_20m" });
                    const parsedRes = res.leisureAllowanceUntil
                      ? Date.parse(res.leisureAllowanceUntil)
                      : Number.NaN;
                    const untilMs = Number.isFinite(parsedRes)
                      ? parsedRes
                      : Date.now() + 20 * 60 * 1000;
                    setSuppressedUntil({ snoozedUntil: tonightPlan.snoozedUntil });
                    setOptimisticUntil({
                      kind: "leisure",
                      untilMs,
                      basePlanUpdatedAt: tonightPlan.updatedAt,
                    });
                    setNowMs(Date.now());
                    setStatusNotice(
                      res.message || "这 20 分钟属于你，不算熬夜",
                    );
                  } finally {
                    setBusy(false);
                  }
                }}
                data-testid="guilt-free-20m-btn"
                className="btn btn-amber w-full"
              >
                <Coffee className="h-3.5 w-3.5 shrink-0" />
                <span>先玩 20 分钟</span>
              </button>

              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    setBusy(true);
                    setShowBlockerChips(false);
                    try {
                      const res = await onCompleteWinddown({ action: "snooze_10m" });
                      setSuppressedUntil({
                        leisureAllowanceUntil: tonightPlan.leisureAllowanceUntil,
                      });
                      setOptimisticUntil({
                        kind: "snooze",
                        untilMs: Date.now() + 10 * 60 * 1000,
                        basePlanUpdatedAt: tonightPlan.updatedAt,
                      });
                      setNowMs(Date.now());
                      setStatusNotice(res.message || "留了 10 分钟缓冲");
                    } finally {
                      setBusy(false);
                    }
                  }}
                  data-testid="snooze-winddown-btn"
                  className="btn btn-outline"
                >
                  再给我 10 分钟
                </button>

                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    setBusy(true);
                    try {
                      const res = await onCompleteWinddown({ action: "experience" });
                      setSuppressedUntil({
                        snoozedUntil: tonightPlan.snoozedUntil,
                        leisureAllowanceUntil: tonightPlan.leisureAllowanceUntil,
                      });
                      setOptimisticUntil(null);
                      setNowMs(Date.now());
                      setShowBlockerChips(true);
                      setStatusNotice(res.message || "记了一次经验");
                    } finally {
                      setBusy(false);
                    }
                  }}
                  data-testid="complete-winddown-exp-btn"
                  className="btn btn-outline"
                >
                  今天没收尾
                </button>
              </div>
            </div>

            {showBlockerChips && (
              <div
                data-testid="experience-blocker-picker"
                className="card-sub anim-rise space-y-2 p-3"
              >
                <p className="muted text-xs">今晚卡在哪了？选一个，明天会提前准备</p>
                <div className="flex flex-wrap gap-1.5">
                  {(
                    [
                      { id: "ddl_sudden", label: "突发作业" },
                      { id: "phone_hook", label: "手机停不下来" },
                      { id: "dorm_or_mood", label: "心情或环境影响" },
                      { id: "revenge_play", label: "就想再玩会儿" },
                    ] as const
                  ).map((chip) => (
                    <button
                      key={chip.id}
                      type="button"
                      disabled={busy}
                      data-testid={`blocker-chip-${chip.id}`}
                      onClick={async () => {
                        setBusy(true);
                        try {
                          const res = await onCompleteWinddown({
                            action: "experience",
                            experienceBlocker: chip.id,
                          });
                          setShowBlockerChips(false);
                          setStatusNotice(res.message || "记下了，明天换个更顺手的动作");
                        } finally {
                          setBusy(false);
                        }
                      }}
                      className="chip"
                    >
                      {chip.label}
                    </button>
                  ))}
                </div>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-2 pt-1 text-xs">
              <button
                type="button"
                onClick={() =>
                  triggerExternalPush(
                    "bedtime",
                    notifications.bedtimeCompanion.title,
                    `${notifications.bedtimeCompanion.actionLabel} - ${notifications.bedtimeCompanion.wishLine}`,
                  )
                }
                className="faint inline-flex items-center gap-1 underline underline-offset-2"
              >
                <Bell className="h-3.5 w-3.5" />
                <span>发测试通知</span>
              </button>

              <a
                href="/api/sleep-app/push/alarm.ics"
                download="sleep-bedtime-reminder.ics"
                className="faint inline-flex items-center gap-1 underline underline-offset-2"
              >
                <Download className="h-3.5 w-3.5" />
                <span>导出闹钟 (.ics)</span>
              </a>
            </div>
          </div>
          );
        })()}

        {statusNotice && (
          <div
            data-testid="flow-status-notice"
            className="banner banner-success anim-pop mt-3"
          >
            <span className="min-w-0 break-words">{statusNotice}</span>
          </div>
        )}
      </SheetPanel>
    </Sheet>
  );
}
