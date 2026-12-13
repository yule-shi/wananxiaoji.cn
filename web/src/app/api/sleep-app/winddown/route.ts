import { NextRequest, NextResponse } from "next/server";
import {
  BLOCKER_LABELS,
  BLOCKER_TO_REASON_MAP,
  buildAllDailyNotifications,
  buildCalendarCellStatus,
} from "@/lib/sleep-app/copy-engine";
import {
  computeAdaptiveSleepWindow,
  isBedtimeInGentleWindow,
} from "@/lib/sleep-app/psychology-loop";
import { updateSleepAppState } from "@/lib/sleep-app/store";
import type {
  AdaptiveSleepWindow,
  ExperienceBlockerId,
  ReasonPreset,
  SleepDayRecord,
} from "@/lib/sleep-app/types";
import {
  isBedtimeOnTime,
  isValidHHmm,
  parseOptionalIsoDate,
} from "@/lib/sleep-app/validation";
import { getShanghaiDateStr, getShanghaiHourMinute } from "@/lib/sleep-metrics";
import { attachVisitorCookie, resolveVisitorContext } from "@/lib/visitor";

function isValidBlocker(val: unknown): val is ExperienceBlockerId {
  return (
    val === "ddl_sudden" ||
    val === "phone_hook" ||
    val === "dorm_or_mood" ||
    val === "revenge_play"
  );
}

function prioritizeReasonForBlocker(
  presets: ReasonPreset[],
  blocker: ExperienceBlockerId,
): ReasonPreset[] {
  const targetReasonId = BLOCKER_TO_REASON_MAP[blocker];
  const target = presets.find((p) => p.id === targetReasonId);
  if (!target) return presets;
  return [target, ...presets.filter((p) => p.id !== targetReasonId)];
}

export async function POST(request: NextRequest) {
  const visitor = resolveVisitorContext(request);
  const body = (await request.json().catch(() => ({}))) as {
    action?: "complete" | "experience" | "snooze_10m" | "guilt_free_20m";
    completed?: boolean;
    simulatedBedtime?: string;
    simulatedNowIso?: string;
    experienceBlocker?: ExperienceBlockerId;
    noteOnly?: boolean;
  };

  const now = parseOptionalIsoDate(body.simulatedNowIso) ?? new Date();
  const { hour, minute } = getShanghaiHourMinute(now);
  const currentHHmm = `${String(hour).padStart(2, "0")}:${String(minute).padStart(2, "0")}`;

  if (body.simulatedBedtime !== undefined && !isValidHHmm(body.simulatedBedtime)) {
    return NextResponse.json(
      { ok: false, error: "模拟入睡时间格式无效，请使用 00:00-23:59" },
      { status: 400 },
    );
  }
  const bedtime = isValidHHmm(body.simulatedBedtime) ? body.simulatedBedtime : currentHHmm;
  const todayStr = getShanghaiDateStr(now);

  if (body.action === "snooze_10m") {
    const snoozeUntilIso = new Date(now.getTime() + 10 * 60 * 1000).toISOString();
    const nextState = await updateSleepAppState(
      visitor.userId,
      (current) => ({
        ...current,
        tonightPlan: {
          ...current.tonightPlan,
          snoozedUntil: snoozeUntilIso,
          updatedAt: now.toISOString(),
        },
      }),
      now,
    );
    const response = NextResponse.json({
      ok: true,
      snoozed: true,
      snoozedUntil: snoozeUntilIso,
      message: "好的，先安心收尾手头这 10 分钟，到点再轻轻叫你。",
      state: nextState,
      notifications: buildAllDailyNotifications(nextState, now),
    });
    return attachVisitorCookie(response, visitor);
  }

  if (body.action === "guilt_free_20m") {
    const allowanceUntilIso = new Date(now.getTime() + 20 * 60 * 1000).toISOString();
    const nextState = await updateSleepAppState(
      visitor.userId,
      (current) => ({
        ...current,
        tonightPlan: {
          ...current.tonightPlan,
          leisureAllowanceUntil: allowanceUntilIso,
          updatedAt: now.toISOString(),
        },
      }),
      now,
    );
    const response = NextResponse.json({
      ok: true,
      leisureAllowanceUntil: allowanceUntilIso,
      allowanceMinutes: 20,
      message: "这 20 分钟完全属于你自己，放心玩会儿，不算熬夜违约",
      state: nextState,
      notifications: buildAllDailyNotifications(nextState, now),
    });
    return attachVisitorCookie(response, visitor);
  }

  const blocker = isValidBlocker(body.experienceBlocker) ? body.experienceBlocker : null;
  const isCompleted =
    body.action === "experience" ? false : body.action === "complete" ? true : body.completed !== false;

  let isGentleShiftWin = false;
  let evaluatedWindow: AdaptiveSleepWindow | null = null;

  const nextState = await updateSleepAppState(
    visitor.userId,
    (current) => {
      const existingToday = current.calendarDays.find((d) => d.date === todayStr);
      const others = current.calendarDays.filter((d) => d.date !== todayStr);
      const isEarlySleep = isBedtimeOnTime(bedtime, current.profile.targetBedtime);
      const adaptive = computeAdaptiveSleepWindow(others, current.profile.targetBedtime);
      evaluatedWindow = adaptive;
      isGentleShiftWin =
        isCompleted &&
        adaptive.isSteppingStone &&
        isBedtimeInGentleWindow(bedtime, adaptive.gentleWindowTime);

      const effectiveBlocker = isCompleted
        ? null
        : blocker ?? existingToday?.experienceBlocker ?? null;

      const record: SleepDayRecord = {
        xiaomiDeepMinutes: existingToday?.xiaomiDeepMinutes,
        xiaomiAwakeCount: existingToday?.xiaomiAwakeCount,
        xiaomiStart: existingToday?.xiaomiStart,
        xiaomiEnd: existingToday?.xiaomiEnd,
        xiaomiSleepMinutes: existingToday?.xiaomiSleepMinutes,
        date: todayStr,
        bedtime,
        wakeTime: current.profile.wakeTimeTarget,
        isEarlySleep,
        sleepQuality: isEarlySleep ? "good" : "suboptimal",
        wearableSource: current.profile.wearableBrand,
        reasonId: current.tonightPlan.reasonId,
        actionId: current.tonightPlan.actionId,
        actionLabel: current.tonightPlan.actionLabel,
        actionShortTag: current.tonightPlan.actionShortTag,
        actionCompleted: isCompleted,
        experienceBlocker: effectiveBlocker,
        morningEnergy: current.morningFeels?.[todayStr] ?? existingToday?.morningEnergy ?? null,
        isGentleShiftWin,
        statusNote: buildCalendarCellStatus({ actionCompleted: isCompleted }),
      };

      const calendarDays = [...others, record].sort((a, b) => a.date.localeCompare(b.date));
      const reasonPresets =
        !isCompleted && blocker
          ? prioritizeReasonForBlocker(current.reasonPresets, blocker)
          : current.reasonPresets;

      return {
        ...current,
        reasonPresets,
        tonightPlan: {
          ...current.tonightPlan,
          completed: isCompleted,
          completedAt: isCompleted ? now.toISOString() : null,
          snoozedUntil: null,
          leisureAllowanceUntil: null,
          updatedAt: now.toISOString(),
        },
        calendarDays,
      };
    },
    now,
  );

  const todayRecord = nextState.calendarDays.find((d) => d.date === todayStr);
  const capsuleHint =
    todayRecord?.actionCompleted &&
    nextState.tonightCapsule &&
    !nextState.tonightCapsule.unsealedAt
      ? ` 明早醒来记得拆「${nextState.tonightCapsule.shortTag}」。`
      : "";

  const message = todayRecord?.actionCompleted
    ? isGentleShiftWin && !todayRecord.isEarlySleep
      ? `真棒，你已经完成了「${todayRecord.actionLabel}」，而且今晚顺势前移了一步。放下手机安心睡吧。${capsuleHint}`
      : `真棒，你已经完成了「${todayRecord.actionLabel}」。放下手机安心睡吧。${capsuleHint}`
    : blocker
      ? `记下「${BLOCKER_LABELS[blocker]}」这次经验了，明早会把更顺手的应对动作排在前面。`
      : "没关系，今晚先照顾好自己，我们又积累了一次经验。";

  const response = NextResponse.json({
    ok: true,
    isGentleShiftWin,
    adaptiveWindow: evaluatedWindow,
    message,
    state: nextState,
    notifications: buildAllDailyNotifications(nextState, now),
  });
  return attachVisitorCookie(response, visitor);
}
