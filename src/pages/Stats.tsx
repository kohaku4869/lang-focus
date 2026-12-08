import { CheckCircle2, AlertCircle } from "lucide-react";
import { api, fmtDuration } from "../api";
import { PageHeader, Switch } from "../components";
import { useStore } from "../store";

const WEEKDAY = ["CN", "T2", "T3", "T4", "T5", "T6", "T7"];

function hoursLabel(secs: number) {
  if (secs === 0) return "–";
  const h = secs / 3600;
  return h >= 1 ? `${h.toFixed(1).replace(".0", "").replace(".", ",")}g` : `${Math.round(secs / 60)}p`;
}

export default function StatsPage() {
  const { state, run } = useStore();
  if (!state) return null;

  const today = state.week[state.week.length - 1]?.secs ?? 0;
  const total = state.week.reduce((n, d) => n + d.secs, 0);
  const max = Math.max(3600, ...state.week.map((d) => d.secs));
  const avg = total / 7;
  let streak = 0;
  for (let i = state.week.length - 1; i >= 0 && state.week[i].secs > 0; i--) streak++;

  const kpis = [
    { label: "Hôm nay", value: fmtDuration(today) },
    { label: "7 ngày qua", value: fmtDuration(total) },
    { label: "Trung bình mỗi ngày", value: fmtDuration(avg) },
    { label: "Chuỗi ngày tập trung", value: `${streak} ngày` },
  ];

  return (
    <div className="page">
      <PageHeader title="Thống kê" subtitle="Thời gian tập trung được tính từ các phiên bạn đã chạy." />

      <div className="kpis">
        {kpis.map((k) => (
          <div key={k.label} className="panel kpi">
            <span className="text-2">{k.label}</span>
            <span className="kpi__value">{k.value}</span>
          </div>
        ))}
      </div>

      <div className="panel chart">
        <div className="chart__head">
          <span className="strong">Thời gian tập trung theo ngày</span>
          <span className="text-3">{state.sessionsDone} phiên đã hoàn thành</span>
        </div>
        <div className="bars">
          {state.week.map((d, i) => {
            const isToday = i === state.week.length - 1;
            return (
              <div key={d.date} className="bar" title={`${d.date}: ${fmtDuration(d.secs)}`}>
                <span className="bar__value text-3">{hoursLabel(d.secs)}</span>
                <div className="bar__track">
                  <div className={`bar__fill ${isToday ? "is-today" : ""}`} style={{ height: `${(d.secs / max) * 100}%` }} />
                </div>
                <span className={`bar__label ${isToday ? "strong" : "text-3"}`}>{isToday ? "Hôm nay" : WEEKDAY[new Date(d.date).getDay()]}</span>
              </div>
            );
          })}
        </div>
      </div>

      <h2 className="section-title">Cài đặt</h2>
      <div className="panel settings">
        <div className="option">
          <div className="option__text">
            <span className="strong">Khởi động cùng Windows</span>
            <span className="text-2">Chạy ngầm ở khay hệ thống mỗi khi đăng nhập, không cần xác nhận quyền.</span>
          </div>
          <Switch
            on={state.autostart}
            label="Khởi động cùng Windows"
            onChange={(v) => run(() => api.setAutostart(v), v ? "Đã bật khởi động cùng Windows" : "Đã tắt khởi động cùng Windows")}
          />
        </div>
        <div className="option">
          <div className="option__text">
            <span className="strong">Trạng thái</span>
            <span className="text-2">{state.lastError ?? "Lặng đang hoạt động bình thường và có quyền chỉnh file hosts."}</span>
          </div>
          {state.lastError ? (
            <AlertCircle size={18} strokeWidth={1.75} className="c-danger" />
          ) : (
            <CheckCircle2 size={18} strokeWidth={1.75} className="c-success" />
          )}
        </div>
      </div>
    </div>
  );
}
