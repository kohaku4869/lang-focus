import { useState } from "react";
import { CalendarClock, Lock, Pencil, Plus, Trash2 } from "lucide-react";
import { api, DAY_LABELS, describeDays, type Schedule, type ScheduleInput } from "../api";
import { Checkbox, Dialog, Field, PageHeader, Switch, TimeInput } from "../components";
import { GroupIcon } from "../icons";
import { useStore } from "../store";

function durationLabel(start: string, end: string) {
  const toMin = (v: string) => Number(v.slice(0, 2)) * 60 + Number(v.slice(3, 5));
  let d = toMin(end) - toMin(start);
  if (d <= 0) d += 24 * 60;
  const h = Math.floor(d / 60);
  const m = d % 60;
  return m ? `${h} giờ ${m} phút` : `${h} giờ`;
}

const EMPTY: ScheduleInput = { mode: "block", name: "", groups: [], days: [0, 1, 2, 3, 4], start: "08:00", end: "17:30", strict: false };

export default function SchedulesPage() {
  const { state, run } = useStore();
  /** null = dialog closed, -1 = creating, >= 0 = editing that index */
  const [editing, setEditing] = useState<number | null>(null);
  const [form, setForm] = useState<ScheduleInput>(EMPTY);

  if (!state) return null;
  const frozenNames = state.schedules.filter((s) => s.frozen).map((s) => `“${s.name}”`);
  const set = <K extends keyof ScheduleInput>(key: K, value: ScheduleInput[K]) => setForm((f) => ({ ...f, [key]: value }));
  const toggleIn = (list: number[] | string[], v: number | string) =>
    (list as (number | string)[]).includes(v) ? (list as (number | string)[]).filter((x) => x !== v) : [...list, v];

  const openCreate = () => {
    setForm({ ...EMPTY, groups: state.groups.map((g) => g.name) });
    setEditing(-1);
  };
  const openEdit = (i: number, s: Schedule) => {
    setForm({ mode: s.mode, name: s.name, groups: [...s.groups], days: [...s.days], start: s.start, end: s.end, strict: s.strict });
    setEditing(i);
  };
  const save = async () => {
    const isNew = editing === -1;
    const ok = await run(
      () => (isNew ? api.addSchedule(form) : api.updateSchedule(editing!, form)),
      isNew ? "Đã tạo lịch" : "Đã lưu thay đổi",
    );
    if (ok) setEditing(null);
  };

  const enabledCount = state.schedules.filter((s) => s.enabled).length;
  const frozenTitle = (s: Schedule) => `Lịch nghiêm ngặt đang chạy — có thể sửa lại sau ${s.end}`;

  return (
    <div className="page">
      <PageHeader
        title="Lịch chặn"
        subtitle={`Tự động chặn theo khung giờ. ${enabledCount} / ${state.schedules.length} lịch đang bật.`}
        actions={
          <button className="btn btn--primary" onClick={openCreate}>
            <Plus size={15} strokeWidth={1.75} /> Lịch mới
          </button>
        }
      />

      {frozenNames.length > 0 && (
        <div className="callout">
          <Lock size={14} strokeWidth={1.75} />
          Lịch nghiêm ngặt {frozenNames.join(", ")} đang chạy nên tạm thời bị khoá. Các lịch khác vẫn chỉnh sửa bình thường.
        </div>
      )}

      {state.schedules.length === 0 ? (
        <div className="empty panel">
          <CalendarClock size={28} strokeWidth={1.5} />
          <span className="strong">Chưa có lịch nào</span>
          <span className="text-2">Tạo lịch để Lặng tự chặn vào giờ làm việc hoặc trước khi ngủ.</span>
          <button className="btn btn--secondary" onClick={openCreate}>
            <Plus size={15} strokeWidth={1.75} /> Tạo lịch
          </button>
        </div>
      ) : (
        <div className="panel table">
          <div className="table__head schedule-grid">
            <span>Tên lịch</span>
            <span>Khung giờ</span>
            <span>Ngày</span>
            <span>Nhóm chặn</span>
            <span className="align-right">Bật</span>
          </div>
          {state.schedules.map((s, i) => (
            <div key={`${i}-${s.name}`} className={`table__row schedule-grid ${s.enabled ? "" : "is-muted"}`}>
              <div className="cell-title">
                <span className="strong">{s.name || `Lịch ${i + 1}`}</span>
                {(s.strict || s.active) && (
                  <div className="badges">
                    {s.active && (
                      <span className="badge badge--live">
                        <span className="dot dot--on" /> Đang chạy
                      </span>
                    )}
                    {s.strict && (
                      <span className="badge badge--strict">
                        <Lock size={11} strokeWidth={2} /> Nghiêm ngặt
                      </span>
                    )}
                  </div>
                )}
              </div>
              <div>
                <span className="mono">
                  {s.start} – {s.end}
                </span>
                <span className="text-3 block">{durationLabel(s.start, s.end)}</span>
              </div>
              <span className="text-2">{describeDays(s.days)}</span>
              <div className="group-icons">
                {s.mode === "allow" && (
                  <span className="chip chip--allow" title="Chỉ dùng được các ứng dụng và trang web trong danh sách cho phép">
                    Chỉ cho phép
                  </span>
                )}
                {s.groups.map((g) => {
                  const grp = state.groups.find((x) => x.name === g);
                  return (
                    <span key={g} className="chip" title={g}>
                      <GroupIcon name={grp?.icon ?? "shield"} size={13} /> {g}
                    </span>
                  );
                })}
              </div>
              <div className="row-actions">
                <button
                  className="btn-icon"
                  disabled={s.frozen}
                  onClick={() => openEdit(i, s)}
                  aria-label={`Sửa lịch ${s.name}`}
                  title={s.frozen ? frozenTitle(s) : "Sửa lịch"}
                >
                  <Pencil size={14} strokeWidth={1.75} />
                </button>
                <button
                  className="btn-icon btn-icon--danger"
                  disabled={s.frozen}
                  onClick={() => run(() => api.removeSchedule(i), "Đã xoá lịch")}
                  aria-label={`Xoá lịch ${s.name}`}
                  title={s.frozen ? frozenTitle(s) : "Xoá lịch"}
                >
                  <Trash2 size={14} strokeWidth={1.75} />
                </button>
                <Switch
                  on={s.enabled}
                  disabled={s.frozen}
                  label={`Bật lịch ${s.name}`}
                  onChange={(v) => run(() => api.setScheduleEnabled(i, v), v ? `Đã bật “${s.name}”` : `Đã tắt “${s.name}”`)}
                />
              </div>
            </div>
          ))}
        </div>
      )}

      <p className="note">
        Mọi lịch đều sửa, tắt, xoá được, trừ lịch nghiêm ngặt trong lúc nó đang chạy. Khi đó bạn cũng không thể bớt trang khỏi danh
        sách chặn cho tới hết khung giờ. Lịch qua đêm (ví dụ 23:00 – 06:30) được tính theo ngày bắt đầu.
      </p>

      <Dialog
        open={editing !== null}
        onClose={() => setEditing(null)}
        title={editing === -1 ? "Lịch mới" : "Sửa lịch"}
        description="Lặng sẽ tự chặn các nhóm đã chọn trong khung giờ này."
        footer={
          <>
            <button className="btn btn--secondary" onClick={() => setEditing(null)}>
              Huỷ
            </button>
            <button
              className="btn btn--primary"
              onClick={save}
              disabled={(form.mode === "block" && form.groups.length === 0) || form.days.length === 0}
            >
              {editing === -1 ? "Tạo lịch" : "Lưu"}
            </button>
          </>
        }
      >
        <Field label="Chế độ">
          <div className="segmented">
            <button className={form.mode === "block" ? "is-selected" : ""} onClick={() => set("mode", "block")}>
              Chặn danh sách
            </button>
            <button className={form.mode === "allow" ? "is-selected" : ""} onClick={() => set("mode", "allow")}>
              Chỉ cho phép
            </button>
          </div>
        </Field>

        <Field label="Tên lịch">
          <input className="input" placeholder="Ví dụ: Giờ làm việc" value={form.name} onChange={(e) => set("name", e.target.value)} />
        </Field>

        <div className="field-row">
          <Field label="Bắt đầu">
            <TimeInput value={form.start} onChange={(v) => set("start", v)} />
          </Field>
          <Field label="Kết thúc">
            <TimeInput value={form.end} onChange={(v) => set("end", v)} />
          </Field>
        </div>

        <Field label="Lặp lại">
          <div className="days">
            {DAY_LABELS.map((d, i) => (
              <button key={d} className={form.days.includes(i) ? "is-selected" : ""} onClick={() => set("days", toggleIn(form.days, i) as number[])}>
                {d}
              </button>
            ))}
          </div>
        </Field>

        {form.mode === "allow" ? (
          <p className="note">
            Trong khung giờ này chỉ dùng được {state.allow.apps.length} ứng dụng và {state.allow.domains.length} trang web trong{" "}
            <strong>Danh sách cho phép</strong>.
          </p>
        ) : (
        <Field label="Nhóm cần chặn">
          <div className="list-rows">
            {state.groups.map((g) => (
              <button key={g.name} className="row row--button" onClick={() => set("groups", toggleIn(form.groups, g.name) as string[])}>
                <Checkbox checked={form.groups.includes(g.name)} />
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

        <div className="option option--boxed">
          <div className="option__text">
            <span className="strong">Chế độ nghiêm ngặt</span>
            <span className="text-2">
              Trong khung giờ của lịch này, không thể tắt, sửa hay xoá nó, cũng không thể bớt trang khỏi danh sách chặn. Ngoài khung giờ thì
              chỉnh sửa bình thường.
            </span>
          </div>
          <Switch on={form.strict} onChange={(v) => set("strict", v)} label="Chế độ nghiêm ngặt" />
        </div>
      </Dialog>
    </div>
  );
}
