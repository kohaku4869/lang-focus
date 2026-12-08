import { useState } from "react";
import { Lock, Plus, Search, Trash2, X } from "lucide-react";
import { api } from "../api";
import { Dialog, Favicon, Field, PageHeader } from "../components";
import { GROUP_ICONS, GroupIcon } from "../icons";
import { useStore } from "../store";

export default function BlocklistPage() {
  const { state, run } = useStore();
  const [selectedName, setSelectedName] = useState<string | null>(null);
  const [draft, setDraft] = useState("");
  const [filter, setFilter] = useState("");
  const [dialog, setDialog] = useState(false);
  const [newName, setNewName] = useState("");
  const [newIcon, setNewIcon] = useState("shield");

  if (!state) return null;

  const group = state.groups.find((g) => g.name === selectedName) ?? state.groups[0];
  const total = state.groups.reduce((n, g) => n + g.domains.length, 0);
  const domains = group ? group.domains.filter((d) => d.includes(filter.trim().toLowerCase())) : [];

  const addDomain = async () => {
    if (!group || !draft.trim()) return;
    if (await run(() => api.addDomain(group.name, draft))) setDraft("");
  };

  const createGroup = async () => {
    if (await run(() => api.addGroup(newName, newIcon), "Đã tạo nhóm")) {
      setSelectedName(newName.trim());
      setDialog(false);
      setNewName("");
      setNewIcon("shield");
    }
  };

  return (
    <div className="page">
      <PageHeader
        title="Danh sách chặn"
        subtitle={`${total} trang web trong ${state.groups.length} nhóm.`}
        actions={
          <button className="btn btn--secondary" onClick={() => setDialog(true)}>
            <Plus size={15} strokeWidth={1.75} /> Nhóm mới
          </button>
        }
      />

      {state.locked && (
        <div className="callout">
          <Lock size={14} strokeWidth={1.75} />
          Đang có phiên hoặc lịch nghiêm ngặt chạy: chỉ có thể thêm trang, không thể bớt.
        </div>
      )}

      <div className="split panel">
        <div className="split__list">
          {state.groups.map((g) => (
            <button
              key={g.name}
              className={`split__item ${group?.name === g.name ? "is-selected" : ""}`}
              onClick={() => {
                setSelectedName(g.name);
                setFilter("");
              }}
            >
              <span className="row__icon">
                <GroupIcon name={g.icon} />
              </span>
              <span className="row__title">{g.name}</span>
              <span className="count">{g.domains.length}</span>
            </button>
          ))}
        </div>

        {group ? (
          <div className="split__detail">
            <div className="detail-head">
              <span className="row__icon row__icon--lg">
                <GroupIcon name={group.icon} size={18} />
              </span>
              <div className="detail-head__text">
                <span className="strong">{group.name}</span>
                <span className="text-3">{group.domains.length} trang web · chặn kèm www., m., mobile., web.</span>
              </div>
              {!state.locked && (
                <button
                  className="btn btn--ghost-danger"
                  onClick={() => run(() => api.removeGroup(group.name), `Đã xoá nhóm “${group.name}”`)}
                >
                  <Trash2 size={14} strokeWidth={1.75} /> Xoá nhóm
                </button>
              )}
            </div>

            <form
              className="add-row"
              onSubmit={(e) => {
                e.preventDefault();
                addDomain();
              }}
            >
              <input className="input" placeholder="Thêm tên miền hoặc dán đường dẫn, ví dụ youtube.com" value={draft} onChange={(e) => setDraft(e.target.value)} />
              <button type="submit" className="btn btn--primary" disabled={!draft.trim()}>
                Thêm
              </button>
            </form>

            {group.domains.length > 6 && (
              <div className="search">
                <Search size={14} strokeWidth={1.75} />
                <input placeholder="Tìm trong nhóm" value={filter} onChange={(e) => setFilter(e.target.value)} />
              </div>
            )}

            <div className="domain-list">
              {domains.length === 0 && <div className="empty-inline text-3">{group.domains.length ? "Không có kết quả." : "Nhóm này chưa có trang nào."}</div>}
              {domains.map((d) => (
                <div key={d} className="domain-row">
                  <Favicon domain={d} />
                  <span className="mono">{d}</span>
                  {!state.locked && (
                    <button className="btn-icon btn-icon--danger" onClick={() => run(() => api.removeDomain(group.name, d))} aria-label={`Bỏ chặn ${d}`} title="Bỏ chặn">
                      <X size={14} strokeWidth={1.75} />
                    </button>
                  )}
                </div>
              ))}
            </div>
          </div>
        ) : (
          <div className="split__detail empty-inline text-3">Chưa có nhóm nào. Tạo nhóm để bắt đầu.</div>
        )}
      </div>

      <Dialog
        open={dialog}
        onClose={() => setDialog(false)}
        title="Nhóm mới"
        description="Gom các trang cùng loại để bật/tắt chặn cùng lúc."
        footer={
          <>
            <button className="btn btn--secondary" onClick={() => setDialog(false)}>
              Huỷ
            </button>
            <button className="btn btn--primary" onClick={createGroup} disabled={!newName.trim()}>
              Tạo nhóm
            </button>
          </>
        }
      >
        <Field label="Tên nhóm">
          <input className="input" placeholder="Ví dụ: Mua sắm" value={newName} onChange={(e) => setNewName(e.target.value)} autoFocus />
        </Field>
        <Field label="Biểu tượng">
          <div className="icon-grid">
            {Object.entries(GROUP_ICONS).map(([key, { label }]) => (
              <button key={key} className={newIcon === key ? "is-selected" : ""} onClick={() => setNewIcon(key)} title={label} aria-label={label}>
                <GroupIcon name={key} size={17} />
              </button>
            ))}
          </div>
        </Field>
      </Dialog>
    </div>
  );
}
