"use client";

import { useEffect, useMemo, useState } from "react";
import { Check, ChevronDown, Clock, Coffee, Gift, Moon, Watch } from "lucide-react";
import {
  MORNING_CAPSULE_PRESETS,
  MORNING_ENERGY_OPTIONS,
  computeAdaptiveSleepWindow,
  computePersonalBodyFeelProof,
  getCapsuleMorningPrompt,
} from "@/lib/sleep-app/psychology-loop";
import type {
  AppTheme,
  CampusEvent,
  DdlNudgeNotification,
  MorningEnergyLevel,
  ReasonPreset,
  SleepAppProfile,
  SleepDayRecord,
  TonightCapsuleState,
  TonightPlan,
  WakeEventSummary,
} from "@/lib/sleep-app/types";

import {getShanghaiDateStr} from "@/lib/sleep-metrics";
import {PlanTime, SupportLine, useSupport} from "./SupportLine";
interface TonightHomeViewProps {
  todayEnergy?:MorningEnergyLevel;
  items: import("@/lib/sleep-app/types").AppDdlItem[];
  theme: AppTheme;
  profile: SleepAppProfile;
  reasonPresets: ReasonPreset[];
  tonightPlan: TonightPlan;
  calendarDays: SleepDayRecord[];
  tonightCapsule?: TonightCapsuleState | null;
  pendingMorningCapsule?: TonightCapsuleState | null;
  latestWakeEvent: WakeEventSummary;
  ddlNudge: DdlNudgeNotification;
  earlyClass?: CampusEvent;
  onSaveOwnPlan: (reason:string,action:string)=>Promise<void>;
  onSelectTonightPlan: (reasonId: string, actionId: string) => Promise<void>;
  onSetCapsule: (payload: {
    capsuleId?: string;
    label?: string;
    shortTag?: string;
  }) => Promise<{ ok: boolean; message?: string }>;
  onUnsealCapsule: (
    target?: "pending" | "tonight",
  ) => Promise<{ ok: boolean; message?: string }>;
  onRecordMorningFeel: (energy: MorningEnergyLevel) => Promise<void>;
  onOpenBedtimeModal: () => void;
  onScheduleUrgentDdl: (ddlId: string) => Promise<void>;
  onGoToDdlPage: () => void;
  onStartFresh?: () => Promise<void>;
}

function formatShanghaiHHmm(iso: string | null | undefined): string {
  if (!iso) return "";
  const ms = Date.parse(iso);
  if (!Number.isFinite(ms)) return "";
  const shifted = new Date(ms + 8 * 60 * 60 * 1000);
  const hh = String(shifted.getUTCHours()).padStart(2, "0");
  const mm = String(shifted.getUTCMinutes()).padStart(2, "0");
  return `${hh}:${mm}`;
}

export function TonightHomeView({
  items,todayEnergy,
  profile,
  reasonPresets,
  tonightPlan,
  calendarDays,
  tonightCapsule,
  pendingMorningCapsule,
  latestWakeEvent,
  ddlNudge,
  earlyClass,
  onSaveOwnPlan,
  onSelectTonightPlan,
  onSetCapsule,
  onUnsealCapsule,
  onRecordMorningFeel,
  onOpenBedtimeModal,
  onScheduleUrgentDdl,
  onGoToDdlPage,
  onStartFresh,
}: TonightHomeViewProps) {
  const tip=useSupport();
  const [reasonText,setReasonText] = useState("");
  const [methodText,setMethodText] = useState("");
  const [planError,setPlanError] = useState("");
  const [editingPlan, setEditingPlan] = useState(false);
  const [draftReasonId, setDraftReasonId] = useState(tonightPlan.reasonId);
  const [saving, setSaving] = useState(false);
  const [switchingCapsule, setSwitchingCapsule] = useState(false);
  const [showCustomCapsule, setShowCustomCapsule] = useState(false);
  const [customCapsuleText, setCustomCapsuleText] = useState("");
  const [capsuleBusy, setCapsuleBusy] = useState(false);
  const [unsealBusy, setUnsealBusy] = useState(false);
  const [unsealPrompt, setUnsealPrompt] = useState<string | null>(null);
  const [feelBusy, setFeelBusy] = useState(false);
  const [nowMs, setNowMs] = useState<number | null>(null);

  const hasActiveTimers = Boolean(
    !tonightPlan.completed &&
      (tonightPlan.leisureAllowanceUntil || tonightPlan.snoozedUntil),
  );

  useEffect(() => {
    const syncOnce = window.setTimeout(() => setNowMs(Date.now()), 0);
    if (!hasActiveTimers) {
      return () => window.clearTimeout(syncOnce);
    }
    const timer = window.setInterval(() => setNowMs(Date.now()), 15000);
    return () => {
      window.clearTimeout(syncOnce);
      window.clearInterval(timer);
    };
  }, [hasActiveTimers, tonightPlan.leisureAllowanceUntil, tonightPlan.snoozedUntil]);

  const currentPreset =
    reasonPresets.find((r) => r.id === tonightPlan.reasonId) ?? reasonPresets[0];
  const draftPreset =
    reasonPresets.find((r) => r.id === draftReasonId) ?? reasonPresets[0];

  const adaptiveWindow = useMemo(
    () => computeAdaptiveSleepWindow(calendarDays, profile.targetBedtime),
    [calendarDays, profile.targetBedtime],
  );
  const personalProof = useMemo(
    () => computePersonalBodyFeelProof(calendarDays),
    [calendarDays],
  );

  const leisureUntilLabel = formatShanghaiHHmm(tonightPlan.leisureAllowanceUntil);
  const leisureMs = tonightPlan.leisureAllowanceUntil
    ? Date.parse(tonightPlan.leisureAllowanceUntil)
    : Number.NaN;
  const hasLeisureAllowance = Boolean(
    tonightPlan.leisureAllowanceUntil &&
      !tonightPlan.completed &&
      leisureUntilLabel &&
      (nowMs === null || (Number.isFinite(leisureMs) && leisureMs > nowMs)),
  );
  const snoozeMs = tonightPlan.snoozedUntil ? Date.parse(tonightPlan.snoozedUntil) : Number.NaN;
  const hasSnoozeAllowance = Boolean(
    tonightPlan.snoozedUntil &&
      !tonightPlan.completed &&
      (nowMs === null || (Number.isFinite(snoozeMs) && snoozeMs > nowMs)),
  );

  const handleChooseAction = async (reasonId: string, actionId: string) => {
    setSaving(true);
    try {
      await onSelectTonightPlan(reasonId, actionId);
      setEditingPlan(false);
    } finally {
      setSaving(false);
    }
  };

  const handlePickPresetCapsule = async (capsuleId: string) => {
    setCapsuleBusy(true);
    try {
      const res = await onSetCapsule({ capsuleId });
      if (res.ok) {
        setSwitchingCapsule(false);
        setShowCustomCapsule(false);
      }
    } finally {
      setCapsuleBusy(false);
    }
  };

  const handleSaveCustomCapsule = async () => {
    const trimmed = customCapsuleText.trim();
    if (!trimmed) return;
    setCapsuleBusy(true);
    try {
      const res = await onSetCapsule({ label: trimmed });
      if (res.ok) {
        setCustomCapsuleText("");
        setShowCustomCapsule(false);
        setSwitchingCapsule(false);
      }
    } finally {
      setCapsuleBusy(false);
    }
  };

  const handleUnsealMorning = async () => {
    setUnsealBusy(true);
    try {
      const res = await onUnsealCapsule("pending");
      if (res.ok && res.message) {
        setUnsealPrompt(res.message);
      }
    } finally {
      setUnsealBusy(false);
    }
  };

  const handlePickEnergy = async (energy: MorningEnergyLevel) => {
    setFeelBusy(true);
    try {
      await onRecordMorningFeel(energy);
    } finally {
      setFeelBusy(false);
    }
  };

  const showSavedCapsule = Boolean(tonightCapsule && !switchingCapsule);
  const currentMorningEnergy = todayEnergy ?? (latestWakeEvent.date===getShanghaiDateStr(new Date())?latestWakeEvent.morningEnergy:null);

  return (
    <div className="min-w-0 space-y-4 pb-6" data-testid="home-page">
      {/* 今晚 */}
      <section className="card min-w-0 p-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="badge h-7 gap-1.5 px-2.5 text-xs font-medium">
            <Clock className="h-3.5 w-3.5 shrink-0" />
            <span>今晚 {profile.windDownTime} 收尾</span>
          </span>

          <button
            type="button"
            onClick={() => {
              setDraftReasonId(tonightPlan.reasonId);
              setReasonText(currentPreset?.label || "");
              setMethodText(tonightPlan.actionLabel);
              setPlanError("");
              setEditingPlan((v) => !v);
            }}
            data-testid="toggle-edit-plan-btn"
            className="btn btn-tonal min-h-[40px] gap-1 px-3 text-sm font-medium"
            style={{ color: "var(--green-text)" }}
          >
            <span>{editingPlan ? "收起" : "编辑阻碍和方法"}</span>
            <ChevronDown
              className={`h-3.5 w-3.5 shrink-0 transition-transform duration-200 ${
                editingPlan ? "rotate-180" : ""
              }`}
            />
          </button>
        </div>

        <SupportLine tip={tip} items={items}/>
        {earlyClass && <div data-testid="tomorrow-early-class" className="mt-3 border-l-2 pl-3" style={{ borderColor: "var(--green)" }}>
          <p className="text-sm font-medium">明早8:00有课，今晚早点收尾。</p>
          <p className="muted mt-0.5 text-xs">{earlyClass.title}{earlyClass.location?` · ${earlyClass.location}`:""}</p>
        </div>}

        {!tip.message && adaptiveWindow.isSteppingStone && (
          <p
            data-testid="adaptive-window-hint"
            className="mt-3 rounded-lg px-2.5 py-1.5 text-xs"
            style={{ background: "var(--green-soft)", color: "var(--green-text)" }}
          >
            {adaptiveWindow.coachCopy}
          </p>
        )}

        <div className="mt-3.5 min-w-0 space-y-1.5">
          <p className="muted text-sm break-words">今晚的阻碍 · {currentPreset?.label}</p>
          <h2 className="text-lg font-semibold leading-snug break-words">
            {tonightPlan.actionLabel}
          </h2>

          {hasLeisureAllowance && (
            <div
              data-testid="home-leisure-pill"
              className="mt-1 inline-flex max-w-full items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium"
              style={{ background: "var(--amber-soft)", color: "var(--amber-text)" }}
            >
              <Coffee className="h-3.5 w-3.5 shrink-0" />
              <span className="min-w-0 break-words">放心玩到 {leisureUntilLabel}</span>
            </div>
          )}

          {hasSnoozeAllowance && (
            <div
              data-testid="home-snooze-pill"
              className="mt-1 inline-flex max-w-full items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium"
              style={{ background: "var(--amber-soft)", color: "var(--amber-text)" }}
            >
              <span className="min-w-0 break-words">10 分钟缓冲中，慢慢收尾就好</span>
            </div>
          )}
        </div>

        {editingPlan && (
          <div
            data-testid="plan-inline-editor"
            className="card-sub anim-rise mt-4 space-y-3 p-3"
          >
            <div>
              <form className="space-y-3" onSubmit={async e=>{
                e.preventDefault();setSaving(true);setPlanError("");
                try{await onSaveOwnPlan(reasonText,methodText);setEditingPlan(false);}
                catch(error){setPlanError(error instanceof Error?error.message:"保存失败，请重试");}
                finally{setSaving(false);}
              }}>
                <label className="block text-sm">今晚可能遇到的阻碍
                  <textarea rows={2} maxLength={48} required className="field mt-1 block w-full resize-none" value={reasonText}
                    data-testid="own-reason" onChange={e=>setReasonText(e.target.value)} placeholder="比如，回宿舍还想刷一会儿手机"/>
                </label>
                <label className="block text-sm">我打算这样做
                  <textarea rows={2} maxLength={80} required className="field mt-1 block w-full resize-none" value={methodText}
                    data-testid="own-method" onChange={e=>setMethodText(e.target.value)} placeholder="比如，先把手机放在书桌上充电"/>
                </label>
                {planError && <p role="alert" className="text-xs">{planError}</p>}
                <button className="btn btn-primary w-full" disabled={saving||!reasonText.trim()||!methodText.trim()} data-testid="save-own-plan">保存今晚的安排</button>
              </form>
              <p className="muted mt-4 mb-2 text-xs font-medium">也可以从常用阻碍里选</p>
              <div className="flex flex-wrap gap-1.5">
                {reasonPresets.map((preset) => {
                  const active = preset.id === draftReasonId;
                  return (
                    <button
                      key={preset.id}
                      type="button"
                      onClick={() => {setDraftReasonId(preset.id);setReasonText(preset.label);setMethodText(preset.actions[0]?.label || "");}}
                      className={`chip ${active ? "chip-on" : ""}`}
                    >
                      {preset.shortLabel}
                    </button>
                  );
                })}
              </div>
            </div>

            <div>
              <p className="muted mb-2 text-xs font-medium">选一个今晚的收尾小动作</p>
              <div className="space-y-1.5">
                {draftPreset?.actions.map((act) => {
                  const selected =
                    act.id === tonightPlan.actionId &&
                    draftReasonId === tonightPlan.reasonId;
                  return (
                    <button
                      key={act.id}
                      type="button"
                      disabled={saving}
                      onClick={() => handleChooseAction(draftPreset.id, act.id)}
                      className={`chip h-auto min-h-[38px] w-full justify-between py-1.5 ${
                        selected ? "chip-on" : ""
                      }`}
                    >
                      <span className="min-w-0 whitespace-normal break-words">{act.label}</span>
                      {selected && <Check className="h-3.5 w-3.5 shrink-0" />}
                    </button>
                  );
                })}
              </div>
            </div>
          </div>
        )}

        {/* 明天的小礼物 */}
        <div className="card-sub mt-4 min-w-0 p-3">
          <div className="flex items-center justify-between gap-2">
            <p className="inline-flex items-center gap-1.5 text-sm font-medium">
              <Gift className="h-3.5 w-3.5 shrink-0 opacity-80" />
              <span>给明天留个小礼物</span>
            </p>
            <button type="button" data-testid="edit-gift" className="btn btn-tonal min-h-[40px] shrink-0 px-3 text-sm"
              onClick={()=>{
                setCustomCapsuleText(tonightCapsule?.label || "");
                setSwitchingCapsule(!showCustomCapsule);
                setShowCustomCapsule(!showCustomCapsule);
              }}>{showCustomCapsule?"取消":tonightCapsule?"编辑礼物":"自己写"}</button>
          </div>

          {showSavedCapsule && tonightCapsule ? (
            <div
              data-testid="tonight-capsule-saved"
              className="mt-2.5 flex items-start justify-between gap-2 rounded-lg px-2.5 py-2 text-xs"
              style={{ background: "var(--green-soft)", color: "var(--green-text)" }}
            >
              <div className="min-w-0 flex-1 space-y-0.5">
                
                <p className="break-words text-sm leading-snug">{tonightCapsule.label}</p>
              </div>
              <Check className="mt-0.5 h-3.5 w-3.5 shrink-0" />
            </div>
          ) : (
            <div data-testid="tonight-capsule-picker" className="mt-2.5 space-y-2">
              <div className="grid grid-cols-2 gap-1.5">
                {MORNING_CAPSULE_PRESETS.map((preset) => {
                  const isCurrent = tonightCapsule?.capsuleId === preset.id;
                  return (
                    <button
                      key={preset.id}
                      type="button"
                      disabled={capsuleBusy}
                      onClick={() => handlePickPresetCapsule(preset.id)}
                      title={preset.label}
                      data-testid={`capsule-preset-${preset.id}`}
                      className={`chip min-h-[38px] ${isCurrent ? "chip-on" : ""}`}
                    >
                      <span className="block truncate">{preset.shortTag}</span>
                    </button>
                  );
                })}
              </div>

              {showCustomCapsule ? (
                <div className="anim-rise flex items-center gap-1.5">
                  <input
                    type="text"
                    maxLength={60} data-testid="gift-text"
                    value={customCapsuleText}
                    onChange={(e) => setCustomCapsuleText(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === "Enter" && !e.nativeEvent.isComposing) {
                        e.preventDefault();
                        void handleSaveCustomCapsule();
                      }
                    }}
                    placeholder="比如，明早听一首喜欢的歌"
                    className="field flex-1"
                  />
                  <button
                    type="button"
                    disabled={capsuleBusy || !customCapsuleText.trim()}
                    onClick={handleSaveCustomCapsule} data-testid="gift-save"
                    className="btn btn-primary shrink-0 disabled:opacity-45"
                  >
                    存好
                  </button>
                </div>
              ) : null}
            </div>
          )}
        </div>

        <div className="mt-4">
          {tonightPlan.completed ? (
            <div
              className="flex items-center justify-between gap-2 rounded-xl px-3.5 py-2.5 text-sm"
              style={{ background: "var(--green-soft)", color: "var(--green-text)" }}
            >
              <span className="inline-flex min-w-0 items-center gap-2 font-medium">
                <Check className="h-4 w-4 shrink-0" />
                <span className="truncate">今晚收尾完成，晚安</span>
              </span>
              <button
                type="button"
                onClick={onOpenBedtimeModal}
                className="shrink-0 text-xs underline underline-offset-2 opacity-80"
              >
                再看一眼
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={onOpenBedtimeModal}
              data-testid="start-winddown-btn"
              className="btn btn-primary min-h-[46px] w-full text-sm"
            >
              <Moon className="h-4 w-4 shrink-0" />
              <span>开始今晚收尾</span>
            </button>
          )}
        </div>
      </section>

      {/* 紧急待办提示 */}
      {ddlNudge.hasUrgent && ddlNudge.ddlId && ddlNudge.ddlId!==tip.id && !items.some(i=>i.id===ddlNudge.ddlId&&i.scheduledToday) && (
        <section
          data-testid="ddl-nudge-card"
          className="anim-rise min-w-0 rounded-2xl border p-3.5"
          style={{ background: "var(--amber-soft)", borderColor: "var(--amber-border)", color: "var(--amber-text)" }}
        >
          <p className="text-xs font-medium">{ddlNudge.title}</p>
          <p className="mt-1 break-words text-xs leading-relaxed opacity-90">{ddlNudge.body}</p>
          <div className="mt-2.5 flex flex-wrap items-center gap-2">
            {(window as any).WananNative?.scheduleSupport?<PlanTime id={ddlNudge.ddlId} date={getShanghaiDateStr(new Date())}/>:<button
              type="button"
              onClick={() => onScheduleUrgentDdl(ddlNudge.ddlId!)}
              className="btn btn-amber h-8 min-h-0 text-xs"
            >
              排到今天做一点
            </button>}
            <button
              type="button"
              onClick={onGoToDdlPage}
              className="rounded-lg px-2.5 py-1.5 text-xs underline underline-offset-2 opacity-80"
            >
              看待办
            </button>
          </div>
        </section>
      )}

      {/* 今早 */}
      <section className="card min-w-0 p-4" data-testid="morning-feedback-section">
        {pendingMorningCapsule && (
          <div
            className={`anim-pop mb-3.5 rounded-xl border p-3 ${
              pendingMorningCapsule.unsealedAt ? "" : ""
            }`}
            style={
              pendingMorningCapsule.unsealedAt
                ? { background: "var(--green-soft)", borderColor: "transparent", color: "var(--green-text)" }
                : { background: "var(--amber-soft)", borderColor: "var(--amber-border)", color: "var(--amber-text)" }
            }
          >
            {pendingMorningCapsule.unsealedAt ? (
              <div data-testid="morning-capsule-unsealed" className="space-y-1 text-xs">
                <p className="inline-flex min-w-0 items-center gap-1.5 font-medium break-words">
                  <Gift className="h-3.5 w-3.5 shrink-0" />
                  <span className="min-w-0 break-words">今早拆开：{pendingMorningCapsule.shortTag}</span>
                </p>
                <p className="break-words leading-relaxed opacity-90">
                  {unsealPrompt || getCapsuleMorningPrompt(pendingMorningCapsule)}
                </p>
              </div>
            ) : (
              <div className="space-y-2">
                <p className="inline-flex min-w-0 items-center gap-1.5 text-xs font-medium break-words">
                  <Gift className="h-3.5 w-3.5 shrink-0" />
                  <span className="min-w-0 break-words">昨晚留的小礼物 · {pendingMorningCapsule.shortTag}</span>
                </p>
                <button
                  type="button"
                  disabled={unsealBusy}
                  onClick={handleUnsealMorning}
                  data-testid="unseal-morning-capsule-btn"
                  className="btn btn-amber min-h-[38px] w-full text-xs"
                >
                  {unsealBusy ? "拆开中…" : "拆开"}
                </button>
              </div>
            )}
          </div>
        )}

        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="inline-flex min-w-0 items-center gap-1.5 text-xs font-medium">
            <Watch className="h-3.5 w-3.5 shrink-0" />
            <span className="truncate">{latestWakeEvent.sourceDeviceLabel} · {latestWakeEvent.wakeTime} 起床</span>
          </div>
          <span
            className="badge shrink-0 font-medium"
            style={
              latestWakeEvent.achievementTag === "经验 +1"
                ? { background: "var(--amber-soft)", color: "var(--amber-text)" }
                : { background: "var(--green-soft)", color: "var(--green-text)" }
            }
          >
            {latestWakeEvent.achievementTag}
          </span>
        </div>

        <h3 className="mt-3 text-base font-semibold">{latestWakeEvent.headline}</h3>
        <p className="muted mt-1.5 break-words text-sm leading-relaxed">
          {latestWakeEvent.supportingCopy}
        </p>

        <div className="card-sub mt-3 p-3 text-xs">
          <p className="font-medium break-words">昨晚 · {latestWakeEvent.yesterdayActionLabel}</p>
          <p className="muted mt-1 leading-relaxed">
            {latestWakeEvent.yesterdayActionCompleted ? "做到了" : "记了一次经验"}
          </p>
        </div>

        <div className="mt-3.5 space-y-2">
          <p className="muted text-xs font-medium">今早醒来什么感觉？</p>
          <div className="grid grid-cols-3 gap-2">
            {MORNING_ENERGY_OPTIONS.map((opt) => {
              const active = currentMorningEnergy === opt.id;
              return (
                <button
                  key={opt.id}
                  type="button"
                  disabled={feelBusy}
                  onClick={() => handlePickEnergy(opt.id)}
                  data-testid={`morning-feel-${opt.id}`}
                  aria-pressed={active}
                  className={`chip min-h-[40px] justify-center text-center ${active ? "chip-on" : ""}`}
                >
                  {opt.label}
                </button>
              );
            })}
          </div>
          {personalProof.summaryLine?.trim() && (
            <div
              data-testid="personal-proof-line"
              className="rounded-xl px-3 py-2 text-xs leading-relaxed break-words"
              style={
                personalProof.hasEnoughData
                  ? { background: "var(--green-soft)", color: "var(--green-text)" }
                  : { background: "var(--bg-subtle)", color: "var(--text-2)" }
              }
            >
              {personalProof.summaryLine}
            </div>
          )}
        </div>
      </section>

      {profile.isDemoData && onStartFresh && (
        <div className="pt-1 text-center">
          <button
            type="button"
            onClick={() => onStartFresh()}
            data-testid="home-start-fresh-btn"
            className="faint text-xs underline underline-offset-2"
          >
            这是示例数据，点一下开始自己的记录
          </button>
        </div>
      )}
    </div>
  );
}
