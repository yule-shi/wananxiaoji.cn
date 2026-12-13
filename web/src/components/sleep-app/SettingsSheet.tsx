"use client";

import { useState } from "react";
import { Plus, RotateCcw, Smartphone, X } from "lucide-react";
import type {
  AppTheme,
  NavScheme,
  ReasonPreset,
  SleepAppProfile,
  SleepAppState,
  WearableSource,
} from "@/lib/sleep-app/types";
import { Sheet, SheetHeader, SheetPanel } from "./ui";

interface SettingsSheetProps {
  open: boolean;
  profile: SleepAppProfile;
  reasonPresets: ReasonPreset[];
  onClose: () => void;
  onSaveSettings: (patch: {
    windDownTime?: string;
    targetBedtime?: string;
    wearableBrand?: WearableSource;
    navScheme?: NavScheme;
    theme?: AppTheme;
    pushChannels?: {
      webPushEnabled?: boolean;
      barkUrl?: string;
      ntfyTopic?: string;
    };
    resetDemo?: boolean;
    startFresh?: boolean;
  }) => Promise<{ ok: boolean; state?: SleepAppState; error?: string }>;
  onAddCustomPresetAction: (
    reasonId: string,
    label: string,
  ) => Promise<{ ok: boolean; error?: string }>;
  onOpenAndroidInstall: () => void;
  onReplaySplash: () => void;
}

export function SettingsSheet({
  open,
  profile,
  reasonPresets,
  onClose,
  onSaveSettings,
  onAddCustomPresetAction,
  onOpenAndroidInstall,
  onReplaySplash,
}: SettingsSheetProps) {
  const [windDownTime, setWindDownTime] = useState(profile.windDownTime);
  const [targetBedtime, setTargetBedtime] = useState(profile.targetBedtime);
  const [barkUrl, setBarkUrl] = useState(profile.pushChannels.barkUrl);
  const [ntfyTopic, setNtfyTopic] = useState(profile.pushChannels.ntfyTopic);
  const [customReasonId, setCustomReasonId] = useState(reasonPresets[0]?.id || "ddl_rush");
  const [customActionLabel, setCustomActionLabel] = useState("");
  const [savedMsg, setSavedMsg] = useState<string | null>(null);
  const [savedError, setSavedError] = useState(false);

  const handleSaveTimesAndPush = async () => {
    const res = await onSaveSettings({
      windDownTime,
      targetBedtime,
      pushChannels: {
        webPushEnabled: profile.pushChannels.webPushEnabled,
        barkUrl,
        ntfyTopic,
      },
    });
    if (res.ok) {
      setSavedError(false);
      setSavedMsg("已保存");
    } else {
      setSavedError(true);
      setSavedMsg(res.error || "保存失败，请检查输入");
    }
  };

  const handleResetDemo = async () => {
    const res = await onSaveSettings({ resetDemo: true });
    if (res.ok && res.state) {
      setWindDownTime(res.state.profile.windDownTime);
      setTargetBedtime(res.state.profile.targetBedtime);
      setBarkUrl(res.state.profile.pushChannels.barkUrl);
      setNtfyTopic(res.state.profile.pushChannels.ntfyTopic);
      setCustomReasonId(res.state.reasonPresets[0]?.id || "ddl_rush");
      setSavedError(false);
      setSavedMsg("已恢复示例数据");
    } else if (!res.ok) {
      setSavedError(true);
      setSavedMsg(res.error || "恢复失败");
    }
  };

  const handleAddPreset = async () => {
    const clean = customActionLabel.trim();
    if (!clean) return;
    const res = await onAddCustomPresetAction(customReasonId, clean);
    if (res.ok) {
      setCustomActionLabel("");
      setSavedError(false);
      setSavedMsg("已加入");
    } else {
      setSavedError(true);
      setSavedMsg(res.error || "添加失败");
    }
  };

  const openNative = (label: string, method: string) => {
    const native = (window as any).WananNative;
    if (typeof native?.[method] === "function") native[method]();
    else { setSavedError(true); setSavedMsg("系统功能尚未加载，请重新打开 App。"); }
  };

  return (
    <Sheet open={open} onClose={onClose} testId="settings-sheet">
      <SheetPanel testId="settings-panel">
        <SheetHeader title="设置" onClose={onClose} />

        <section className="card-sub mt-4 space-y-2.5 p-3.5" data-testid="native-features">
          <p className="text-xs font-medium">手机功能</p>
          <p className="faint text-[11px]">晚安小记·国内版 1.7.1-cn</p>
          <div className="flex flex-wrap gap-2">
            {[
              ["主动建议 · DeepSeek","openSupport"],
              ["通知与提醒", "openNotifications"], ["添加日程小部件", "addAgendaWidget"],
              ["待办来源 · Canvas、日历、笔记", "openTodoSources"],
              ["校园连接：早八／考试／预约／学习通", "openCampusConnections"],
              ["小米睡眠自动同步", "openXiaomi"], ["云端同步与换机", "openCloud"],
            ].map(([label, method]) => <button type="button" key={method} className="btn btn-outline h-9 min-h-0 text-xs" onClick={() => openNative(label, method)}>{label}</button>)}
          </div>
        </section>

        <section className="card-sub mt-3 space-y-2.5 p-3.5">
          <p className="text-xs font-medium">页面切换</p>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => onSaveSettings({ navScheme: "dots" })}
              data-testid="choose-nav-dots"
              className={`chip h-auto min-h-[40px] ${profile.navScheme === "dots" ? "chip-on" : ""}`}
            >
              底部圆点 · 左右滑动
            </button>
            <button
              type="button"
              onClick={() => onSaveSettings({ navScheme: "sidebar" })}
              data-testid="choose-nav-sidebar"
              className={`chip h-auto min-h-[40px] ${profile.navScheme === "sidebar" ? "chip-on" : ""}`}
            >
              左上角侧边栏
            </button>
          </div>
        </section>

        <section className="card-sub mt-3 flex flex-wrap items-center justify-between gap-2 p-3.5">
          <div className="flex items-center gap-2 text-xs">
            <span className="muted">色调</span>
            <button
              type="button"
              onClick={() => onSaveSettings({ theme: "warm" })}
              className={`chip h-8 min-h-0 ${profile.theme === "warm" ? "chip-on" : ""}`}
            >
              暖纸白
            </button>
            <button
              type="button"
              onClick={() => onSaveSettings({ theme: "night" })}
              className={`chip h-8 min-h-0 ${profile.theme === "night" ? "chip-on" : ""}`}
            >
              夜间柔黑
            </button>
          </div>

          <button
            type="button"
            onClick={() => {
              onClose();
              onReplaySplash();
            }}
            data-testid="replay-splash-btn"
            className="faint text-xs underline underline-offset-2"
          >
            重播开屏日历
          </button>
        </section>

        <section className="card-sub mt-3 space-y-3 p-3.5">
          <div className="grid grid-cols-2 gap-2.5 text-xs">
            <label className="min-w-0 space-y-1">
              <span className="muted">上床提醒时间</span>
              <input
                type="time"
                value={windDownTime}
                onChange={(e) => setWindDownTime(e.target.value)}
                className="field"
              />
            </label>
            <label className="min-w-0 space-y-1">
              <span className="muted">早睡线</span>
              <input
                type="time"
                value={targetBedtime}
                onChange={(e) => setTargetBedtime(e.target.value)}
                className="field"
              />
            </label>
          </div>

          <div className="space-y-1.5">
            <span className="muted text-xs">常用手环 / 手表</span>
            <div className="grid grid-cols-2 gap-1.5">
              {(
                [
                  { id: "apple_watch", label: "Apple Watch" },
                  { id: "xiaomi_band", label: "小米手环" },
                  { id: "huawei_band", label: "华为手环" },
                  { id: "phone_wakeup", label: "仅用手机" },
                ] as const
              ).map((b) => (
                <button
                  key={b.id}
                  type="button"
                  onClick={() => onSaveSettings({ wearableBrand: b.id })}
                  className={`chip min-h-[38px] ${profile.wearableBrand === b.id ? "chip-on" : ""}`}
                >
                  {b.label}
                </button>
              ))}
            </div>
          </div>
        </section>

        <section className="card-sub mt-3 space-y-2.5 p-3.5">
          <p className="text-xs font-medium">自定义收尾动作</p>
          <select
            value={customReasonId}
            onChange={(e) => setCustomReasonId(e.target.value)}
            className="field"
          >
            {reasonPresets.map((r) => (
              <option key={r.id} value={r.id}>
                {r.label}
              </option>
            ))}
          </select>
          <div className="flex gap-2">
            <input
              type="text"
              value={customActionLabel}
              onChange={(e) => setCustomActionLabel(e.target.value)}
              placeholder="例如：把平板拿去客厅充电"
              className="field flex-1"
            />
            <button
              type="button"
              onClick={handleAddPreset}
              disabled={!customActionLabel.trim()}
              className="btn btn-primary shrink-0 disabled:opacity-40"
            >
              <Plus className="h-3.5 w-3.5" />
              <span>加入</span>
            </button>
          </div>
        </section>

        {!(window as any).WananNative && <section className="card-sub mt-3 p-3.5">
          <button
            type="button"
            onClick={() => {
              onClose();
              onOpenAndroidInstall();
            }}
            data-testid="settings-open-android-install-btn"
            className="btn btn-outline h-auto w-full justify-between py-2.5 text-left"
          >
            <span className="flex min-w-0 items-center gap-1.5 text-xs font-medium">
              <Smartphone className="h-3.5 w-3.5 shrink-0" style={{ color: "var(--green-text)" }} />
              <span>下载安卓 App / 分享给同学</span>
            </span>
            <span className="badge badge-green shrink-0 font-medium">打开</span>
          </button>
        </section>}

        <section className="card-sub mt-3 space-y-2.5 p-3.5">
          <p className="text-xs font-medium">其他推送渠道（可选）</p>
          <input
            type="url"
            value={barkUrl}
            onChange={(e) => setBarkUrl(e.target.value)}
            placeholder="iPhone Bark 推送地址"
            className="field"
          />
          <input
            type="text"
            value={ntfyTopic}
            onChange={(e) => setNtfyTopic(e.target.value)}
            placeholder="ntfy 频道名（安卓 / 电脑）"
            className="field"
          />
          <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
            <div className="flex flex-wrap items-center gap-3">
              <button
                type="button"
                onClick={async () => {
                  const res = await onSaveSettings({ startFresh: true });
                  if (res.ok) {
                    setSavedMsg("已清空示例，今晚是第一晚");
                    setSavedError(false);
                  } else {
                    setSavedError(true);
                    setSavedMsg(res.error || "清空示例失败");
                  }
                }}
                data-testid="start-fresh-btn"
                className="text-xs underline underline-offset-2"
                style={{ color: "var(--green-text)" }}
              >
                清空示例
              </button>
              <button
                type="button"
                onClick={handleResetDemo}
                className="faint inline-flex items-center gap-1 text-xs underline underline-offset-2"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                <span>恢复示例</span>
              </button>
            </div>
            <button
              type="button"
              onClick={handleSaveTimesAndPush}
              className="btn btn-primary h-9 min-h-0"
            >
              保存
            </button>
          </div>
        </section>

        {savedMsg && (
          <p
            role={savedError ? "alert" : "status"}
            data-testid="settings-feedback-msg"
            className="anim-pop mt-3 text-center text-xs font-medium break-words"
            style={{ color: savedError ? "var(--red-text)" : "var(--green-text)" }}
          >
            {savedMsg}
          </p>
        )}
      </SheetPanel>
    </Sheet>
  );
}
