import { invoke as tauriInvoke } from "@tauri-apps/api/core";
import { mockInvoke } from "./mock";

// In a plain browser during `npm run dev` there is no Rust backend: use an in-memory mock.
const inTauri = "__TAURI_INTERNALS__" in window;
const invoke: typeof tauriInvoke = (cmd, args) =>
  inTauri || !import.meta.env.DEV ? tauriInvoke(cmd, args) : mockInvoke(cmd, args as Record<string, unknown>);

export interface Group {
  name: string;
  icon: string;
  domains: string[];
}

export type Mode = "block" | "allow";

export interface AllowList {
  apps: string[];
  domains: string[];
}

export interface ScheduleInput {
  mode: Mode;
  name: string;
  groups: string[];
  days: number[];
  start: string;
  end: string;
  strict: boolean;
}

export interface Schedule {
  mode: Mode;
  name: string;
  enabled: boolean;
  strict: boolean;
  /** Strict and running: cannot be edited, disabled or deleted right now. */
  frozen: boolean;
  groups: string[];
  days: number[];
  start: string;
  end: string;
  active: boolean;
}

export interface Session {
  groups: string[];
  start: number;
  end: number;
  hard: boolean;
  mode: Mode;
}

export interface AppState {
  now: number;
  groups: Group[];
  schedules: Schedule[];
  session: Session | null;
  reasons: string[];
  blockedCount: number;
  locked: boolean;
  canWriteHosts: boolean;
  autostart: boolean;
  lastError: string | null;
  week: { date: string; secs: number }[];
  sessionsDone: number;
  allow: AllowList;
  allowActive: boolean;
  /** Browser family -> seconds since its extension last reported. */
  browsers: { family: string; secondsAgo: number }[];
}

export const api = {
  state: () => invoke<AppState>("get_state"),
  startSession: (groups: string[], minutes: number, hard: boolean, mode: Mode = "block") =>
    invoke<void>("start_session", { groups, minutes, hard, mode }),
  extendSession: (minutes: number) => invoke<void>("extend_session", { minutes }),
  stopSession: () => invoke<void>("stop_session"),
  addGroup: (name: string, icon: string) => invoke<void>("add_group", { name, icon }),
  removeGroup: (name: string) => invoke<void>("remove_group", { name }),
  addDomain: (group: string, domain: string) => invoke<string>("add_domain", { group, domain }),
  removeDomain: (group: string, domain: string) => invoke<void>("remove_domain", { group, domain }),
  addSchedule: (schedule: ScheduleInput) => invoke<void>("add_schedule", { schedule }),
  updateSchedule: (index: number, schedule: ScheduleInput) => invoke<void>("update_schedule", { index, schedule }),
  setScheduleEnabled: (index: number, enabled: boolean) => invoke<void>("set_schedule_enabled", { index, enabled }),
  removeSchedule: (index: number) => invoke<void>("remove_schedule", { index }),
  setAutostart: (enabled: boolean) => invoke<void>("set_autostart", { enabled }),
  addAllowedApp: (exe: string) => invoke<string>("add_allowed_app", { exe }),
  removeAllowedApp: (exe: string) => invoke<void>("remove_allowed_app", { exe }),
  addAllowedDomain: (domain: string) => invoke<string>("add_allowed_domain", { domain }),
  removeAllowedDomain: (domain: string) => invoke<void>("remove_allowed_domain", { domain }),
  listWindows: () => invoke<{ exe: string; title: string }[]>("list_windows"),
  openExtensionFolder: () => invoke<string>("open_extension_folder"),
};

/** Browsers the companion extension supports, keyed by exe name. */
export const BROWSERS: Record<string, { family: string; label: string }> = {
  "chrome.exe": { family: "chrome", label: "Google Chrome" },
  "msedge.exe": { family: "edge", label: "Microsoft Edge" },
  "browser.exe": { family: "coccoc", label: "Cốc Cốc" },
  "brave.exe": { family: "brave", label: "Brave" },
  "opera.exe": { family: "opera", label: "Opera" },
  "vivaldi.exe": { family: "vivaldi", label: "Vivaldi" },
  "firefox.exe": { family: "firefox", label: "Firefox (chưa hỗ trợ)" },
};

export const DAY_LABELS = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"];

export function describeDays(days: number[]): string {
  const k = [...days].sort().join(",");
  if (k === "0,1,2,3,4,5,6") return "Mỗi ngày";
  if (k === "0,1,2,3,4") return "Thứ 2 – Thứ 6";
  if (k === "5,6") return "Cuối tuần";
  return [...days].sort().map((d) => DAY_LABELS[d]).join(" · ");
}

export function fmtClock(secs: number): string {
  secs = Math.max(0, Math.floor(secs));
  const h = Math.floor(secs / 3600);
  const m = Math.floor((secs % 3600) / 60);
  const s = secs % 60;
  const mm = String(m).padStart(2, "0");
  const ss = String(s).padStart(2, "0");
  return h > 0 ? `${h}:${mm}:${ss}` : `${mm}:${ss}`;
}

export function fmtDuration(secs: number): string {
  const h = Math.floor(secs / 3600);
  const m = Math.round((secs % 3600) / 60);
  if (h && m) return `${h} giờ ${m} phút`;
  if (h) return `${h} giờ`;
  return `${m} phút`;
}

export function errText(e: unknown): string {
  return typeof e === "string" ? e : e instanceof Error ? e.message : JSON.stringify(e);
}
