import { getShanghaiHourMinute, parseHHmmMinutes } from "@/lib/sleep-metrics";
import type {
  AppTheme,
  DdlSource,
  MorningEnergyLevel,
  NavScheme,
  ReasonPreset,
  WearableSource,
} from "./types";

export const VALID_WEARABLE_SOURCES = new Set<WearableSource>([
  "apple_watch",
  "xiaomi_band",
  "huawei_band",
  "phone_wakeup",
]);

export const VALID_NAV_SCHEMES = new Set<NavScheme>(["dots"]);

export const VALID_APP_THEMES = new Set<AppTheme>(["warm", "night"]);

export const VALID_DDL_SOURCES = new Set<DdlSource>([
  "chaoxing", "sjtu",
  "canvas",
  "apple",
  "xiaomi",
  "huawei",
  "manual",
]);

export const VALID_MORNING_ENERGY = new Set<MorningEnergyLevel>([
  "fresh",
  "okay",
  "groggy",
]);

const STRICT_HHMM_RE = /^([01]\d|2[0-3]):[0-5]\d$/;
const STRICT_DATE_RE = /^(\d{4})-(\d{2})-(\d{2})$/;
const STRICT_ISO_DATETIME_RE =
  /^\d{4}-\d{2}-\d{2}T([01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d{1,6})?)?(?:Z|[+-](?:[01]\d|2[0-3]):?[0-5]\d)?$/;

export function isValidHHmm(value: unknown): value is string {
  return typeof value === "string" && STRICT_HHMM_RE.test(value);
}

export function isValidIsoDate(value: unknown): value is string {
  if (typeof value !== "string") return false;
  const match = STRICT_DATE_RE.exec(value);
  if (!match) return false;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return false;
  const probe = new Date(Date.UTC(year, month - 1, day));
  return (
    probe.getUTCFullYear() === year &&
    probe.getUTCMonth() === month - 1 &&
    probe.getUTCDate() === day
  );
}

export function parseOptionalIsoDate(value: unknown): Date | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > 64) return null;
  const normalized = trimmed.replace(/ (\d{2}:?\d{2})$/, "+$1");
  if (!STRICT_ISO_DATETIME_RE.test(normalized)) return null;
  if (!isValidIsoDate(normalized.slice(0, 10))) return null;
  const ms = Date.parse(normalized);
  if (!Number.isFinite(ms)) return null;
  return new Date(ms);
}

export function isValidWearableSource(value: unknown): value is WearableSource {
  return typeof value === "string" && VALID_WEARABLE_SOURCES.has(value as WearableSource);
}

export function isValidNavScheme(value: unknown): value is NavScheme {
  return typeof value === "string" && VALID_NAV_SCHEMES.has(value as NavScheme);
}

export function isValidAppTheme(value: unknown): value is AppTheme {
  return typeof value === "string" && VALID_APP_THEMES.has(value as AppTheme);
}

export function isValidDdlSource(value: unknown): value is DdlSource {
  return typeof value === "string" && VALID_DDL_SOURCES.has(value as DdlSource);
}

export function isValidMorningEnergy(value: unknown): value is MorningEnergyLevel {
  return typeof value === "string" && VALID_MORNING_ENERGY.has(value as MorningEnergyLevel);
}

/**
 * Single source of truth for cross-midnight bedtime punctuality.
 * Maps evening 18:00..23:59 -> 0..359 and post-midnight 00:00..17:59 -> 360..1439.
 */
export function isBedtimeOnTime(
  bedtimeHHmm: string,
  targetBedtimeHHmm: string,
  graceMinutes = 15,
): boolean {
  if (!isValidHHmm(bedtimeHHmm) || !isValidHHmm(targetBedtimeHHmm)) return false;
  const bedMin = parseHHmmMinutes(bedtimeHHmm);
  const targetMin = parseHHmmMinutes(targetBedtimeHHmm);
  if (bedMin === null || targetMin === null) return false;
  const mapEvening = (m: number) => (m >= 18 * 60 ? m - 18 * 60 : m + 6 * 60);
  return mapEvening(bedMin) <= mapEvening(targetMin) + graceMinutes;
}

/**
 * Resolve Asia/Shanghai clock to the active 4-period companionship stage:
 *  1 (05:00-08:59): Morning wakeup emotional support
 *  2 (09:00-11:59): Morning zero-typing preset action picker
 *  3 (12:00-21:29): Daytime proactive DDL reminder
 *  4 (21:30-04:59): Bedtime companion wind-down card
 */
export function resolveCompanionStage(now = new Date()): 1 | 2 | 3 | 4 {
  const { hour, minute } = getShanghaiHourMinute(now);
  const total = hour * 60 + minute;
  if (total >= 5 * 60 && total < 9 * 60) return 1;
  if (total >= 9 * 60 && total < 12 * 60) return 2;
  if (total >= 12 * 60 && total < 21 * 60 + 30) return 3;
  return 4;
}

function isPrivateOrBlockedIpv4(host: string): boolean {
  const m = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(host);
  if (!m) return false;
  const [a, b, c, d] = m.slice(1).map(Number);
  if ([a, b, c, d].some((oct) => oct < 0 || oct > 255)) return true;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 169 && b === 254) return true; // link-local / cloud metadata
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
  if (a >= 224) return true; // multicast / reserved
  return false;
}

function isPrivateOrBlockedIpv6(rawHost: string): boolean {
  if (!rawHost.includes(":")) return false;
  const host = rawHost.replace(/^\[|\]$/g, "").toLowerCase();
  if (host === "::" || host === "::1" || host.startsWith("::ffff:")) return true;
  if (host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) return true;
  if (host.startsWith("ff")) return true; // multicast
  return false;
}

export function validateSafeOutboundUrl(
  rawUrl: string,
  options?: { requireHttps?: boolean },
): { ok: true; url: URL } | { ok: false; reason: string } {
  const trimmed = rawUrl.trim();
  if (!trimmed || trimmed.length > 1024) {
    return { ok: false, reason: "链接为空或长度超出限制" };
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { ok: false, reason: "链接格式不正确" };
  }

  const requireHttps = options?.requireHttps !== false;
  if (requireHttps) {
    if (parsed.protocol !== "https:") {
      return { ok: false, reason: "出于安全限制，仅允许 HTTPS 公网地址" };
    }
  } else if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    return { ok: false, reason: "仅支持 HTTP/HTTPS 链接" };
  }

  if (parsed.username || parsed.password) {
    return { ok: false, reason: "链接不允许包含账号密码" };
  }

  const host = parsed.hostname.toLowerCase().replace(/\.$/, "");
  if (
    !host ||
    host === "localhost" ||
    host.endsWith(".localhost") ||
    host.endsWith(".local") ||
    host.endsWith(".internal") ||
    host.endsWith(".home.arpa") ||
    !host.includes(".") && !host.includes(":")
  ) {
    return { ok: false, reason: "出于安全限制，不允许访问本机或内网地址" };
  }

  if (isPrivateOrBlockedIpv4(host) || isPrivateOrBlockedIpv6(host)) {
    return { ok: false, reason: "出于安全限制，不允许访问私有或保留 IP 地址" };
  }

  return { ok: true, url: parsed };
}

/**
 * RFC 5545 Section 3.3.11 TEXT escaping to prevent CRLF / property injection.
 */
export function escapeIcsText(raw: string): string {
  return raw
    .replace(/\r\n?/g, "\n")
    .replace(/\\/g, "\\\\")
    .replace(/;/g, "\\;")
    .replace(/,/g, "\\,")
    .replace(/\n/g, "\\n")
    .slice(0, 300);
}

export function unescapeIcsText(raw: string): string {
  return raw
    .replace(/\\n/gi, " ")
    .replace(/\\,/g, ",")
    .replace(/\\;/g, ";")
    .replace(/\\\\/g, "\\")
    .trim();
}

/**
 * Encode non-ASCII HTTP header values with RFC 2047 UTF-8 Base64 so Node/undici
 * `fetch()` never throws `TypeError: Cannot convert argument to a ByteString`.
 */
export function encodeRfc2047Utf8(raw: string): string {
  const singleLine = raw.replace(/[\r\n]+/g, " ").trim();
  if (/^[\x20-\x7E]*$/.test(singleLine)) {
    return singleLine;
  }
  const b64 = Buffer.from(singleLine, "utf-8").toString("base64");
  return `=?UTF-8?B?${b64}?=`;
}

export function sanitizeReasonPresets(raw: unknown): ReasonPreset[] | null {
  if (!Array.isArray(raw) || raw.length === 0 || raw.length > 12) return null;
  const clean: ReasonPreset[] = [];
  for (const item of raw) {
    if (!item || typeof item !== "object") return null;
    const rec = item as Record<string, unknown>;
    const id = typeof rec.id === "string" ? rec.id.trim().slice(0, 48) : "";
    const label = typeof rec.label === "string" ? rec.label.trim().slice(0, 80) : "";
    const shortLabel =
      typeof rec.shortLabel === "string" && rec.shortLabel.trim()
        ? rec.shortLabel.trim().slice(0, 16)
        : label.slice(0, 8);
    const regretHint =
      typeof rec.regretHint === "string" ? rec.regretHint.trim().slice(0, 180) : "";
    if (!id || !label || !Array.isArray(rec.actions) || rec.actions.length === 0) {
      return null;
    }
    const actions = [];
    for (const act of rec.actions.slice(0, 8)) {
      if (!act || typeof act !== "object") return null;
      const a = act as Record<string, unknown>;
      const aId = typeof a.id === "string" ? a.id.trim().slice(0, 48) : "";
      const aLabel = typeof a.label === "string" ? a.label.trim().slice(0, 100) : "";
      const aTag =
        typeof a.shortTag === "string" && a.shortTag.trim()
          ? a.shortTag.trim().slice(0, 16)
          : aLabel.slice(0, 6);
      if (!aId || !aLabel) return null;
      actions.push({ id: aId, label: aLabel, shortTag: aTag });
    }
    clean.push({ id, label, shortLabel, regretHint, actions });
  }
  return clean.length > 0 ? clean : null;
}

const BANNED_SLEEP_COPY_TERMS = [
  "\u7761\u7720\u8bc4\u5206",
  "\u6df1\u7761\u6bd4\u4f8b\u8b66\u62a5",
  "\u6df1\u7761\u4e0d\u8db3\u8b66\u62a5",
  "\u7761\u7720\u4e0d\u53ca\u683c",
  "\u8fde\u7eed\u8bb0\u5f55\u6e05\u96f6",
  "\u6253\u5361\u6e05\u96f6",
  "\u4f5c\u4e3aAI",
  "\u8d4b\u80fd",
  "\u6293\u624b",
  "\u5e95\u5c42\u903b\u8f91",
  "\u9897\u7c92\u5ea6",
  "\u81ea\u5f8b\u6253\u5361",
  "\u514b\u670d\u60f0\u6027",
  "\u6392\u884c\u699c",
  "\u91d1\u5e01",
  "\u7ecf\u9a8c\u503c",
  "\u5efa\u8bae\u60a8",
  "\u4e3a\u60a8\u63a8\u8350",
  "\u5e2e\u4f60\u4f18\u5316",
] as const;

export function findSleepAppGuardrailViolations(text: string): string[] {
  const hits: string[] = [];
  if (text.includes("\u00b7")) {
    hits.push("forbidden_u00b7_middle_dot");
  }
  const lower = text.toLowerCase();
  for (const term of BANNED_SLEEP_COPY_TERMS) {
    if (lower.includes(term.toLowerCase())) {
      hits.push(`forbidden_term:${term}`);
    }
  }
  return hits;
}
