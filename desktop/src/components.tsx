import { AnimatePresence, motion } from "framer-motion";
import { BarChart3, ListChecks, CalendarClock, Check, CheckCircle2, Minus, ShieldBan, Timer, X, XCircle } from "lucide-react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { createContext, useState, type ReactNode } from "react";
import { useStore } from "./store";

export type Tab = "focus" | "schedules" | "blocklist" | "allow" | "stats";

/** Lets a page switch to another sidebar tab. */
export const NavContext = createContext<(t: Tab) => void>(() => {});

/* ------------------------------------------------------------- titlebar */

export function TitleBar() {
  const win = "__TAURI_INTERNALS__" in window ? getCurrentWindow() : null;
  return (
    <header className="titlebar" data-tauri-drag-region>
      <div className="titlebar__btns">
        <button className="tb-btn" onClick={() => win?.minimize()} aria-label="Thu nhỏ">
          <Minus size={14} strokeWidth={1.75} />
        </button>
        <button
          className="tb-btn tb-btn--close"
          onClick={() => win?.close()}
          aria-label="Đóng"
          title="Đóng cửa sổ — Lặng vẫn chạy ở khay hệ thống"
        >
          <X size={14} strokeWidth={1.75} />
        </button>
      </div>
    </header>
  );
}

/* -------------------------------------------------------------- sidebar */

const NAV: { id: Tab; label: string; icon: ReactNode }[] = [
  { id: "focus", label: "Tập trung", icon: <Timer size={16} strokeWidth={1.75} /> },
  { id: "schedules", label: "Lịch chặn", icon: <CalendarClock size={16} strokeWidth={1.75} /> },
  { id: "blocklist", label: "Danh sách chặn", icon: <ShieldBan size={16} strokeWidth={1.75} /> },
  { id: "allow", label: "Danh sách cho phép", icon: <ListChecks size={16} strokeWidth={1.75} /> },
  { id: "stats", label: "Thống kê", icon: <BarChart3 size={16} strokeWidth={1.75} /> },
];

export function Sidebar({ tab, onChange }: { tab: Tab; onChange: (t: Tab) => void }) {
  const { state } = useStore();
  const active = !!state && state.reasons.length > 0;
  return (
    <aside className="sidebar">
      <div className="sidebar__brand" data-tauri-drag-region>
        <span className="logo" aria-hidden>
          <ShieldBan size={14} strokeWidth={2} />
        </span>
        <span data-tauri-drag-region>Lặng</span>
      </div>

      <nav className="nav">
        {NAV.map((n) => (
          <button key={n.id} className={`nav-item ${tab === n.id ? "is-active" : ""}`} onClick={() => onChange(n.id)}>
            {n.icon}
            <span>{n.label}</span>
          </button>
        ))}
      </nav>

      {state && (
        <div className="sidebar__status">
          <span className={`dot ${active ? "dot--on" : ""}`} />
          <div className="sidebar__status-text">
            <span className="strong">{active ? "Đang chặn" : "Không chặn"}</span>
            <span className="text-3">
              {active ? `${state.blockedCount} trang · ${state.reasons[0]}` : "Chưa có phiên hay lịch nào chạy"}
            </span>
          </div>
        </div>
      )}
    </aside>
  );
}

/* --------------------------------------------------------------- toasts */

export function Toasts() {
  const { toasts } = useStore();
  return (
    <div className="toasts">
      <AnimatePresence>
        {toasts.map((t) => (
          <motion.div
            key={t.id}
            className={`toast toast--${t.kind}`}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 8 }}
            transition={{ duration: 0.16 }}
          >
            {t.kind === "error" ? <XCircle size={16} strokeWidth={1.75} /> : <CheckCircle2 size={16} strokeWidth={1.75} />}
            <span>{t.text}</span>
          </motion.div>
        ))}
      </AnimatePresence>
    </div>
  );
}

/* ----------------------------------------------------------- primitives */

export function Switch({
  on,
  onChange,
  disabled,
  label,
}: {
  on: boolean;
  onChange: (v: boolean) => void;
  disabled?: boolean;
  label?: string;
}) {
  return (
    <button
      role="switch"
      aria-checked={on}
      aria-label={label}
      disabled={disabled}
      className={`switch ${on ? "is-on" : ""}`}
      onClick={() => onChange(!on)}
    >
      <span className="switch__knob" />
    </button>
  );
}

export function Checkbox({ checked }: { checked: boolean }) {
  return <span className={`checkbox ${checked ? "is-checked" : ""}`}>{checked && <Check size={12} strokeWidth={2.5} />}</span>;
}

export function Dialog({
  open,
  onClose,
  title,
  description,
  footer,
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  footer?: ReactNode;
  children: ReactNode;
}) {
  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="overlay"
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.12 }}
          onMouseDown={(e) => e.target === e.currentTarget && onClose()}
        >
          <motion.div
            className="dialog"
            role="dialog"
            aria-modal
            initial={{ opacity: 0, scale: 0.98, y: 6 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.98, y: 6 }}
            transition={{ duration: 0.14 }}
          >
            <div className="dialog__head">
              <div>
                <h3>{title}</h3>
                {description && <p className="text-2">{description}</p>}
              </div>
              <button className="btn-icon" onClick={onClose} aria-label="Đóng">
                <X size={16} strokeWidth={1.75} />
              </button>
            </div>
            <div className="dialog__body">{children}</div>
            {footer && <div className="dialog__foot">{footer}</div>}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}

/** Neutral monogram for a domain. */
export function Monogram({ domain }: { domain: string }) {
  return <span className="monogram">{domain[0]?.toUpperCase()}</span>;
}

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: string; actions?: ReactNode }) {
  return (
    <div className="page-header">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="text-2">{subtitle}</p>}
      </div>
      {actions && <div className="page-header__actions">{actions}</div>}
    </div>
  );
}

export function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <div className="field">
      <div className="field__label">
        <span>{label}</span>
        {hint && <span className="text-3">{hint}</span>}
      </div>
      {children}
    </div>
  );
}

/** 24-hour HH:MM input that does not depend on the OS/browser locale. */
export function TimeInput({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const normalize = (raw: string) => {
    const digits = raw.replace(/\D/g, "").slice(0, 4);
    if (digits.length < 3) return digits;
    return `${digits.slice(0, digits.length - 2)}:${digits.slice(-2)}`;
  };
  const finish = (raw: string) => {
    const m = raw.match(/^(\d{1,2}):?(\d{2})$/);
    if (!m) return onChange("00:00");
    const h = Math.min(23, Number(m[1]));
    const min = Math.min(59, Number(m[2]));
    onChange(`${String(h).padStart(2, "0")}:${String(min).padStart(2, "0")}`);
  };
  return (
    <input
      className="input mono"
      inputMode="numeric"
      placeholder="HH:MM"
      maxLength={5}
      value={value}
      onChange={(e) => onChange(normalize(e.target.value))}
      onBlur={(e) => finish(e.target.value)}
    />
  );
}

/**
 * Site favicon via DuckDuckGo's icon service (works even while the site itself is
 * blocked by the hosts file). Falls back to a monogram if no icon is available.
 */
export function Favicon({ domain }: { domain: string }) {
  const [failed, setFailed] = useState(false);
  if (failed) return <Monogram domain={domain} />;
  return (
    <span className="favicon">
      <img
        src={`https://icons.duckduckgo.com/ip3/${encodeURIComponent(domain)}.ico`}
        alt=""
        loading="lazy"
        referrerPolicy="no-referrer"
        onError={() => setFailed(true)}
      />
    </span>
  );
}
