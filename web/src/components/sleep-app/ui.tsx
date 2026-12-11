"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { X } from "lucide-react";

/**
 * 全 App 统一的弹层容器：
 * 遮罩淡入淡出，面板升起/落下，关闭时等动画播完再卸载。
 */
export function useDelayedUnmount(open: boolean, durationMs = 300): boolean {
  const [rendered, setRendered] = useState(open);
  useEffect(() => {
    if (open) {
      setRendered(true);
      return;
    }
    const timer = window.setTimeout(() => setRendered(false), durationMs);
    return () => window.clearTimeout(timer);
  }, [open, durationMs]);
  return rendered;
}

interface SheetProps {
  open: boolean;
  onClose: () => void;
  children: ReactNode;
  testId?: string;
  labelledBy?: string;
  align?: "center" | "bottom";
}

export function Sheet({ open, onClose, children, testId, labelledBy, align = "center" }: SheetProps) {
  const rendered = useDelayedUnmount(open);
  const [entered, setEntered] = useState(false);
  const rafRef = useRef(0);

  useEffect(() => {
    if (open) {
      rafRef.current = window.requestAnimationFrame(() => setEntered(true));
      return () => window.cancelAnimationFrame(rafRef.current);
    }
    setEntered(false);
  }, [open]);

  if (!rendered) return null;

  return (
    <div
      className={`sheet-overlay fixed inset-0 z-50 flex justify-center bg-black/45 p-3 ${
        align === "bottom" ? "items-end sm:items-center" : "items-center"
      } ${entered ? "is-open" : ""}`}
      role="dialog"
      aria-modal="true"
      aria-labelledby={labelledBy}
      data-testid={testId}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      {children}
    </div>
  );
}

/** 弹层内容面板：统一宽度、圆角、滚动与动画 */
export function SheetPanel({
  children,
  className = "",
  testId,
}: {
  children: ReactNode;
  className?: string;
  testId?: string;
}) {
  return (
    <div
      data-testid={testId}
      className={`sheet-panel max-h-[90dvh] w-full max-w-[420px] overflow-x-clip overflow-y-auto rounded-[18px] border p-4 ${className}`}
      style={{ background: "var(--bg-elevated)", borderColor: "var(--border)" }}
    >
      {children}
    </div>
  );
}

/** 弹层标题行：左侧标题，右侧统一关闭按钮 */
export function SheetHeader({
  title,
  onClose,
  testId,
}: {
  title: string;
  onClose: () => void;
  testId?: string;
}) {
  return (
    <div className="flex items-center justify-between">
      <h3 className="text-base font-semibold">{title}</h3>
      <button
        type="button"
        onClick={onClose}
        aria-label="关闭"
        data-testid={testId}
        className="icon-btn h-7 w-7 border-0 bg-transparent"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  );
}
