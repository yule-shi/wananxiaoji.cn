import { randomUUID } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import { buildAllDailyNotifications } from "@/lib/sleep-app/copy-engine";
import {
  computePersonalBodyFeelProof,
  findMorningCapsulePreset,
  getCapsuleMorningPrompt,
  getMorningEnergyLabel,
  getSleepCycleDateStr,
} from "@/lib/sleep-app/psychology-loop";
import { updateSleepAppState } from "@/lib/sleep-app/store";
import type { MorningEnergyLevel, TonightCapsuleState } from "@/lib/sleep-app/types";
import {
  findSleepAppGuardrailViolations,
  isValidIsoDate,
  isValidMorningEnergy,
  parseOptionalIsoDate,
} from "@/lib/sleep-app/validation";
import { attachVisitorCookie, resolveVisitorContext } from "@/lib/visitor";

export async function POST(request: NextRequest) {
  const visitor = resolveVisitorContext(request);
  const body = (await request.json().catch(() => ({}))) as {
    reason?: string;
    mode?: "custom_plan" | "select" | "update_preset" | "set_capsule" | "unseal_capsule" | "record_morning_feel";
    reasonId?: string;
    actionId?: string;
    customActionLabel?: string;
    shortTag?: string;
    capsuleId?: string;
    label?: string;
    target?: "pending" | "tonight";
    energy?: MorningEnergyLevel;
    date?: string;
    simulatedNowIso?: string;
  };

  const parsedSimulatedNow = parseOptionalIsoDate(body.simulatedNowIso);
  const effectiveNow =
    (body.mode === "set_capsule" || body.mode === "unseal_capsule") && parsedSimulatedNow
      ? parsedSimulatedNow
      : new Date();

  try {
    let responseMeta: {
      message?: string;
      capsule?: TonightCapsuleState | null;
      morningPrompt?: string;
      morningEnergy?: MorningEnergyLevel;
    } = {};

    const nextState = await updateSleepAppState(
      visitor.userId,
      (current) => {
        if (body.mode === "set_capsule") {
          const preset = findMorningCapsulePreset(
            typeof body.capsuleId === "string" ? body.capsuleId.trim() : undefined,
          );
          const customLabel = typeof body.label === "string" ? body.label.trim() : "";
          const rawLabel = customLabel || preset?.label || "";
          if (!rawLabel) {
            throw new Error("请选择一个明早小确幸预设，或输入自定义内容");
          }
          const rawShortTagInput = typeof body.shortTag === "string" ? body.shortTag.trim() : "";
          const rawViolations = findSleepAppGuardrailViolations(
            `${rawLabel} ${rawShortTagInput}`,
          );
          if (rawViolations.length > 0) {
            throw new Error("内容包含不支持的字符或词句，请换一句更自然的表达");
          }

          const cleanLabel = rawLabel.slice(0, 60);
          const rawTag = rawShortTagInput
            ? rawShortTagInput
            : customLabel && (!preset || customLabel !== preset.label)
              ? cleanLabel.slice(0, 8)
              : preset?.shortTag || cleanLabel.slice(0, 8);
          const cleanTag = rawTag.slice(0, 16);

          const capsule: TonightCapsuleState = {
            date: getSleepCycleDateStr(effectiveNow),
            capsuleId: preset && !customLabel ? preset.id : preset?.id || "custom",
            label: cleanLabel,
            shortTag: cleanTag,
            savedAt: effectiveNow.toISOString(),
            unsealedAt: null,
          };
          responseMeta = {
            capsule,
            message: `明天的小礼物已存好。`,
          };
          return {
            ...current,
            tonightCapsule: capsule,
          };
        }

        if (body.mode === "unseal_capsule") {
          const pending = current.pendingMorningCapsule ?? null;
          const tonight = current.tonightCapsule ?? null;
          const requestedId = typeof body.capsuleId === "string" ? body.capsuleId.trim() : "";

          let slot: "pending" | "tonight" | null = null;
          if (body.target === "tonight" && tonight) {
            slot = "tonight";
          } else if (body.target === "pending" && pending) {
            slot = "pending";
          } else if (
            requestedId &&
            tonight?.capsuleId === requestedId &&
            pending?.capsuleId !== requestedId
          ) {
            slot = "tonight";
          } else if (pending && !pending.unsealedAt) {
            slot = "pending";
          } else if (tonight && !tonight.unsealedAt) {
            slot = "tonight";
          } else if (pending) {
            slot = "pending";
          } else if (tonight) {
            slot = "tonight";
          }

          if (!slot) {
            throw new Error("目前还没有待拆封的小确幸胶囊");
          }

          const source = slot === "pending" ? pending! : tonight!;
          const unsealed: TonightCapsuleState = {
            ...source,
            unsealedAt: source.unsealedAt || effectiveNow.toISOString(),
          };
          const morningPrompt = getCapsuleMorningPrompt(unsealed);
          responseMeta = {
            capsule: unsealed,
            morningPrompt,
            message: morningPrompt,
          };

          return slot === "pending"
            ? { ...current, pendingMorningCapsule: unsealed }
            : { ...current, tonightCapsule: unsealed };
        }

        if (body.mode === "record_morning_feel") {
          if (!isValidMorningEnergy(body.energy)) {
            throw new Error("体感选项无效，请选择 fresh、okay 或 groggy");
          }
          if (body.date !== undefined && !isValidIsoDate(body.date)) {
            throw new Error("日期格式无效，请使用 YYYY-MM-DD");
          }
          const energy = body.energy;
          const explicitDate = body.date;
          const targetDate = explicitDate ?? new Date(effectiveNow.getTime()+8*3600000).toISOString().slice(0,10);

          const calendarDays = targetDate
            ? current.calendarDays.map((day) =>
                day.date === targetDate ? { ...day, morningEnergy: energy } : day,
              )
            : current.calendarDays;

          const shouldUpdateLatestWake =
            !explicitDate || explicitDate === current.latestWakeEvent.date;

          responseMeta = {
            morningEnergy: energy,
            message: `已记下今早体感：${getMorningEnergyLabel(energy)}。`,
          };

          return {
            ...current,
            calendarDays,
            morningFeels: {...current.morningFeels,[targetDate]:energy},
            latestWakeEvent: shouldUpdateLatestWake
              ? { ...current.latestWakeEvent, morningEnergy: energy }
              : current.latestWakeEvent,
          };
        }

        if (body.mode === "custom_plan") {
          const reason = typeof body.reason === "string" ? body.reason.trim() : "";
          const action = typeof body.customActionLabel === "string" ? body.customActionLabel.trim() : "";
          if (!reason || !action || reason.length > 48 || action.length > 80) throw new Error("请写下今晚的阻碍和应对方法");
          if (findSleepAppGuardrailViolations(reason + " " + action).length) throw new Error("请换个说法再试一次");
          const prior = current.reasonPresets.find(p=>p.label === reason);
          const preset = prior || {id:"own_"+randomUUID(),label:reason,shortLabel:reason.slice(0,12),
            regretHint:"今晚先试试自己选的小动作。",actions:[]};
          const step = prior?.actions.find(a=>a.label===action) ||
            {id:"act_"+randomUUID(),label:action,shortTag:action.slice(0,8)};
          const updated = {...preset,actions:[step,...preset.actions.filter(a=>a.id!==step.id)]};
          return {...current,reasonPresets:prior ? current.reasonPresets.map(p=>p.id===updated.id?updated:p) : [...current.reasonPresets,updated],
            tonightPlan:{...current.tonightPlan,reasonId:updated.id,actionId:step.id,actionLabel:step.label,
              actionShortTag:step.shortTag,completed:false,completedAt:null,updatedAt:effectiveNow.toISOString()}};
        }

        if (body.mode === "update_preset") {
          const rawActionLabel =
            typeof body.customActionLabel === "string" ? body.customActionLabel.trim() : "";
          const rawShortTag = typeof body.shortTag === "string" ? body.shortTag.trim() : "";
          if (!body.reasonId || !rawActionLabel) {
            throw new Error("请选择晚睡原因分组并填写自定义小动作");
          }
          const violations = findSleepAppGuardrailViolations(`${rawActionLabel} ${rawShortTag}`);
          if (violations.length > 0) {
            throw new Error("动作文案包含不支持的字符或词句，请换一句更自然的表达");
          }
          const cleanLabel = rawActionLabel.slice(0, 80);
          const targetExists = current.reasonPresets.some((p) => p.id === body.reasonId);
          if (!targetExists) {
            throw new Error("未找到对应的晚睡原因分组");
          }
          const newAction = {
            id:
              typeof body.actionId === "string" && body.actionId.trim()
                ? body.actionId.trim().slice(0, 48)
                : `act_${randomUUID().slice(0, 6)}`,
            label: cleanLabel,
            shortTag: (rawShortTag || cleanLabel.slice(0, 6)).slice(0, 16),
          };
          const reasonPresets = current.reasonPresets.map((preset) => {
            if (preset.id !== body.reasonId) return preset;
            const filtered = preset.actions.filter((a) => a.id !== newAction.id);
            return {
              ...preset,
              actions: [newAction, ...filtered].slice(0, 6),
            };
          });
          return {
            ...current,
            reasonPresets,
            tonightPlan: {
              ...current.tonightPlan,
              reasonId: body.reasonId,
              actionId: newAction.id,
              actionLabel: newAction.label,
              actionShortTag: newAction.shortTag,
              completed: false,
              completedAt: null,
              updatedAt: effectiveNow.toISOString(),
            },
          };
        }

        const chosenReasonId = body.reasonId || current.tonightPlan.reasonId;
        const preset =
          current.reasonPresets.find((r) => r.id === chosenReasonId) ?? current.reasonPresets[0];
        const chosenAction =
          preset.actions.find((a) => a.id === body.actionId) ??
          preset.actions[0] ?? {
            id: "act_custom",
            label: "把手机放远一点，早点上床闭眼",
            shortTag: "早点休息",
          };

        return {
          ...current,
          tonightPlan: {
            ...current.tonightPlan,
            reasonId: preset.id,
            actionId: chosenAction.id,
            actionLabel: chosenAction.label,
            actionShortTag: chosenAction.shortTag,
            completed: false,
            completedAt: null,
            updatedAt: effectiveNow.toISOString(),
          },
        };
      },
      effectiveNow,
    );

    const notifications = buildAllDailyNotifications(nextState, effectiveNow);
    const extraPayload: Record<string, unknown> = {};
    if (responseMeta.message) extraPayload.message = responseMeta.message;
    if (responseMeta.capsule !== undefined) extraPayload.capsule = responseMeta.capsule;
    if (responseMeta.morningPrompt) extraPayload.morningPrompt = responseMeta.morningPrompt;
    if (responseMeta.morningEnergy) {
      extraPayload.morningEnergy = responseMeta.morningEnergy;
      extraPayload.personalProof = computePersonalBodyFeelProof(nextState.calendarDays);
    }

    const response = NextResponse.json({
      ok: true,
      ...extraPayload,
      state: nextState,
      notifications,
    });
    return attachVisitorCookie(response, visitor);
  } catch (err) {
    return NextResponse.json(
      { ok: false, error: err instanceof Error ? err.message : "保存今晚计划失败" },
      { status: 400 },
    );
  }
}
