import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import { getSleepCycleDateStr } from "@/lib/sleep-app/psychology-loop";
import {createDefaultReasonPresets,createFreshSleepAppState,createInitialSleepAppState} from "@/lib/sleep-app/seed";
import type { ReasonPreset,SleepAppState } from "@/lib/sleep-app/types";
import {DEFAULT_USER_ID} from "./visitor";
const LEGACY_GUILT_COPY_RE = /\u540e\u6094|\u62a5\u590d\u6027/;
const LEGACY_PREACHY_REGRET_HINTS = new Set<string>([
  "之前赶工通宵后第二天上课基本都在补觉，今晚写到收尾线就先保存去睡好吗？",
  "之前躺着越刷越清醒，闭眼已经凌晨一点多了，今晚把手机放远一点好吗？",
]);
const FALLBACK_GENTLE_REGRET_HINT =
  "今晚状态变了也没关系，先留 20 分钟放松、做完小动作，或者先积累经验都由你决定。";

function isIsoExpired(isoValue: string | null | undefined, nowMs: number): boolean {
  if (!isoValue) return false;
  const parsed = Date.parse(isoValue);
  return !Number.isFinite(parsed) || parsed <= nowMs;
}

export function sanitizeLoadedSleepAppState(
  state: SleepAppState,
  now = new Date(),
): SleepAppState {
  const nowMs = now.getTime();
  const snoozeExpired = isIsoExpired(state.tonightPlan?.snoozedUntil, nowMs);
  const allowanceExpired = isIsoExpired(state.tonightPlan?.leisureAllowanceUntil, nowMs);

  let presetsChanged = false;
  let nextPresets = state.reasonPresets;

  if (Array.isArray(state.reasonPresets)) {
    let defaultById: Map<string, ReasonPreset> | null = null;
    const mapped = state.reasonPresets.map((preset) => {
      const labelNeedsFix =
        typeof preset.label === "string" && LEGACY_GUILT_COPY_RE.test(preset.label);
      const shortNeedsFix =
        typeof preset.shortLabel === "string" && LEGACY_GUILT_COPY_RE.test(preset.shortLabel);
      const hintNeedsFix =
        typeof preset.regretHint === "string" &&
        (LEGACY_GUILT_COPY_RE.test(preset.regretHint) ||
          LEGACY_PREACHY_REGRET_HINTS.has(preset.regretHint));

      if (!labelNeedsFix && !shortNeedsFix && !hintNeedsFix) {
        return preset;
      }

      if (!defaultById) {
        defaultById = new Map(createDefaultReasonPresets().map((item) => [item.id, item]));
      }
      const def = defaultById.get(preset.id);
      presetsChanged = true;
      return {
        ...preset,
        label: labelNeedsFix ? def?.label ?? "白天太满，晚上想留点纯属自己的时间" : preset.label,
        shortLabel: shortNeedsFix ? def?.shortLabel ?? "想留点自己时间" : preset.shortLabel,
        regretHint: hintNeedsFix ? def?.regretHint ?? FALLBACK_GENTLE_REGRET_HINT : preset.regretHint,
      };
    });
    if (presetsChanged) {
      nextPresets = mapped;
    }
  }

  if (!snoozeExpired && !allowanceExpired && !presetsChanged) {
    return state;
  }

  return {
    ...state,
    reasonPresets: nextPresets,
    tonightPlan:
      snoozeExpired || allowanceExpired
        ? {
            ...state.tonightPlan,
            snoozedUntil: snoozeExpired ? null : state.tonightPlan.snoozedUntil ?? null,
            leisureAllowanceUntil: allowanceExpired
              ? null
              : state.tonightPlan.leisureAllowanceUntil ?? null,
          }
        : state.tonightPlan,
    updatedAt: now.toISOString(),
  };
}

export function rollStateToTodayIfNeeded(state: SleepAppState, now = new Date()): SleepAppState {
  const sanitized = sanitizeLoadedSleepAppState(state, now);
  const todayStr = getShanghaiDateStr(now);
  const currentSleepCycleDate = getSleepCycleDateStr(now);

  const tonightCapsule = sanitized.tonightCapsule ?? null;
  const pendingCapsule = sanitized.pendingMorningCapsule ?? null;
  const capsuleCrossedCycle = Boolean(
    tonightCapsule && tonightCapsule.date < currentSleepCycleDate,
  );
  const shouldPromoteTonightCapsule = Boolean(
    capsuleCrossedCycle && tonightCapsule && !tonightCapsule.unsealedAt,
  );

  if (sanitized.tonightPlan.date === todayStr) {
    if (!capsuleCrossedCycle) {
      return sanitized;
    }
    return {
      ...sanitized,
      tonightCapsule: null,
      pendingMorningCapsule: shouldPromoteTonightCapsule ? tonightCapsule : pendingCapsule,
      updatedAt: now.toISOString(),
    };
  }

  // Day rolled over: only promote tonightCapsule once the 05:00 Asia/Shanghai sleep-cycle cutoff has passed
  const nextTonightCapsule = capsuleCrossedCycle ? null : tonightCapsule;
  const nextPendingCapsule = shouldPromoteTonightCapsule
    ? tonightCapsule
    : pendingCapsule && !pendingCapsule.unsealedAt
      ? pendingCapsule
      : null;

  return {
    ...sanitized,
    ddlItems: sanitized.ddlItems.map(item => item.scheduledToday ? { ...item, scheduledToday: false,scheduledAt:undefined,scheduledForDate:undefined } : item),
    tonightPlan: {
      ...sanitized.tonightPlan,
      date: todayStr,
      completed: false,
      completedAt: null,
      snoozedUntil: null,
      leisureAllowanceUntil: null,
      updatedAt: now.toISOString(),
    },
    tonightCapsule: nextTonightCapsule,
    pendingMorningCapsule: nextPendingCapsule,
    updatedAt: now.toISOString(),
  };
}


const native = () => (window as any).WananNative;
let state: SleepAppState | null = null;
let lastRaw = "";
const localKey = "wanan_cn_state_v1";

function load(): SleepAppState {
  try {
    const raw = native()?.loadState?.() || localStorage.getItem(localKey);
    lastRaw=raw||"";
    const parsed = raw ? JSON.parse(raw) : null;
    if(parsed?.widgetDraft && Array.isArray(parsed.ddlItems) && !parsed.profile){
      const fresh=createFreshSleepAppState(DEFAULT_USER_ID,new Date(),createInitialSleepAppState(DEFAULT_USER_ID));
      fresh.ddlItems=parsed.ddlItems;
      persist(fresh);return fresh;
    }
    if (parsed?.profile && Array.isArray(parsed.calendarDays) && Array.isArray(parsed.ddlItems) && Array.isArray(parsed.reasonPresets) && parsed.tonightPlan && parsed.latestWakeEvent) return {...parsed,profile:{...parsed.profile,navScheme:"dots"}};
  } catch { /* Keep initial content available when a stored draft cannot be parsed. */ }
  return createFreshSleepAppState(DEFAULT_USER_ID,new Date(),createInitialSleepAppState(DEFAULT_USER_ID));
}
function persist(next: SleepAppState) {
  const json = JSON.stringify(next);
  if (native()) {
    if (native().saveState(json,lastRaw) !== true) { refreshLocalState();window.dispatchEvent(new Event("wanan-records-changed"));throw new Error("记录刚有更新，请再操作一次。"); }
  } else localStorage.setItem(localKey, json);
  state = next;
  lastRaw=json;
}
export function refreshLocalState() { state = load(); }
export async function getSleepAppState(userId: string, now = new Date()): Promise<SleepAppState> {
  if (!state) { state = load(); if (!native()?.loadState?.()) persist(state); }
  const next = rollStateToTodayIfNeeded(state, now);
  if (next !== state) persist(next);
  return next;
}
export async function updateSleepAppState(userId: string, updater: (current: SleepAppState) => SleepAppState, now = new Date()) {
  const current = await getSleepAppState(userId, now);
  const next = updater(JSON.parse(JSON.stringify(current)));
  next.updatedAt = now.toISOString();
  persist(next);
  return next;
}
export async function resetSleepAppState(userId: string, now = new Date()) {
  const next = createInitialSleepAppState(userId, now);persist(next);return next;
}
export async function startFreshSleepAppState(userId: string, now = new Date()) {
  const current = await getSleepAppState(userId, now);
  const next = createFreshSleepAppState(userId, now, current);persist(next);return next;
}
