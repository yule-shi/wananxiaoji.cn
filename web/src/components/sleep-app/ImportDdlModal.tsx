"use client";

import { useState } from "react";
import type { AppTheme } from "@/lib/sleep-app/types";
import { Sheet, SheetHeader, SheetPanel } from "./ui";

interface ImportDdlModalProps {
  open: boolean;
  theme: AppTheme;
  onClose: () => void;
  onImport: (payload: {
    source: "canvas_token" | "canvas_ics" | "apple" | "xiaomi" | "huawei";
    token?: string;
    icsUrl?: string;
    rawIcsText?: string;
    text?: string;
    dryRun?: boolean;
  }) => Promise<{ ok: boolean; message?: string; error?: string }>;
}

type ImportTab = "canvas" | "apple" | "xiaomi" | "huawei";

const CANVAS_SAMPLE_ICS = `BEGIN:VCALENDAR
VERSION:2.0
BEGIN:VEVENT
UID:sjtu-canvas-sample-01
SUMMARY:软件工程第 3 次迭代报告提交 [CS3312]
DTSTART:20261207T150000Z
DTEND:20261207T155900Z
END:VEVENT
BEGIN:VEVENT
UID:sjtu-canvas-sample-02
SUMMARY:数字图像处理实验三 [EE3402]
DTSTART:20261209T140000Z
DTEND:20261209T140000Z
END:VEVENT
END:VCALENDAR`;

const ECOSYSTEM_SAMPLES: Record<"apple" | "xiaomi" | "huawei", string> = {
  apple: `[ ] 明天 16:00 把实验室仪器登记表发给助教\n[ ] 后天 去图书馆还《线性控制理论》`,
  xiaomi: `[ ] 今天 20:30 核对小米笔记里的组会汇报提纲\n[ ] 周五 18:00 交体育课体测预约确认`,
  huawei: `[ ] 明天 19:00 整理华为备忘录里的期末复习章节清单\n[ ] 12月10日 提交大创中期汇报 PPT`,
};

export function ImportDdlModal({
  open,
  onClose,
  onImport,
}: ImportDdlModalProps) {
  const [tab, setTab] = useState<ImportTab>("canvas");
  const [canvasMode, setCanvasMode] = useState<"ics" | "token">("ics");
  const [canvasIcsUrl, setCanvasIcsUrl] = useState("");
  const [canvasRawIcs, setCanvasRawIcs] = useState("");
  const [canvasToken, setCanvasToken] = useState(() => {
    if (typeof window === "undefined") return "";
    try {
      return window.localStorage.getItem("nh_sjtu_canvas_token") || "";
    } catch {
      return "";
    }
  });
  const [ecoText, setEcoText] = useState("");
  const [feedback, setFeedback] = useState<string | null>(null);
  const [isError, setIsError] = useState(false);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (dryRun = false) => {
    setLoading(true);
    setFeedback(null);
    setIsError(false);
    try {
      if (tab === "canvas") {
        if (canvasMode === "token") {
          try {
            window.localStorage.setItem("nh_sjtu_canvas_token", canvasToken.trim());
          } catch {
            // Ignore
          }
          const res = await onImport({
            source: "canvas_token",
            token: canvasToken.trim(),
            dryRun,
          });
          setFeedback(res.message || res.error || "完成");
          setIsError(!res.ok);
        } else {
          const res = await onImport({
            source: "canvas_ics",
            icsUrl: canvasIcsUrl.trim() || undefined,
            rawIcsText: canvasRawIcs.trim() || undefined,
          });
          setFeedback(res.message || res.error || "完成");
          setIsError(!res.ok);
        }
      } else {
        const res = await onImport({
          source: tab,
          text: ecoText,
        });
        setFeedback(res.message || res.error || "完成");
        setIsError(!res.ok);
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <Sheet open={open} onClose={onClose} testId="import-ddl-modal">
      <SheetPanel testId="import-panel">
        <SheetHeader title="导入待办" onClose={onClose} />

        {(window as any).WananNative?.openTodoSources && <div className="mt-3 space-y-2">
          <button type="button" className="btn btn-tonal w-full text-xs" onClick={()=>{onClose();(window as any).WananNative.openTodoSources();}}>连接 Canvas、小米日历或导入笔记</button>
          <p className="muted text-xs">以下为单次导入，不会自动刷新。</p>
        </div>}
        <div className="mt-3 grid grid-cols-4 gap-1.5">
          {(
            [
              { id: "canvas", label: "Canvas" },
              { id: "apple", label: "苹果" },
              { id: "xiaomi", label: "小米" },
              { id: "huawei", label: "华为" },
            ] as const
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => {
                setTab(t.id);
                setFeedback(null);
              }}
              className={`chip h-9 min-h-0 justify-center px-1 ${tab === t.id ? "chip-on" : ""}`}
            >
              {t.label}
            </button>
          ))}
        </div>

        {tab === "canvas" ? (
          <div className="anim-rise mt-4 space-y-3">
            <div className="flex flex-wrap gap-2 text-xs">
              <button
                type="button"
                onClick={() => setCanvasMode("ics")}
                className={`chip h-8 min-h-0 ${canvasMode === "ics" ? "chip-on" : ""}`}
              >
                日历链接
              </button>
              <button
                type="button"
                onClick={() => setCanvasMode("token")}
                className={`chip h-8 min-h-0 ${canvasMode === "token" ? "chip-on" : ""}`}
              >
                Token
              </button>
            </div>

            {canvasMode === "ics" ? (
              <div className="space-y-2">
                <input
                  type="url"
                  value={canvasIcsUrl}
                  onChange={(e) => setCanvasIcsUrl(e.target.value)}
                  placeholder="粘贴 oc.sjtu.edu.cn 的日历订阅链接"
                  className="field"
                />
                <div className="flex items-center justify-between">
                  <span className="faint text-xs">或粘贴 .ics 内容</span>
                  <button
                    type="button"
                    onClick={() => setCanvasRawIcs(CANVAS_SAMPLE_ICS)}
                    data-testid="fill-canvas-sample-btn"
                    className="faint text-xs underline underline-offset-2"
                  >
                    填入示例
                  </button>
                </div>
                <textarea
                  rows={4}
                  value={canvasRawIcs}
                  onChange={(e) => setCanvasRawIcs(e.target.value)}
                  placeholder="BEGIN:VCALENDAR..."
                  className="field"
                />
              </div>
            ) : (
              <div className="space-y-2">
                <input
                  type="password"
                  value={canvasToken}
                  onChange={(e) => setCanvasToken(e.target.value)}
                  placeholder="粘贴 Canvas API Token"
                  className="field"
                />
                <p className="faint text-xs">令牌只保存在当前设备，不会上传服务器。</p>
              </div>
            )}
          </div>
        ) : (
          <div className="anim-rise mt-4 space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <p className="muted min-w-0 break-words text-xs">
                粘贴{tab === "apple" ? "苹果提醒事项" : tab === "xiaomi" ? "小米待办 / 笔记" : "华为备忘录"}清单或日历文本
              </p>
              <button
                type="button"
                onClick={() => setEcoText(ECOSYSTEM_SAMPLES[tab])}
                data-testid="fill-eco-sample-btn"
                className="faint shrink-0 text-xs underline underline-offset-2"
              >
                填入示例
              </button>
            </div>
            <textarea
              rows={5}
              value={ecoText}
              onChange={(e) => setEcoText(e.target.value)}
              placeholder="[ ] 明天 18:00 完成待办..."
              data-testid="eco-import-textarea"
              className="field"
            />
          </div>
        )}

        {feedback && (
          <div
            data-testid="import-feedback-banner"
            className={`banner anim-pop mt-3 ${isError ? "banner-error" : "banner-success"}`}
          >
            <span className="min-w-0 break-words">{feedback}</span>
          </div>
        )}

        <div className="mt-4 flex items-center justify-end gap-2">
          {tab === "canvas" && canvasMode === "token" && (
            <button
              type="button"
              disabled={loading || !canvasToken.trim()}
              onClick={() => handleSubmit(true)}
              className="btn btn-outline"
            >
              仅测试连接
            </button>
          )}
          <button
            type="button"
            disabled={loading}
            onClick={() => handleSubmit(false)}
            data-testid="submit-import-ddl-btn"
            className="btn btn-primary disabled:opacity-50"
          >
            {loading ? "读取中…" : "导入"}
          </button>
        </div>
      </SheetPanel>
    </Sheet>
  );
}
