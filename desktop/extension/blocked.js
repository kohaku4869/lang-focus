// Shows which site was blocked and reopens it once "allow only" mode ends.
const target = decodeURIComponent(location.hash.slice(1));
let host = target;
try {
  host = new URL(target).hostname;
} catch {}
document.getElementById("host").textContent = host;
document.getElementById("back").addEventListener("click", () => history.length > 1 ? history.back() : window.close());

async function check() {
  const rules = await chrome.runtime.sendMessage("rules").catch(() => null);
  if (!rules) return;
  const allowed = !rules.active || rules.allow.some((d) => host === d || host.endsWith("." + d));
  if (allowed && /^https?:/i.test(target)) location.replace(target);
}
setInterval(check, 15000);
check();
