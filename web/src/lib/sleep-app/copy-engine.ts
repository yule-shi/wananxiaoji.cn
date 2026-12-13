import {displayTitle,needsReview} from "./import-review";
import {isCourse} from "./early-classes";
import { getShanghaiDateStr, getShanghaiHourMinute } from "@/lib/sleep-metrics";
import {
  computeAdaptiveSleepWindow,
  computePersonalBodyFeelProof,
} from "./psychology-loop";
import type {
  AppDdlItem,
  BedtimeCompanionNotification,
  DdlNudgeNotification,
  ExperienceBlockerId,
  MorningPlanPromptNotification,
  MorningWakeNotification,
  ReasonPreset,
  SleepAppNotificationsBundle,
  SleepAppState,
  SleepDayRecord,
  StayUpReasonId,
  TonightPlan,
  WakeEventSummary,
  WearableSource,
} from "./types";

export const BLOCKER_TO_REASON_MAP: Record<ExperienceBlockerId, StayUpReasonId> = {
  ddl_sudden: "ddl_rush",
  phone_hook: "busy_phone",
  dorm_or_mood: "low_mood",
  revenge_play: "depleted_revenge",
};

export const BLOCKER_LABELS: Record<ExperienceBlockerId, string> = {
  ddl_sudden: "突发作业",
  phone_hook: "手机停不下来",
  dorm_or_mood: "心情或环境影响",
  revenge_play: "就想再玩会儿",
};

export const WEARABLE_LABELS: Record<WearableSource, string> = {
  apple_watch: "Apple Watch",
  xiaomi_band: "小米运动健康",
  huawei_band: "华为手环",
  phone_wakeup: "手机起床感知",
};

export function formatWearableLabel(source: WearableSource): string {
  return WEARABLE_LABELS[source] || "手表手环";
}

const PUSH_CHANNEL_LABELS: Record<string, string> = {
  browser_pwa: "浏览器弹窗",
  bark: "Bark",
  ntfy: "ntfy",
  preview: "站内预览",
};

export function formatPushChannelLabel(channel: string): string {
  return PUSH_CHANNEL_LABELS[channel] || "设备提醒";
}

export function buildCalendarCellStatus(record: Pick<SleepDayRecord, "actionCompleted">): string {
  return record.actionCompleted ? "已完成收尾" : "记了一次经验";
}

export function buildMorningWakeMessage(record: SleepDayRecord): MorningWakeNotification {
  const sourceLabel = formatWearableLabel(record.wearableSource);

  if (record.sleepQuality === "good") {
    const extraEffort = record.actionCompleted ? `昨晚也做到了「${record.actionLabel}」。` : "";
    return {
      title: `早安，昨晚睡得很好`,
      body: `睡得不错。${extraEffort}今天按自己的节奏来。`,
      badgeText: "睡得好",
      sourceLabel,
      tone: "praise_sleep",
    };
  }

  if (record.actionCompleted) {
    return {
      title: `早安，昨晚做到了`,
      body: `虽然睡得晚了些，你还是完成了「${record.actionLabel}」。睡前肯为自己收尾，很棒。`,
      badgeText: "做到了",
      sourceLabel,
      tone: "praise_effort",
    };
  }

  return {
    title: `早安，今天继续`,
    body: `昨晚睡得晚了些，没关系，记下这次经验就好，今天不着急。`,
    badgeText: "经验 +1",
    sourceLabel,
    tone: "experience",
  };
}

export function buildWakeSummaryFromRecord(record: SleepDayRecord): WakeEventSummary {
  const msg = buildMorningWakeMessage(record);
  return {
    date: record.date,
    wakeTime: record.wakeTime,
    bedtime: record.bedtime,
    isEarlySleep: record.isEarlySleep,
    sleepQuality: record.sleepQuality,
    wearableSource: record.wearableSource,
    sourceDeviceLabel: formatWearableLabel(record.wearableSource),
    yesterdayActionLabel: record.actionLabel,
    yesterdayActionCompleted: record.actionCompleted,
    headline: msg.title,
    supportingCopy: msg.body,
    achievementTag: msg.badgeText,
    morningEnergy: record.morningEnergy ?? null,
  };
}

export function formatDueRelativeLabel(dueAtIso: string, now = new Date()): string {
  const dueMs = Date.parse(dueAtIso);
  if (!Number.isFinite(dueMs)) return "截止时间待确认";
  const nowDate = getShanghaiDateStr(now);
  const dueDate = getShanghaiDateStr(new Date(dueMs));
  const { hour, minute } = getShanghaiHourMinute(new Date(dueMs));
  const hhmm = `${String(hour).padStart(2, "0")}:${String(minute).padStart(2, "0")}`;

  const dayDiff = Math.round(
    (Date.parse(`${dueDate}T00:00:00+08:00`) - Date.parse(`${nowDate}T00:00:00+08:00`)) /
      (24 * 3600 * 1000),
  );
  if (dayDiff < 0) return `${dueDate.slice(5)} ${hhmm}`;
  if (dayDiff === 0) return `今天 ${hhmm}`;
  if (dayDiff === 1) return `明天 ${hhmm}`;
  if (dayDiff === 2) return `后天 ${hhmm}`;
  return `${dueDate.slice(5)} ${hhmm}`;
}

export function buildDdlProactivePrompt(
  ddlItems: AppDdlItem[],
  now = new Date(),
): DdlNudgeNotification {
  const nowMs = now.getTime();
  const horizonMs = nowMs + 7 * 24 * 3600 * 1000;

  const urgentUnscheduled = ddlItems
    .filter((item) => !needsReview(item)&&!isCourse(item)&&!item.completed && !item.hidden && !item.sourceMissing && !item.scheduledToday)
    .map((item) => ({ item, dueMs: Date.parse(item.dueAt) }))
    .filter(({ dueMs }) => Number.isFinite(dueMs) && dueMs >= nowMs && dueMs <= horizonMs)
    .sort((a, b) => a.dueMs - b.dueMs);

  if (urgentUnscheduled.length === 0) {
    return {
      hasUrgent: false,
      title: "近期没有临期待办",
      body: "这两天没有要紧的截止，照自己的节奏走就好。",
      ddlId: null,
      ddlTitle: null,
      dueLabel: null,
    };
  }

  const nearest = urgentUnscheduled[0].item;
  const dueLabel = formatDueRelativeLabel(nearest.dueAt, now);

  return {
    hasUrgent: true,
    title: `「${displayTitle(nearest)}」${dueLabel}${nearest.kind==="exam"||nearest.kind==="reservation"?"开始":"截止"}`,
    body: "先排到今天做一点，晚上能轻松不少。",
    ddlId: nearest.id,
    ddlTitle: displayTitle(nearest),
    dueLabel,
  };
}

export function buildBedtimeCompanionCopy(
  tonightPlan: TonightPlan,
  presets: ReasonPreset[],
  windDownTime: string,
  channelsSummary: string,
  hasRecentLateNight = true,
): BedtimeCompanionNotification {
  const matchedPreset = presets.find((p) => p.id === tonightPlan.reasonId) ?? presets[0];
  const reasonLabel = matchedPreset ? matchedPreset.label : "晚上容易晚睡的情况";
  const regretLine = hasRecentLateNight
    ? matchedPreset?.regretHint ||
      "状态变了也没关系，收个尾、留 20 分钟放松或者记条经验，都由你决定。"
    : "这几天作息稳住了不少，现在放下手头的事，明早会轻松很多。";

  return {
    title: "来做今晚最后的收尾吧",
    actionLabel: tonightPlan.actionLabel,
    reasonLabel,
    wishLine: `早上说好的「${tonightPlan.actionLabel}」，现在来完成它。`,
    regretLine,
    windDownTime,
    channelsSummary,
  };
}

export function buildAllDailyNotifications(
  state: SleepAppState,
  now = new Date(),
): SleepAppNotificationsBundle {
  const morningSourceRecord: SleepDayRecord = {
    date: state.latestWakeEvent.date,
    bedtime: state.latestWakeEvent.bedtime,
    wakeTime: state.latestWakeEvent.wakeTime,
    isEarlySleep: state.latestWakeEvent.isEarlySleep,
    sleepQuality: state.latestWakeEvent.sleepQuality,
    wearableSource: state.latestWakeEvent.wearableSource,
    reasonId: state.tonightPlan.reasonId,
    actionId: state.tonightPlan.actionId,
    actionLabel: state.latestWakeEvent.yesterdayActionLabel,
    actionShortTag: state.latestWakeEvent.yesterdayActionLabel.slice(0, 6),
    actionCompleted: state.latestWakeEvent.yesterdayActionCompleted,
    statusNote: "",
  };

  const morningWake = buildMorningWakeMessage(morningSourceRecord);

  const recentRecords = state.calendarDays.slice(-5);
  const latestBlocker = [...recentRecords]
    .reverse()
    .find((d) => !d.actionCompleted && d.experienceBlocker)?.experienceBlocker;
  const adaptedFromBlockerLabel = latestBlocker ? BLOCKER_LABELS[latestBlocker] : null;
  const hasRecentLateNight =
    recentRecords.length === 0 || recentRecords.some((d) => !d.isEarlySleep);

  const morningPlanPrompt: MorningPlanPromptNotification = {
    title: "早上好，点一下今晚的小动作",
    body: adaptedFromBlockerLabel
      ? `上次记过「${adaptedFromBlockerLabel}」，对应的动作已放在最前面，点一个就行。`
      : "按最近的情况点一个就行，下午变了随时能改。",
    adaptedFromBlockerLabel,
    reasons: state.reasonPresets,
  };

  const ddlNudge = buildDdlProactivePrompt(state.ddlItems, now);

  const activeChannels: string[] = ["浏览器弹窗"];
  if (typeof state.profile.pushChannels?.barkUrl === "string" && state.profile.pushChannels.barkUrl.trim()) {
    activeChannels.push("Bark");
  }
  if (typeof state.profile.pushChannels?.ntfyTopic === "string" && state.profile.pushChannels.ntfyTopic.trim()) {
    activeChannels.push("ntfy");
  }
  const channelsSummary = activeChannels.join(" / ");

  const bedtimeCompanion = buildBedtimeCompanionCopy(
    state.tonightPlan,
    state.reasonPresets,
    state.profile.windDownTime,
    channelsSummary,
    hasRecentLateNight,
  );

  const adaptiveWindow = computeAdaptiveSleepWindow(
    state.calendarDays,
    state.profile.targetBedtime,
  );
  const personalProof = computePersonalBodyFeelProof(state.calendarDays);

  return {
    morningWake,
    morningPlanPrompt,
    ddlNudge,
    bedtimeCompanion,
    adaptiveWindow,
    personalProof,
  };
}
