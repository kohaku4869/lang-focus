import { useContext, useEffect, useState } from "react";
import { AppWindow, Globe, Lock, Minus, Plus, Square } from "lucide-react";
import { api, BROWSERS, fmtClock, type Mode } from "../api";
import { Checkbox, Field, NavContext, PageHeader, Switch } from "../components";
import { GroupIcon } from "../icons";
import { useStore } from "../store";

const PRESETS = [15, 25, 45, 60, 90, 120];

function presetLabel(p: number) {
  if (p < 60) return `${p} phút`;
  return p % 60 ? `${Math.floor(p / 60)}g${p % 60}` : `${p / 60} giờ`;
}

function useNow() {
  const [now, setNow] = useState(() => Date.now() / 1000);
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now() / 1000), 500);
    return () => clearInterval(t);
  }, []);
  return now;
}

function Ring({ progress, tone, children }: { progress: number; tone: "idle" | "focus" | "strict"; children: React.ReactNode }) {
  const R = 118;
  const C = 2 * Math.PI * R;
  return (
    <div className={`ring ring--${tone}`}>
      <svg viewBox="0 0 260 260" aria-hidden>
        <circle cx="130" cy="130" r={R} className="ring__track" />
        <circle cx="130" cy="130" r={R} className="ring__value" strokeDasharray={C} strokeDashoffset={C * (1 - progress)} />
      </svg>
      <div className="ring__content">{children}</div>
    </div>
  );
}

function uniqueDomains(groups: { name: string; domains: string[] }[], selected: string[]) {
  const set = new Set<string>();
  for (const g of groups) if (selected.includes(g.name)) g.domains.forEach((d) => set.add(d));
  return set.size;
}

export default function FocusPage() {
  const { state, run } = useStore();
  const now = useNow();
  const [minutes, setMinutes] = useState(25);
  const [strict, setStrict] = useState(false);
  const [picked, setPicked] = useState<string[] | null>(null);
  const [mode, setMode] = useState<Mode>("block");
  const go = useContext(NavContext);

  if (!state) return null;
  const groups = state.groups;
  const selected = (picked ?? groups.map((g) => g.name)).filter((n) => groups.some((g) => g.name === n));
  const session = state.session && state.session.end > now ? state.session : null;

  const toggle = (name: string) =>
    setPicked(selected.includes(name) ? selected.filter((n) => n !== name) : [...selected, name]);

  const progress = session ? Math.min(1, (now - session.start) / (session.end - session.start)) : 0;
  const remaining = session ? session.end - now : minutes * 60;
  const clock = (ts: number) => new Date(ts * 1000).toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" });
  const tone = session ? (session.hard ? "strict" : "focus") : "idle";
  const allowing = session?.mode === "allow";
  const allowCount = `${state.allow.apps.length} ứng dụng · ${state.allow.domains.length} trang web`;

  return (
    <div className="page">
      <PageHeader
        title="Tập trung"
        subtitle={
          allowing
            ? "Chỉ dùng được các ứng dụng và trang web trong danh sách cho phép."
            : session
              ? "Phiên đang chạy. Những trang đã chọn bị chặn trên mọi trình duyệt."
              : "Chặn các trang gây xao nhãng, hoặc chỉ cho phép những gì cần cho công việc."
        }
      />

      <div className="focus">
        <section className="panel focus__timer">
          <Ring progress={progress} tone={tone}>
            <span className="ring__label">
              {session ? (allowing ? "Chỉ cho phép" : session.hard ? "Chế độ nghiêm ngặt" : "Đang tập trung") : "Thời lượng"}
            </span>
            <span className="ring__time">{fmtClock(remaining)}</span>
            <span className="ring__sub">
              {session
                ? `${clock(session.start)} – ${clock(session.end)}`
                : mode === "allow"
                  ? allowCount
                  : `${uniqueDomains(groups, selected)} trang sẽ bị chặn`}
            </span>
          </Ring>

          {session && (
            <div className="focus__actions">
              <button className="btn btn--secondary" onClick={() => run(() => api.extendSession(15), "Đã thêm 15 phút")}>
                <Plus size={15} strokeWidth={1.75} /> Thêm 15 phút
              </button>
              {session.hard ? (
                <span className="btn btn--secondary is-static" title="Phiên nghiêm ngặt không thể dừng sớm">
                  <Lock size={14} strokeWidth={1.75} /> Không thể dừng
                </span>
              ) : (
                <button className="btn btn--danger" onClick={() => run(api.stopSession, "Đã dừng phiên")}>
                  <Square size={13} strokeWidth={2} /> Dừng phiên
                </button>
              )}
            </div>
          )}
        </section>

        <section className="panel focus__form">
          {session && allowing ? (
            <>
              <Field label="Đang cho phép">
                <AllowSummary apps={state.allow.apps} domains={state.allow.domains} />
              </Field>
              <p className="note">
                Chuyển sang ứng dụng khác sẽ bị thu nhỏ và đưa về ứng dụng được phép. Trình duyệt cần có tiện ích Lặng để dùng được.
              </p>
            </>
          ) : session ? (
            <>
              <Field label="Đang chặn">
                <div className="list-rows">
                  {session.groups.map((name) => {
                    const g = groups.find((x) => x.name === name);
                    return (
                      <div key={name} className="row">
                        <span className="row__icon">
                          <GroupIcon name={g?.icon ?? "shield"} />
                        </span>
                        <span className="row__title">{name}</span>
                        <span className="text-3">{g?.domains.length ?? 0} trang</span>
                      </div>
                    );
                  })}
                </div>
              </Field>
              <p className="note">
                Tab đã mở trước khi bắt đầu phiên có thể vẫn tải được trong ít phút. Hãy đóng các tab đó để chặn có hiệu lực ngay.
              </p>
            </>
          ) : (
            <>
              <Field label="Chế độ">
                <div className="segmented">
                  <button className={mode === "block" ? "is-selected" : ""} onClick={() => setMode("block")}>
                    Chặn danh sách
                  </button>
                  <button className={mode === "allow" ? "is-selected" : ""} onClick={() => setMode("allow")}>
                    Chỉ cho phép
                  </button>
                </div>
              </Field>

              <Field label="Thời lượng">
                <div className="duration">
                  <div className="segmented">
                    {PRESETS.map((p) => (
                      <button key={p} className={minutes === p ? "is-selected" : ""} onClick={() => setMinutes(p)}>
                        {presetLabel(p)}
                      </button>
                    ))}
                  </div>
                  <div className="stepper">
                    <button onClick={() => setMinutes((m) => Math.max(5, m - 5))} aria-label="Bớt 5 phút">
                      <Minus size={14} strokeWidth={1.75} />
                    </button>
                    <span>{minutes} phút</span>
                    <button onClick={() => setMinutes((m) => Math.min(720, m + 5))} aria-label="Thêm 5 phút">
                      <Plus size={14} strokeWidth={1.75} />
                    </button>
                  </div>
                </div>
              </Field>

              {mode === "allow" ? (
                <Field label="Danh sách cho phép" hint={allowCount}>
                  {state.allow.apps.length ? (
                    <AllowSummary apps={state.allow.apps} domains={state.allow.domains} />
                  ) : (
                    <div className="empty-inline text-3">Chưa có ứng dụng nào được cho phép.</div>
                  )}
                  <button className="btn btn--secondary" onClick={() => go("allow")}>
                    Chỉnh danh sách cho phép
                  </button>
                </Field>
              ) : (
              <Field label="Nhóm cần chặn" hint={`${selected.length}/${groups.length}`}>
                <div className="list-rows">
                  {groups.map((g) => (
                    <button key={g.name} className="row row--button" onClick={() => toggle(g.name)}>
                      <Checkbox checked={selected.includes(g.name)} />
                      <span className="row__icon">
                        <GroupIcon name={g.icon} />
                      </span>
                      <span className="row__title">{g.name}</span>
                      <span className="text-3">{g.domains.length} trang</span>
                    </button>
                  ))}
                </div>
              </Field>
              )}

              <div className="option">
                <div className="option__text">
                  <span className="strong">Chế độ nghiêm ngặt</span>
                  <span className="text-2">Không thể dừng sớm, xoá lịch hay bớt trang khỏi danh sách chặn cho tới khi hết giờ.</span>
                </div>
                <Switch on={strict} onChange={setStrict} label="Chế độ nghiêm ngặt" />
              </div>

              <button
                className="btn btn--primary btn--block"
                disabled={mode === "allow" ? state.allow.apps.length === 0 : selected.length === 0}
                onClick={() =>
                  run(
                    () => api.startSession(selected, minutes, strict, mode),
                    mode === "allow" ? "Đã bật chế độ chỉ cho phép" : strict ? "Đã bắt đầu phiên nghiêm ngặt" : "Đã bắt đầu phiên tập trung",
                  )
                }
              >
                Bắt đầu {minutes} phút
              </button>
            </>
          )}
        </section>
      </div>
    </div>
  );
}

/** Compact list of what "allow only" mode lets through. */
export function AllowSummary({ apps, domains }: { apps: string[]; domains: string[] }) {
  return (
    <div className="list-rows">
      {apps.map((exe) => (
        <div key={exe} className="row">
          <span className="row__icon">
            <AppWindow size={15} strokeWidth={1.75} />
          </span>
          <span className="row__title">{BROWSERS[exe]?.label ?? exe}</span>
          <span className="text-3">{BROWSERS[exe] ? "trình duyệt" : "ứng dụng"}</span>
        </div>
      ))}
      {domains.length > 0 && (
        <div className="row">
          <span className="row__icon">
            <Globe size={15} strokeWidth={1.75} />
          </span>
          <span className="row__title">{domains.join(", ")}</span>
          <span className="text-3">{domains.length} trang</span>
        </div>
      )}
    </div>
  );
}
