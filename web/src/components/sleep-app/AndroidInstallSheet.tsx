"use client";

import { useState, useSyncExternalStore } from "react";
import {
  Check,
  Compass,
  Copy,
  Download,
  ExternalLink,
  Smartphone,
  Sparkles,
  X,
} from "lucide-react";
import { ANDROID_APK_META, ANDROID_SHARE_COPY } from "@/lib/sleep-app/android-release";
import type { AppTheme } from "@/lib/sleep-app/types";
import { Sheet, SheetHeader, SheetPanel } from "./ui";

interface AndroidInstallSheetProps {
  open: boolean;
  theme: AppTheme;
  canPromptPwaInstall: boolean;
  isStandaloneOrApk: boolean;
  onTriggerPwaInstall: () => Promise<"accepted" | "dismissed" | "unavailable">;
  onClose: () => void;
}

function subscribeNoop() {
  return () => {};
}

function getIsInWeChatOrQq(): boolean {
  if (typeof navigator === "undefined") return false;
  return /MicroMessenger|QQ\//i.test(navigator.userAgent || "");
}

async function copyTextWithFallback(text: string): Promise<boolean> {
  if (typeof navigator !== "undefined" && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // Fallback to execCommand below for restricted WebViews
    }
  }
  if (typeof document === "undefined") return false;
  try {
    const textarea = document.createElement("textarea");
    textarea.value = text;
    textarea.setAttribute("readonly", "true");
    textarea.style.position = "fixed";
    textarea.style.opacity = "0";
    textarea.style.pointerEvents = "none";
    document.body.appendChild(textarea);
    textarea.select();
    textarea.setSelectionRange(0, text.length);
    const ok = document.execCommand("copy");
    document.body.removeChild(textarea);
    return ok;
  } catch {
    return false;
  }
}

export function AndroidInstallSheet({
  open,
  canPromptPwaInstall,
  isStandaloneOrApk,
  onTriggerPwaInstall,
  onClose,
}: AndroidInstallSheetProps) {
  const [pwaFeedback, setPwaFeedback] = useState<string | null>(null);
  const [copyStatus, setCopyStatus] = useState<"idle" | "copied" | "failed">("idle");
  const inWeChatOrQq = useSyncExternalStore(
    subscribeNoop,
    getIsInWeChatOrQq,
    () => false,
  );

  const handlePwaInstall = async () => {
    const outcome = await onTriggerPwaInstall();
    if (outcome === "accepted") {
      setPwaFeedback("已发起安装，稍候就能在桌面看到图标。");
    } else if (outcome === "dismissed") {
      setPwaFeedback("已取消，随时可以再试。");
    } else {
      setPwaFeedback("当前浏览器未弹出安装框，可用浏览器菜单「添加到主屏幕」。");
    }
  };

  const handleCopyShare = async () => {
    const ok = await copyTextWithFallback(ANDROID_SHARE_COPY);
    setCopyStatus(ok ? "copied" : "failed");
    window.setTimeout(() => {
      setCopyStatus("idle");
    }, 3500);
  };

  return (
    <Sheet open={open} onClose={onClose} testId="android-install-sheet">
      <SheetPanel testId="android-install-panel">
        <div className="flex items-start justify-between gap-3">
          <h3 className="flex items-center gap-1.5 text-base font-semibold">
            <Smartphone className="h-4 w-4 shrink-0" style={{ color: "var(--green-text)" }} />
            <span>安卓版</span>
          </h3>
          <button
            type="button"
            onClick={onClose}
            aria-label="关闭"
            data-testid="close-android-install-btn"
            className="icon-btn h-7 w-7 border-0 bg-transparent"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {inWeChatOrQq && (
          <div
            role="status"
            data-testid="wechat-qq-download-tip"
            className="banner banner-amber anim-pop mt-3 items-start"
          >
            <span className="inline-flex items-start gap-2">
              <Compass className="mt-0.5 h-4 w-4 shrink-0" />
              <span className="min-w-0">微信/QQ 内不能直接下载，点右上角「在浏览器打开」。</span>
            </span>
          </div>
        )}

        <section className="card-sub mt-3 space-y-2.5 p-3.5">
          <p className="text-xs font-semibold">下载安装包</p>

          <a
            href="/api/sleep-app/android-apk"
            download="wanan-xiaoji.apk"
            data-testid="download-android-apk-btn"
            className="btn btn-primary w-full"
          >
            <Download className="h-3.5 w-3.5 shrink-0" />
            <span>下载 APK（不到 1MB）</span>
          </a>

          <p className="faint text-xs">系统提示风险时，选「继续安装」即可。</p>

          <a
            href={ANDROID_APK_META.releasePageUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="faint inline-flex items-center gap-1 text-xs underline underline-offset-2"
          >
            <span>GitHub 发布页</span>
            <ExternalLink className="h-3 w-3 shrink-0" />
          </a>
        </section>

        {!isStandaloneOrApk && (
          <section className="card-sub mt-3 space-y-2 p-3.5">
            <p className="text-xs font-semibold">免安装放桌面</p>
            <button
              type="button"
              onClick={handlePwaInstall}
              data-testid="trigger-pwa-install-btn"
              className={`btn w-full ${canPromptPwaInstall ? "btn-tonal" : "btn-outline"}`}
            >
              <Sparkles className="h-3.5 w-3.5 shrink-0" />
              <span>一键装到桌面</span>
            </button>
            {pwaFeedback && (
              <p role="status" className="anim-pop text-xs" style={{ color: "var(--green-text)" }}>
                {pwaFeedback}
              </p>
            )}
          </section>
        )}

        <section className="card-sub mt-3 space-y-2 p-3.5">
          <p className="text-xs font-semibold">分享给同学</p>
          <button
            type="button"
            onClick={handleCopyShare}
            data-testid="copy-android-share-btn"
            className="btn btn-outline w-full"
          >
            {copyStatus === "copied" ? (
              <>
                <Check className="h-3.5 w-3.5 shrink-0" style={{ color: "var(--green-text)" }} />
                <span>已复制，去粘贴吧</span>
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5 shrink-0" />
                <span>复制链接和文案</span>
              </>
            )}
          </button>
          {copyStatus === "failed" && (
            <p role="alert" className="anim-pop text-xs" style={{ color: "var(--red-text)" }}>
              复制失败，请长按链接手动复制。
            </p>
          )}
        </section>
      </SheetPanel>
    </Sheet>
  );
}
