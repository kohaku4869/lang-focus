// Lặng companion: while the desktop app is in "allow only" mode, every http(s)
// page that is not on the allow list is redirected to blocked.html.
// The app is asked for the rules on 127.0.0.1; each request also tells the app
// this browser's extension is alive (no extension = browser treated as not allowed).

const API = "http://127.0.0.1:47811/rules";
const BLOCKED = chrome.runtime.getURL("blocked.html");

function browserFamily() {
  const ua = navigator.userAgent;
  if (ua.includes("Edg/")) return "edge";
  if (ua.includes("coc_coc_browser") || ua.includes("CocCoc")) return "coccoc";
  if (ua.includes("OPR/")) return "opera";
  if (ua.includes("Vivaldi")) return "vivaldi";
  if (navigator.brave) return "brave";
  return "chrome";
}

let rules = { active: false, allow: [] };

function hostAllowed(host, allow) {
  host = host.toLowerCase().replace(/\.$/, "");
  return allow.some((d) => host === d || host.endsWith("." + d));
}

function urlAllowed(url) {
  if (!/^https?:/i.test(url)) return true; // new tab, settings, extensions, files…
  try {
    return hostAllowed(new URL(url).hostname, rules.allow);
  } catch {
    return true;
  }
}

async function fetchRules() {
  try {
    const r = await fetch(`${API}?b=${browserFamily()}`, { headers: { "X-Lang": "1" }, cache: "no-store" });
    if (!r.ok) throw new Error(r.status);
    rules = await r.json();
  } catch {
    rules = { active: false, allow: [] }; // app not running: nothing to enforce
  }
}

async function applyRules() {
  const old = await chrome.declarativeNetRequest.getDynamicRules();
  const add = [];
  if (rules.active) {
    add.push({
      id: 1,
      priority: 1,
      action: { type: "redirect", redirect: { regexSubstitution: `${BLOCKED}#\\0` } },
      condition: { regexFilter: "^https?://.*", resourceTypes: ["main_frame"] },
    });
    if (rules.allow.length) {
      add.push({
        id: 2,
        priority: 2,
        action: { type: "allow" },
        condition: { requestDomains: rules.allow, resourceTypes: ["main_frame"] },
      });
    }
  }
  await chrome.declarativeNetRequest.updateDynamicRules({ removeRuleIds: old.map((r) => r.id), addRules: add });
}

/** Send already-open tabs that are not allowed to the block page. */
async function sweepTabs() {
  if (!rules.active) return;
  for (const tab of await chrome.tabs.query({})) {
    if (tab.url && !urlAllowed(tab.url)) {
      chrome.tabs.update(tab.id, { url: `${BLOCKED}#${tab.url}` });
    }
  }
}

let last = 0;
async function refresh(force = false) {
  if (!force && Date.now() - last < 4000) return;
  last = Date.now();
  await fetchRules();
  await applyRules();
  await sweepTabs();
}

chrome.runtime.onInstalled.addListener(() => refresh(true));
chrome.runtime.onStartup.addListener(() => refresh(true));
chrome.alarms.create("lang-refresh", { periodInMinutes: 0.5 });
chrome.alarms.onAlarm.addListener(() => refresh(true));
chrome.tabs.onUpdated.addListener((id, info) => {
  if (info.url) refresh().then(() => rules.active && !urlAllowed(info.url) && chrome.tabs.update(id, { url: `${BLOCKED}#${info.url}` }));
});
chrome.runtime.onMessage.addListener((msg, _sender, reply) => {
  if (msg === "rules") {
    refresh(true).then(() => reply(rules));
    return true;
  }
});
refresh(true);
