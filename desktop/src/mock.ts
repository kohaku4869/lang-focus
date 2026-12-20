/**
 * In-memory stand-in for the Rust backend, used only by `npm run dev` in a plain
 * browser (no Tauri). Lets the UI be previewed and reviewed without admin rights.
 */
import type { AppState, Group } from "./api";

const now = () => Math.floor(Date.now() / 1000);
const day = (offset: number) => {
  const d = new Date();
  d.setDate(d.getDate() - offset);
  return d.toISOString().slice(0, 10);
};

const groups: Group[] = [
  { name: "Mạng xã hội", icon: "users", domains: ["facebook.com", "instagram.com", "tiktok.com", "x.com", "threads.net", "reddit.com"] },
  { name: "Video", icon: "video", domains: ["youtube.com", "netflix.com", "twitch.tv"] },
  { name: "Tin tức", icon: "newspaper", domains: ["vnexpress.net", "kenh14.vn", "24h.com.vn", "dantri.com.vn"] },
];

let schedules: { name: string; mode: "block" | "allow"; enabled: boolean; strict: boolean; groups: string[]; days: number[]; start: string; end: string }[] = [
  { name: "Giờ làm việc", mode: "block" as const, enabled: true, strict: false, groups: ["Mạng xã hội", "Video", "Tin tức"], days: [0, 1, 2, 3, 4], start: "08:00", end: "17:30" },
  { name: "Giờ ngủ", mode: "block" as const, enabled: false, strict: true, groups: ["Mạng xã hội", "Video", "Tin tức"], days: [0, 1, 2, 3, 4, 5, 6], start: "23:00", end: "06:30" },
  { name: "Buổi sáng không mạng xã hội", mode: "block" as const, enabled: false, strict: false, groups: ["Mạng xã hội", "Video"], days: [0, 1, 2, 3, 4, 5, 6], start: "06:30", end: "08:00" },
  { name: "Buổi tối học tập", mode: "allow" as const, enabled: false, strict: false, groups: ["Mạng xã hội", "Video"], days: [0, 1, 2, 3, 4], start: "20:00", end: "22:00" },
];

let session: AppState["session"] = null;
let autostart = true;
const allow = { apps: ["code.exe", "chrome.exe", "notion.exe"], domains: ["github.com", "docs.python.org", "notion.so"] };

function scheduleActive(s: { enabled: boolean; days: number[]; start: string; end: string }) {
  if (!s.enabled) return false;
  const toMin = (v: string) => Number(v.slice(0, 2)) * 60 + Number(v.slice(3, 5));
  const d = new Date();
  const t = d.getHours() * 60 + d.getMinutes();
  const wd = (d.getDay() + 6) % 7;
  const [a, b] = [toMin(s.start), toMin(s.end)];
  if (a === b) return s.days.includes(wd);
  if (a < b) return s.days.includes(wd) && t >= a && t < b;
  return (s.days.includes(wd) && t >= a) || (s.days.includes((wd + 6) % 7) && t < b);
}

function state(): AppState {
  const live = session && session.end > now() ? session : null;
  return {
    now: now(),
    groups,
    schedules: schedules.map((s) => {
      const active = scheduleActive(s);
      return { ...s, active, frozen: s.strict && active };
    }),
    session: live,
    reasons: live ? [live.hard ? "Chế độ nghiêm ngặt" : "Phiên tập trung"] : [],
    blockedCount: live ? groups.filter((g) => live.groups.includes(g.name)).reduce((n, g) => n + g.domains.length, 0) : 0,
    locked: !!live?.hard,
    canWriteHosts: true,
    autostart,
    lastError: null,
    week: [5400, 0, 7200, 3000, 9000, 4800, 1500].map((secs, i) => ({ date: day(6 - i), secs })),
    sessionsDone: 12,
    allow,
    allowActive: live?.mode === "allow",
    browsers: [{ family: "chrome", secondsAgo: 12 }],
  };
}

type Args = Record<string, any>;

export async function mockInvoke<T>(cmd: string, a: Args = {}): Promise<T> {
  switch (cmd) {
    case "get_state":
      break;
    case "start_session":
      session = { groups: a.groups, start: now(), end: now() + a.minutes * 60, hard: a.hard, mode: a.mode ?? "block" };
      break;
    case "add_allowed_app": {
      const exe = String(a.exe).toLowerCase().split(/[\\/]/).pop()!.replace(/(\.exe)?$/, ".exe");
      if (!allow.apps.includes(exe)) allow.apps.push(exe);
      return exe as T;
    }
    case "remove_allowed_app":
      allow.apps = allow.apps.filter((x) => x !== a.exe);
      break;
    case "add_allowed_domain":
      allow.domains.push(String(a.domain).replace(/^https?:\/\//, "").replace(/^www\./, "").split("/")[0]);
      break;
    case "remove_allowed_domain":
      allow.domains = allow.domains.filter((x) => x !== a.domain);
      break;
    case "list_windows":
      return [
        { exe: "code.exe", title: "main.rs — lang-focus — Visual Studio Code" },
        { exe: "chrome.exe", title: "GitHub — Google Chrome" },
        { exe: "discord.exe", title: "Discord" },
        { exe: "spotify.exe", title: "Spotify Premium" },
      ] as T;
    case "open_extension_folder":
      return "D:\\lap_trinh\\python\\opal\\desktop\\extension" as T;
    case "extend_session":
      if (session) session.end += a.minutes * 60;
      break;
    case "stop_session":
      if (session?.hard) throw "Phiên nghiêm ngặt không thể dừng sớm.";
      session = null;
      break;
    case "add_group":
      groups.push({ name: a.name, icon: a.icon, domains: [] });
      break;
    case "remove_group":
      groups.splice(groups.findIndex((g) => g.name === a.name), 1);
      break;
    case "add_domain":
      groups.find((g) => g.name === a.group)?.domains.push(a.domain.replace(/^https?:\/\//, "").replace(/^www\./, "").split("/")[0]);
      break;
    case "remove_domain": {
      const g = groups.find((x) => x.name === a.group);
      if (g) g.domains = g.domains.filter((d) => d !== a.domain);
      break;
    }
    case "add_schedule":
      schedules.push({ ...a.schedule, name: a.schedule.name || `Lịch ${a.schedule.start}–${a.schedule.end}`, enabled: true });
      break;
    case "update_schedule":
      schedules[a.index] = { ...a.schedule, enabled: schedules[a.index].enabled };
      break;
    case "set_schedule_enabled":
      schedules[a.index].enabled = a.enabled;
      break;
    case "remove_schedule":
      schedules = schedules.filter((_, i) => i !== a.index);
      break;
    case "set_autostart":
      autostart = a.enabled;
      break;
    default:
      throw `mock: lệnh không hỗ trợ ${cmd}`;
  }
  return (cmd === "get_state" ? state() : undefined) as T;
}
