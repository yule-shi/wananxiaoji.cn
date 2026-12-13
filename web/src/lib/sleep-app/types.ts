export type StayUpReasonId =
  | "ddl_rush"
  | "busy_phone"
  | "low_mood"
  | "depleted_revenge"
  | (string & {});

export type ExperienceBlockerId =
  | "ddl_sudden"
  | "phone_hook"
  | "dorm_or_mood"
  | "revenge_play";

export type MorningEnergyLevel = "fresh" | "okay" | "groggy";

export interface MorningCapsulePreset {
  id: string;
  label: string;
  shortTag: string;
  morningPrompt: string;
}

export interface TonightCapsuleState {
  date: string; // YYYY-MM-DD in Asia/Shanghai
  capsuleId: string;
  label: string;
  shortTag: string;
  savedAt: string; // ISO-8601
  unsealedAt: string | null;
}

export interface AdaptiveSleepWindow {
  targetBedtime: string;
  gentleWindowTime: string;
  isSteppingStone: boolean;
  coachCopy: string;
  recentShiftMinutes: number;
  recentMedianBedtime?: string | null;
}

export interface PersonalBodyFeelProof {
  totalRatedDays: number;
  goodHabitFreshPct: number | null;
  baselineFreshPct: number | null;
  summaryLine: string;
  hasEnoughData: boolean;
  goodHabitCount?: number;
  goodHabitFreshCount?: number;
  baselineCount?: number;
  baselineFreshCount?: number;
}

export type WearableSource =
  | "apple_watch"
  | "xiaomi_band"
  | "huawei_band"
  | "phone_wakeup";

export type DdlSource = "canvas" | "apple" | "xiaomi" | "huawei" | "manual" | "chaoxing" | "sjtu";

export type NavScheme = "dots";

export type AppTheme = "warm" | "night";

export interface MicroActionOption {
  id: string;
  label: string;
  shortTag: string;
}

export interface ReasonPreset {
  id: StayUpReasonId;
  label: string;
  shortLabel: string;
  regretHint: string;
  actions: MicroActionOption[];
}

export interface SleepDayRecord {
  date: string; // YYYY-MM-DD in Asia/Shanghai
  xiaomiDeepMinutes?:number; xiaomiAwakeCount?:number;
  xiaomiStart?:number; xiaomiEnd?:number; xiaomiSleepMinutes?:number;
  bedtime: string; // HH:mm
  wakeTime: string; // HH:mm
  isEarlySleep: boolean;
  sleepQuality: "good" | "suboptimal";
  wearableSource: WearableSource;
  reasonId: StayUpReasonId;
  actionId: string;
  actionLabel: string;
  actionShortTag: string;
  actionCompleted: boolean;
  experienceBlocker?: ExperienceBlockerId | null;
  morningEnergy?: MorningEnergyLevel | null;
  isGentleShiftWin?: boolean;
  statusNote: string;
}

export interface ImportedReview {
  sourceId?:string;venueIncomplete?:boolean;venueProjectMissing?:boolean;
  reviewRequired?:boolean;reviewSource?:string;reviewedSource?:string;reviewedAt?:string;
  sourceValues?:Record<string,string>;sourceReadAt?:string;
}
export interface ReviewDetails {title:string;location:string;reviewSource:string;dueAt?:string;startsAt?:string;endsAt?:string;}
export interface AppDdlItem extends ImportedReview {
  hidden?: boolean;
  id: string;
  uid?: string;
  title: string;
  courseOrGroup: string;
  busyUntil?:string;
  dueAt: string; // ISO-8601
  scheduledAt?:string;scheduledForDate?:string;
  syncOrigin?:string;
  partialDeadline?:string;
  estimatedDueAt?: string;
  estimateReadAt?: string;
  deadlineNote?: string;
  source: DdlSource;
  completed: boolean;
  completedAt: string | null;
  scheduledToday: boolean;
  url?: string;
  sourceMissing?: boolean;
  sourceStatus?: string;
  kind?:string;origin?:string;sourceStatusLabel?:string;
  campusItem?:boolean; patternItem?:boolean; startsAt?:string; endsAt?:string;
  location?:string; timeText?:string; timeConfirmed?:boolean; status?:string; userMuted?:boolean; eventDate?:string;
}

export interface CampusEvent extends ImportedReview {
  id: string; origin: string; kind: "class" | "exam" | "reservation";
  title: string; location?: string; startsAt?: string; endsAt?: string; date?: string;
  timeText?: string; timeConfirmed: boolean; status: "active" | "cancelled" | "needs_confirmation";
  sourceStatus?: string; userMuted?: boolean; userConfirmed?: boolean;
  scheduledAt?:string;
  completed?:boolean;completedAt?:string|null;hidden?:boolean;scheduledToday?:boolean;scheduledForDate?:string;
}
export interface CampusCoursePattern {
  id: string; title: string; weekday: number; weeks: string; periods: string;
  location?: string; teacher?: string; termKey: string;
  hidden?:boolean;
}

export interface TonightPlan {
  date: string; // YYYY-MM-DD in Asia/Shanghai
  reasonId: StayUpReasonId;
  actionId: string;
  actionLabel: string;
  actionShortTag: string;
  completed: boolean;
  updatedAt: string;
  completedAt: string | null;
  snoozedUntil?: string | null;
  leisureAllowanceUntil?: string | null;
}

export interface PushChannelConfig {
  webPushEnabled: boolean;
  barkUrl: string;
  ntfyTopic: string;
}

export interface SleepAppProfile {
  displayName: string;
  windDownTime: string; // HH:mm e.g. "23:00"
  targetBedtime: string; // HH:mm e.g. "23:30"
  wakeTimeTarget: string; // HH:mm e.g. "07:30"
  wearableBrand: WearableSource;
  navScheme: NavScheme;
  theme: AppTheme;
  ddlDeleteOnComplete: boolean;
  isDemoData?: boolean;
  pushChannels: PushChannelConfig;
}

export interface WakeEventSummary {
  date: string;
  wakeTime: string;
  bedtime: string;
  isEarlySleep: boolean;
  sleepQuality: "good" | "suboptimal";
  wearableSource: WearableSource;
  sourceDeviceLabel: string;
  yesterdayActionLabel: string;
  yesterdayActionCompleted: boolean;
  headline: string;
  supportingCopy: string;
  achievementTag: string;
  morningEnergy?: MorningEnergyLevel | null;
}

export interface SleepAppState {
  morningFeels?: Record<string,MorningEnergyLevel>;
  campusEvents?: CampusEvent[];
  campusCoursePatterns?: CampusCoursePattern[];
  campusTerm?: {year:number;semester:string;confirmed:boolean;weekOneMonday:string};
  userId: string;
  profile: SleepAppProfile;
  reasonPresets: ReasonPreset[];
  tonightPlan: TonightPlan;
  tonightCapsule?: TonightCapsuleState | null;
  pendingMorningCapsule?: TonightCapsuleState | null;
  calendarDays: SleepDayRecord[];
  ddlItems: AppDdlItem[];
  latestWakeEvent: WakeEventSummary;
  updatedAt: string;
}

export interface MorningWakeNotification {
  title: string;
  body: string;
  badgeText: string;
  sourceLabel: string;
  tone: "praise_sleep" | "praise_effort" | "experience";
}

export interface MorningPlanPromptNotification {
  title: string;
  body: string;
  adaptedFromBlockerLabel?: string | null;
  reasons: ReasonPreset[];
}

export interface DdlNudgeNotification {
  hasUrgent: boolean;
  title: string;
  body: string;
  ddlId: string | null;
  ddlTitle: string | null;
  dueLabel: string | null;
}

export interface BedtimeCompanionNotification {
  title: string;
  actionLabel: string;
  reasonLabel: string;
  wishLine: string;
  regretLine: string;
  windDownTime: string;
  channelsSummary: string;
}

export interface SleepAppNotificationsBundle {
  morningWake: MorningWakeNotification;
  morningPlanPrompt: MorningPlanPromptNotification;
  ddlNudge: DdlNudgeNotification;
  bedtimeCompanion: BedtimeCompanionNotification;
  adaptiveWindow?: AdaptiveSleepWindow;
  personalProof?: PersonalBodyFeelProof;
}
