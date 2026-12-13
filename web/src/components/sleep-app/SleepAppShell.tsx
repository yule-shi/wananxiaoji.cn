"use client";

import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { Bell, Calendar, CheckSquare, Menu, Moon, Settings, Smartphone, Sun } from "lucide-react";
import type {
  AppTheme,
  ExperienceBlockerId,
  MorningEnergyLevel,
  NavScheme,
  SleepAppNotificationsBundle,
  SleepAppState,
  WearableSource,
} from "@/lib/sleep-app/types";
import { resolveCompanionStage } from "@/lib/sleep-app/validation";
import { getShanghaiDateStr } from "@/lib/sleep-metrics";
import { AndroidInstallSheet } from "./AndroidInstallSheet";
import { DdlTodoView } from "./DdlTodoView";
import { displayTodos } from "@/lib/sleep-app/campus-todos";
import { tomorrowEarlyClass } from "@/lib/sleep-app/early-classes";
import { ImportDdlModal } from "./ImportDdlModal";
import { NotificationFlowDrawer } from "./NotificationFlowDrawer";
import { SettingsSheet } from "./SettingsSheet";
import { SleepCalendarView } from "./SleepCalendarView";
import { SplashCalendarGate } from "./SplashCalendarGate";
import { TonightHomeView } from "./TonightHomeView";
import { Sheet, useDelayedUnmount } from "./ui";

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed"; platform: string }>;
}

function getIsInstalledAndroidOrStandalone(): boolean {
  if (typeof window === "undefined") return false;
  const ua = navigator.userAgent || "";
  if (ua.includes("WananXiaojiAndroid")) return true;
  if (window.matchMedia?.("(display-mode: standalone)").matches) return true;
  if ((navigator as Navigator & { standalone?: boolean }).standalone === true) return true;
  if (document.referrer.startsWith("android-app://")) return true;
  return false;
}

function subscribeInstalledState(onStoreChange: () => void): () => void {
  if (typeof window === "undefined") return () => {};
  const mq = window.matchMedia?.("(display-mode: standalone)");
  mq?.addEventListener?.("change", onStoreChange);
  window.addEventListener("appinstalled", onStoreChange);
  return () => {
    mq?.removeEventListener?.("change", onStoreChange);
    window.removeEventListener("appinstalled", onStoreChange);
  };
}

interface SleepAppShellProps {
  initialState: SleepAppState;
  initialNotifications: SleepAppNotificationsBundle;
  initialShowSplash?: boolean;
  initialInstallPrompt?: boolean;
}

const PAGE_LABELS = ["今晚", "日历", "待办"] as const;

export function SleepAppShell({
  initialState,
  initialNotifications,
  initialShowSplash = true,
  initialInstallPrompt = false,
}: SleepAppShellProps) {
  const [state, setState] = useState<SleepAppState>(initialState);
  const [notifications, setNotifications] =
    useState<SleepAppNotificationsBundle>(initialNotifications);
  const [showSplash, setShowSplash] = useState(initialShowSplash);
  const [activePage, setActivePage] = useState<0 | 1 | 2>(0);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [flowOpen, setFlowOpen] = useState(false);
  const [flowInitialStage, setFlowInitialStage] = useState<1 | 2 | 3 | 4>(4);
  const [importOpen, setImportOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [androidInstallOpen, setAndroidInstallOpen] = useState(false);
  const [canPromptPwaInstall, setCanPromptPwaInstall] = useState(false);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);

  const touchStartX = useRef<number | null>(null);
  useEffect(() => {
    const open = () => {
      const page = (window as any).WananNative?.takeOpenPage?.();
      if (page === "ddl" || page === "tonight" || page === "campus") { setActivePage(page === "tonight" ? 0 : 2); setShowSplash(false); }
    };
    (window as any).WananOpenPage = open; open();
    return () => { delete (window as any).WananOpenPage; };
  }, []);
  const deferredInstallPromptRef = useRef<BeforeInstallPromptEvent | null>(null);
  const didAutoOpenInstallRef = useRef(false);

  const isInstalledAndroidOrStandalone = useSyncExternalStore(
    subscribeInstalledState,
    getIsInstalledAndroidOrStandalone,
    () => false,
  );

  const isNight = state.profile.theme === "night";

  // 主题落到根节点，所有组件通过 CSS 变量取色
  useEffect(() => {
    document.documentElement.dataset.theme = isNight ? "night" : "warm";
  }, [isNight]);

  useEffect(() => {
    if ((window as any).WananNative || typeof window === "undefined" || !("serviceWorker" in navigator)) return;
    navigator.serviceWorker
      ?.register("/sleep-sw.js", { scope: "/sleep" })
      .catch(() => {
        // Silent fallback in restricted WebViews or unsupported environments
      });
  }, []);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const onBeforeInstallPrompt = (event: Event) => {
      event.preventDefault();
      deferredInstallPromptRef.current = event as BeforeInstallPromptEvent;
      setCanPromptPwaInstall(true);
    };
    const onAppInstalled = () => {
      deferredInstallPromptRef.current = null;
      setCanPromptPwaInstall(false);
      setAndroidInstallOpen(false);
    };
    window.addEventListener("beforeinstallprompt", onBeforeInstallPrompt);
    window.addEventListener("appinstalled", onAppInstalled);
    return () => {
      window.removeEventListener("beforeinstallprompt", onBeforeInstallPrompt);
      window.removeEventListener("appinstalled", onAppInstalled);
    };
  }, []);

  useEffect(() => {
    if (typeof window === "undefined" || didAutoOpenInstallRef.current) return;
    const wantsInstall =
      initialInstallPrompt ||
      new URLSearchParams(window.location.search).get("install") === "android";
    if (!wantsInstall || getIsInstalledAndroidOrStandalone()) return;
    const timer = window.setTimeout(() => {
      if (didAutoOpenInstallRef.current) return;
      didAutoOpenInstallRef.current = true;
      setAndroidInstallOpen(true);
    }, 180);
    return () => window.clearTimeout(timer);
  }, [initialInstallPrompt]);

  const handleTriggerPwaInstall = useCallback(async () => {
    const promptEvent = deferredInstallPromptRef.current;
    if (!promptEvent) return "unavailable" as const;
    try {
      await promptEvent.prompt();
      const choice = await promptEvent.userChoice;
      deferredInstallPromptRef.current = null;
      setCanPromptPwaInstall(false);
      return choice.outcome === "accepted" ? ("accepted" as const) : ("dismissed" as const);
    } catch {
      deferredInstallPromptRef.current = null;
      setCanPromptPwaInstall(false);
      return "unavailable" as const;
    }
  }, []);

  const handleFinishSplash = useCallback(() => {
    try {
      document.cookie = `sleep_app_splash_date=${state.tonightPlan.date}; path=/; max-age=86400; samesite=lax`;
    } catch {
      // Ignore cookie write failures
    }
    setShowSplash(false);
  }, [state.tonightPlan.date]);

  const flashError = useCallback((msg: string) => {
    setErrorBanner(msg);
    window.setTimeout(() => {
      setErrorBanner((cur) => (cur === msg ? null : cur));
    }, 4500);
  }, []);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      if (androidInstallOpen) setAndroidInstallOpen(false);
      else if (flowOpen) setFlowOpen(false);
      else if (importOpen) setImportOpen(false);
      else if (settingsOpen) setSettingsOpen(false);
      else if (sidebarOpen) setSidebarOpen(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [androidInstallOpen, flowOpen, importOpen, settingsOpen, sidebarOpen]);

  const applyServerPayload = (data: {
    state?: SleepAppState;
    notifications?: SleepAppNotificationsBundle;
  }) => {
    if (data.state) setState(data.state);
    if (data.notifications) setNotifications(data.notifications);
  };

  const postJson = async (
    url: string,
    payload: unknown,
    extraHeaders?: Record<string, string>,
  ): Promise<Record<string, unknown>> => {
    try {
      const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json", ...(extraHeaders || {}) },
        body: JSON.stringify(payload),
      });
      const data = (await res.json().catch(() => ({}))) as Record<string, unknown>;
      if (!res.ok || data.ok === false) {
        const errMsg =
          typeof data.error === "string" && data.error
            ? data.error
            : "网络或服务暂时不可用，请稍后再试";
        flashError(errMsg);
        return { ok: false, error: errMsg };
      }
      setErrorBanner(null);
      return data;
    } catch {
      const errMsg = "网络连接失败，当前内容未丢失，请稍后再试";
      flashError(errMsg);
      return { ok: false, error: errMsg };
    }
  };

  useEffect(() => {
    let knownDay = state.tonightPlan.date;
    const refresh = async () => {
      const result=await fetch("/api/sleep-app/state");
      if(result.ok)applyServerPayload(await result.json());
    };
    const checkDay = () => {
      const day = getShanghaiDateStr(new Date());
      if (day !== knownDay) { knownDay = day; void refresh(); }
    };
    const timer = window.setInterval(checkDay, 60_000);
    window.addEventListener("wanan-records-changed", refresh);
    document.addEventListener("visibilitychange", checkDay);
    return () => { window.clearInterval(timer); window.removeEventListener("wanan-records-changed", refresh); document.removeEventListener("visibilitychange", checkDay); };
  }, []);

  const handleSelectTonightPlan = async (reasonId: string, actionId: string) => {
    const data = await postJson("/api/sleep-app/plan", {
      mode: "select",
      reasonId,
      actionId,
    });
    if (data.ok) applyServerPayload(data);
  };

  const handleAddCustomPresetAction = async (
    reasonId: string,
    label: string,
  ): Promise<{ ok: boolean; error?: string }> => {
    const data = await postJson("/api/sleep-app/plan", {
      mode: "update_preset",
      reasonId,
      customActionLabel: label,
    });
    if (data.ok) {
      applyServerPayload(data);
      return { ok: true };
    }
    return {
      ok: false,
      error: typeof data.error === "string" && data.error ? data.error : "添加预设动作失败",
    };
  };

  const handleSetCapsule = async (payload: {
    capsuleId?: string;
    label?: string;
    shortTag?: string;
  }) => {
    const data = await postJson("/api/sleep-app/plan", {
      mode: "set_capsule",
      ...payload,
    });
    if (data.ok) applyServerPayload(data);
    return {
      ok: Boolean(data.ok),
      message: typeof data.message === "string" ? data.message : undefined,
    };
  };

  const handleUnsealCapsule = async (target: "pending" | "tonight" = "pending") => {
    const data = await postJson("/api/sleep-app/plan", {
      mode: "unseal_capsule",
      target,
    });
    if (data.ok) applyServerPayload(data);
    return {
      ok: Boolean(data.ok),
      message: typeof data.message === "string" ? data.message : undefined,
    };
  };

  const handleRecordMorningFeel = async (energy: MorningEnergyLevel) => {
    const data = await postJson("/api/sleep-app/plan", {
      mode: "record_morning_feel",
      energy,
    });
    if (data.ok) applyServerPayload(data);
  };

  const handleCompleteWinddown = async (payload: {
    action: "complete" | "experience" | "snooze_10m" | "guilt_free_20m";
    experienceBlocker?: ExperienceBlockerId;
  }) => {
    const data = await postJson("/api/sleep-app/winddown", payload);
    if (data.ok) applyServerPayload(data);
    return {
      message:
        typeof data.message === "string"
          ? data.message
          : typeof data.error === "string"
            ? data.error
            : undefined,
      isGentleShiftWin:
        typeof data.isGentleShiftWin === "boolean" ? data.isGentleShiftWin : undefined,
      leisureAllowanceUntil:
        typeof data.leisureAllowanceUntil === "string"
          ? data.leisureAllowanceUntil
          : undefined,
    };
  };

  const handleSimulateWake = async (payload: {
    brand: WearableSource;
    perceivedQuality: "good" | "suboptimal";
    yesterdayActionCompleted: boolean;
  }) => {
    const data = await postJson("/api/sleep-app/wearables/ingest", payload);
    if (data.ok) applyServerPayload(data);
  };

  const handleDdlMutation = async (payload: {
    action: "add" | "toggle" | "delete" | "clear_completed" | "schedule_today" | "set_due";
    id?: string;
    title?: string;
    dueAt?: string;
    courseOrGroup?: string;
  }) => {
    const native = (window as any).WananNative;
    const campusItem = payload.id && displayTodos(state).find(item=>item.id===payload.id)?.campusItem;
    if(campusItem || payload.action === "clear_completed" && native?.changeCampusItem){
      if(native?.changeCampusItem?.(payload.id||"*", payload.action)!==true){flashError("这次没有保存，请再试一次。");return;}
      if(campusItem){
        const refreshed=await fetch("/api/sleep-app/state");
        if(refreshed.ok)applyServerPayload(await refreshed.json());
        return;
      }
    }
    const data = await postJson("/api/sleep-app/ddl", payload);
    if (data.ok) applyServerPayload(data);
  };

  const handleReviewImported = async (id:string,details:import('@/lib/sleep-app/types').ReviewDetails) => {
    const native=(window as any).WananNative;
    if(!native?.reviewImportedItem)return {ok:false,error:"请使用新版安卓安装包核对记录。"};
    const error=native.reviewImportedItem(id,JSON.stringify(details));
    if(error)return {ok:false,error:String(error)};
    const response=await fetch("/api/sleep-app/state");if(response.ok)applyServerPayload(await response.json());
    return {ok:true};
  };

  const handleImportDdl = async (payload: {
    source: "canvas_token" | "canvas_ics" | "apple" | "xiaomi" | "huawei";
    token?: string;
    icsUrl?: string;
    rawIcsText?: string;
    text?: string;
    dryRun?: boolean;
  }) => {
    const extraHeaders = payload.token ? { "x-canvas-token": payload.token } : undefined;
    const data = await postJson(
      "/api/sleep-app/ddl/import",
      { ...payload, token: undefined },
      extraHeaders,
    );
    if (data.ok) {
      applyServerPayload(data);
      return { ok: true, message: data.message as string };
    }
    return { ok: false, error: (data.error as string) || "导入失败" };
  };

  const handleSaveSettings = async (patch: {
    windDownTime?: string;
    targetBedtime?: string;
    wearableBrand?: WearableSource;
    navScheme?: NavScheme;
    theme?: AppTheme;
    ddlDeleteOnComplete?: boolean;
    pushChannels?: {
      webPushEnabled?: boolean;
      barkUrl?: string;
      ntfyTopic?: string;
    };
    resetDemo?: boolean;
    startFresh?: boolean;
  }) => {
    const data = await postJson("/api/sleep-app/settings", patch);
    if (data.ok) {
      applyServerPayload(data);
      return { ok: true, state: data.state as SleepAppState | undefined };
    }
    return { ok: false, error: (data.error as string) || "保存失败" };
  };

  const handleSendRealPush = async (
    moment: "morning_wake" | "morning_plan" | "ddl_nudge" | "bedtime",
  ) => {
    const data = await postJson("/api/sleep-app/push/test", {
      moment,
      sendExternal: true,
    });
    return {
      delivered: Array.isArray(data.delivered)
        ? (data.delivered as Array<{
            channel: string;
            ok: boolean;
            detail: string;
          }>)
        : [
            {
              channel: "browser_pwa",
              ok: false,
              detail: (data.error as string) || "推送请求未完成",
            },
          ],
    };
  };

  const handleTouchStart = (e: React.TouchEvent) => {
    if (state.profile.navScheme !== "dots") return;
    touchStartX.current = e.touches[0]?.clientX ?? null;
  };

  const handleTouchEnd = (e: React.TouchEvent) => {
    if (state.profile.navScheme !== "dots" || touchStartX.current === null) return;
    const endX = e.changedTouches[0]?.clientX ?? touchStartX.current;
    const dx = endX - touchStartX.current;
    touchStartX.current = null;
    if (dx < -48 && activePage < 2) {
      setActivePage((p) => (p + 1) as 0 | 1 | 2);
    } else if (dx > 48 && activePage > 0) {
      setActivePage((p) => (p - 1) as 0 | 1 | 2);
    }
  };

  const sidebarRendered = useDelayedUnmount(sidebarOpen);

  if (showSplash) {
    return (
      <div data-theme={isNight ? "night" : "warm"} className="min-h-[100dvh] w-full bg-[var(--bg-page)]">
        <div className="mx-auto w-full max-w-[430px] overflow-x-clip">
          <SplashCalendarGate
            calendarDays={state.calendarDays}
            theme={state.profile.theme}
            onFinish={handleFinishSplash}
          />
        </div>
      </div>
    );
  }

  return (
    <div
      data-testid="sleep-app-shell"
      data-theme={isNight ? "night" : "warm"}
      className="min-h-[100dvh] w-full bg-[var(--bg-page)]"
    >
      <div
        onTouchStart={handleTouchStart}
        onTouchEnd={handleTouchEnd}
        className="relative mx-auto flex min-h-[100dvh] w-full max-w-[430px] flex-col overflow-x-clip bg-[var(--bg-column)] text-[var(--text-1)]"
      >
        <header
          className="sticky top-0 z-20 flex items-center justify-between gap-1.5 border-b px-4 py-2.5 backdrop-blur-sm"
          style={{ borderColor: "var(--border)", background: "color-mix(in srgb, var(--bg-column) 88%, transparent)" }}
        >
          <h1 className="min-w-0 shrink-0 whitespace-nowrap text-[15px] font-semibold tracking-tight">晚安小记</h1>

          <div className="flex shrink-0 items-center gap-1">
            {!isInstalledAndroidOrStandalone && (
              <button
                type="button"
                onClick={() => setAndroidInstallOpen(true)}
                data-testid="open-android-install-btn"
                className="btn btn-tonal mr-0.5 h-8 min-h-0 gap-1 rounded-full px-2.5 text-xs"
              >
                <Smartphone className="h-3.5 w-3.5 shrink-0" />
                <span>安卓版</span>
              </button>
            )}

            <button
              type="button"
              onClick={() => {
                setFlowInitialStage(resolveCompanionStage(new Date()));
                setFlowOpen(true);
              }}
              aria-label="消息预览"
              data-testid="open-notification-flow-btn"
              className="icon-btn"
            >
              <Bell className="h-4 w-4" />
            </button>

            <button
              type="button"
              onClick={() =>
                handleSaveSettings({
                  theme: state.profile.theme === "warm" ? "night" : "warm",
                })
              }
              aria-label="切换日夜色调"
              className="icon-btn"
            >
              {isNight ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>

            <button
              type="button"
              onClick={() => setSettingsOpen(true)}
              aria-label="打开设置"
              data-testid="open-settings-btn"
              className="icon-btn"
            >
              <Settings className="h-4 w-4" />
            </button>
          </div>
        </header>

        <main key={activePage} className="anim-rise min-w-0 flex-1 px-4 pt-4 pb-24">
          {errorBanner && (
            <div role="alert" data-testid="sleep-app-error-banner" className="banner banner-error anim-pop mb-3">
              <span className="min-w-0 break-words">{errorBanner}</span>
              <button
                type="button"
                onClick={() => setErrorBanner(null)}
                aria-label="关闭提示"
                className="shrink-0 p-0.5 opacity-80"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" className="h-3.5 w-3.5">
                  <path d="M18 6 6 18" />
                  <path d="m6 6 12 12" />
                </svg>
              </button>
            </div>
          )}
          {activePage === 0 && (
            <TonightHomeView
              todayEnergy={state.morningFeels?.[getShanghaiDateStr(new Date())]}
              items={displayTodos(state)}
              theme={state.profile.theme}
              profile={state.profile}
              reasonPresets={state.reasonPresets}
              tonightPlan={state.tonightPlan}
              calendarDays={state.calendarDays}
              tonightCapsule={state.tonightCapsule ?? null}
              pendingMorningCapsule={state.pendingMorningCapsule ?? null}
              latestWakeEvent={state.latestWakeEvent}
              ddlNudge={notifications.ddlNudge}
              earlyClass={tomorrowEarlyClass(state)}
              onSelectTonightPlan={handleSelectTonightPlan}
              onSetCapsule={handleSetCapsule}
              onUnsealCapsule={handleUnsealCapsule}
              onRecordMorningFeel={handleRecordMorningFeel}
              onOpenBedtimeModal={() => {
                setFlowInitialStage(4);
                setFlowOpen(true);
              }}
              onScheduleUrgentDdl={(id) =>
                handleDdlMutation({ action: "schedule_today", id })
              }
              onGoToDdlPage={() => setActivePage(2)}
              onStartFresh={async () => {
                await handleSaveSettings({ startFresh: true });
              }}
            />
          )}

          {activePage === 1 && (
            <SleepCalendarView
              theme={state.profile.theme}
              calendarDays={state.calendarDays}
            />
          )}

          {activePage === 2 && (
            <DdlTodoView
              theme={state.profile.theme}
              ddlItems={displayTodos(state)}
              deleteOnComplete={state.profile.ddlDeleteOnComplete}
              onToggleDeleteOnComplete={async (nextVal) => {
                await handleSaveSettings({ ddlDeleteOnComplete: nextVal });
              }}
              onAddDdl={(payload) =>
                handleDdlMutation({ action: "add", ...payload })
              }
              onToggleDdl={(id) => handleDdlMutation({ action: "toggle", id })}
              onDeleteDdl={(id) => handleDdlMutation({ action: "delete", id })}
              onClearCompleted={() =>
                handleDdlMutation({ action: "clear_completed" })
              }
              onScheduleToday={(id) =>
                handleDdlMutation({ action: "schedule_today", id })
              }
              onReviewImported={handleReviewImported}
              onSetDue={(id,dueAt)=>handleDdlMutation({action:"set_due",id,dueAt})}
              onOpenImport={() => setImportOpen(true)}
            />
          )}
        </main>

        {state.profile.navScheme === "dots" && (
          <nav
            aria-label="页面导航"
            data-testid="nav-scheme-dots"
            className="fixed bottom-4 left-1/2 z-30 flex -translate-x-1/2 items-center gap-2.5 rounded-full border px-3 py-1.5 backdrop-blur-md"
            style={{
              borderColor: "var(--border)",
              background: "color-mix(in srgb, var(--bg-elevated) 92%, transparent)",
              boxShadow: "var(--shadow-float)",
            }}
          >
            {PAGE_LABELS.map((label, idx) => {
              const pageIdx = idx as 0 | 1 | 2;
              const isCurrent = activePage === pageIdx;
              return (
                <button
                  key={label}
                  type="button"
                  onClick={() => setActivePage(pageIdx)}
                  aria-label={label}
                  data-testid={`dot-nav-${pageIdx}`}
                  className="group flex min-h-[36px] items-center gap-1.5 px-1"
                >
                  <span
                    className="block h-2.5 rounded-full transition-all duration-200"
                    style={
                      isCurrent
                        ? { width: 22, background: "var(--green)" }
                        : { width: 10, background: "var(--border-strong)" }
                    }
                  />
                  {isCurrent && (
                    <span className="text-xs font-medium">{label}</span>
                  )}
                </button>
              );
            })}
          </nav>
        )}

        {state.profile.navScheme === "sidebar" && (
          <div
            className={`sheet-overlay fixed inset-0 z-40 flex bg-black/40 ${sidebarOpen ? "is-open" : ""}`}
            data-testid="nav-scheme-sidebar-drawer"
          >
            {sidebarRendered && (
              <>
                <aside
                  className="drawer-panel flex h-full w-64 flex-col justify-between border-r p-4"
                  style={{
                    borderColor: "var(--border)",
                    background: "var(--bg-column)",
                    boxShadow: "var(--shadow-float)",
                  }}
                >
                  <div>
                    <div className="flex items-center justify-between border-b pb-3" style={{ borderColor: "var(--border)" }}>
                      <span className="text-sm font-semibold">晚安小记</span>
                      <button
                        type="button"
                        onClick={() => setSidebarOpen(false)}
                        aria-label="关闭侧边栏"
                        className="p-1 opacity-70"
                      >
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" className="h-4 w-4">
                          <path d="M18 6 6 18" />
                          <path d="m6 6 12 12" />
                        </svg>
                      </button>
                    </div>

                    <div className="mt-3 space-y-1">
                      {[
                        { idx: 0 as const, title: PAGE_LABELS[0], icon: Moon },
                        { idx: 1 as const, title: PAGE_LABELS[1], icon: Calendar },
                        { idx: 2 as const, title: PAGE_LABELS[2], icon: CheckSquare },
                      ].map((item) => {
                        const Icon = item.icon;
                        const active = activePage === item.idx;
                        return (
                          <button
                            key={item.idx}
                            type="button"
                            onClick={() => {
                              setActivePage(item.idx);
                              setSidebarOpen(false);
                            }}
                            data-testid={`sidebar-nav-${item.idx}`}
                            className={`flex w-full items-center gap-2.5 rounded-xl px-3 py-2.5 text-sm ${
                              active ? "btn-tonal font-medium" : "muted hover:bg-[var(--bg-subtle)]"
                            }`}
                          >
                            <Icon className="h-4 w-4" />
                            <span>{item.title}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={async () => {
                      await handleSaveSettings({ navScheme: "dots" });
                      setSidebarOpen(false);
                    }}
                    data-testid="sidebar-switch-to-dots-btn"
                    className="btn btn-outline w-full text-xs"
                  >
                    改用底部圆点导航
                  </button>
                </aside>
                <div className="flex-1" onClick={() => setSidebarOpen(false)} />
              </>
            )}
          </div>
        )}

        {/* Drawers & Modals（挂载常驻，由 open 驱动进出场动画） */}
        <NotificationFlowDrawer
          open={flowOpen}
          initialStage={flowInitialStage}
          theme={state.profile.theme}
          profile={state.profile}
          tonightPlan={state.tonightPlan}
          tonightCapsule={state.tonightCapsule ?? null}
          latestWakeTime={state.latestWakeEvent.wakeTime}
          notifications={notifications}
          onClose={() => setFlowOpen(false)}
          onSimulateWake={handleSimulateWake}
          onSelectTonightPlan={handleSelectTonightPlan}
          onScheduleDdlToday={(id) =>
            handleDdlMutation({ action: "schedule_today", id })
          }
          onCompleteWinddown={handleCompleteWinddown}
          onSendRealPush={handleSendRealPush}
        />

        <ImportDdlModal
          open={importOpen}
          theme={state.profile.theme}
          onClose={() => setImportOpen(false)}
          onImport={handleImportDdl}
        />

        <SettingsSheet
          open={settingsOpen}
          profile={state.profile}
          reasonPresets={state.reasonPresets}
          onClose={() => setSettingsOpen(false)}
          onSaveSettings={handleSaveSettings}
          onAddCustomPresetAction={handleAddCustomPresetAction}
          onOpenAndroidInstall={() => setAndroidInstallOpen(true)}
          onReplaySplash={() => setShowSplash(true)}
        />

        <AndroidInstallSheet
          open={androidInstallOpen}
          theme={state.profile.theme}
          canPromptPwaInstall={canPromptPwaInstall}
          isStandaloneOrApk={isInstalledAndroidOrStandalone}
          onTriggerPwaInstall={handleTriggerPwaInstall}
          onClose={() => setAndroidInstallOpen(false)}
        />
      </div>
    </div>
  );
}
