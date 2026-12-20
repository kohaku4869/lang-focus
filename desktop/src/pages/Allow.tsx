import { useState } from "react";
import { AppWindow, CheckCircle2, CircleDashed, FolderOpen, Lock, Plus, X } from "lucide-react";
import { api, BROWSERS } from "../api";
import { Checkbox, Dialog, Favicon, PageHeader } from "../components";
import { useStore } from "../store";

type OpenWindow = { exe: string; title: string };

export default function AllowPage() {
  const { state, run } = useStore();
  const [appDraft, setAppDraft] = useState("");
  const [siteDraft, setSiteDraft] = useState("");
  const [picker, setPicker] = useState<OpenWindow[] | null>(null);
  const [picked, setPicked] = useState<string[]>([]);

  if (!state) return null;
  const { apps, domains } = state.allow;
  const lockedAdd = state.allowActive && state.locked;
  const browsersAllowed = apps.filter((a) => BROWSERS[a]);
  const seen = (family: string) => state.browsers.find((b) => b.family === family && b.secondsAgo < 90);

  const openPicker = async () => {
    try {
      const list = await api.listWindows();
      setPicked([]);
      setPicker(list);
    } catch {
      setPicker([]);
    }
  };

  const addPicked = async () => {
    for (const exe of picked) await run(() => api.addAllowedApp(exe));
    setPicker(null);
  };

  return (
    <div className="page">
      <PageHeader
        title="Danh sách cho phép"
        subtitle="Ở chế độ “Chỉ cho phép”, chỉ dùng được các ứng dụng và trang web dưới đây. Mọi thứ khác bị chặn."
      />

      {lockedAdd && (
        <div className="callout">
          <Lock size={14} strokeWidth={1.75} />
          Đang ở chế độ chỉ cho phép nghiêm ngặt: chỉ có thể bớt, không thể thêm.
        </div>
      )}

      <div className="allow-grid">
        <section className="panel allow-col">
          <div className="allow-col__head">
            <span className="strong">Ứng dụng</span>
            <span className="text-3">{apps.length}</span>
          </div>
          <div className="add-row">
            <button className="btn btn--secondary" onClick={openPicker} disabled={lockedAdd}>
              <AppWindow size={15} strokeWidth={1.75} /> Chọn từ cửa sổ đang mở
            </button>
          </div>
          <form
            className="add-row"
            onSubmit={async (e) => {
              e.preventDefault();
              if (await run(() => api.addAllowedApp(appDraft))) setAppDraft("");
            }}
          >
            <input className="input" placeholder="Hoặc gõ tên, ví dụ code.exe" value={appDraft} onChange={(e) => setAppDraft(e.target.value)} disabled={lockedAdd} />
            <button type="submit" className="btn btn--primary" disabled={!appDraft.trim() || lockedAdd}>
              Thêm
            </button>
          </form>
          <div className="domain-list">
            {apps.length === 0 && <div className="empty-inline text-3">Chưa có ứng dụng nào.</div>}
            {apps.map((exe) => (
              <div key={exe} className="domain-row">
                <span className="monogram">
                  <AppWindow size={13} strokeWidth={1.75} />
                </span>
                <span className="mono">{exe}</span>
                {BROWSERS[exe] && <span className="text-3 small">{BROWSERS[exe].label}</span>}
                <button className="btn-icon btn-icon--danger" onClick={() => run(() => api.removeAllowedApp(exe))} aria-label={`Bỏ ${exe}`} title="Bỏ khỏi danh sách">
                  <X size={14} strokeWidth={1.75} />
                </button>
              </div>
            ))}
          </div>
          <p className="note">Thanh tác vụ, menu Start và Lặng luôn dùng được.</p>
        </section>

        <section className="panel allow-col">
          <div className="allow-col__head">
            <span className="strong">Trang web</span>
            <span className="text-3">{domains.length}</span>
          </div>
          <form
            className="add-row"
            onSubmit={async (e) => {
              e.preventDefault();
              if (await run(() => api.addAllowedDomain(siteDraft))) setSiteDraft("");
            }}
          >
            <input className="input" placeholder="Ví dụ github.com hoặc dán đường dẫn" value={siteDraft} onChange={(e) => setSiteDraft(e.target.value)} disabled={lockedAdd} />
            <button type="submit" className="btn btn--primary" disabled={!siteDraft.trim() || lockedAdd}>
              Thêm
            </button>
          </form>
          <div className="domain-list">
            {domains.length === 0 && <div className="empty-inline text-3">Chưa có trang nào. Trình duyệt sẽ không mở được trang web nào.</div>}
            {domains.map((d) => (
              <div key={d} className="domain-row">
                <Favicon domain={d} />
                <span className="mono">{d}</span>
                <button className="btn-icon btn-icon--danger" onClick={() => run(() => api.removeAllowedDomain(d))} aria-label={`Bỏ ${d}`} title="Bỏ khỏi danh sách">
                  <X size={14} strokeWidth={1.75} />
                </button>
              </div>
            ))}
          </div>
          <p className="note">Cho phép một trang là cho phép cả tên miền con của nó (github.com gồm cả gist.github.com).</p>
        </section>
      </div>

      <h2 className="section-title">Tiện ích trình duyệt</h2>
      <div className="panel settings">
        <div className="option">
          <div className="option__text">
            <span className="strong">Cần cho mỗi trình duyệt được cho phép</span>
            <span className="text-2">
              Tiện ích Lặng giới hạn tab theo danh sách trang web ở trên. Trình duyệt chưa có tiện ích sẽ bị coi là không được phép trong chế độ này.
            </span>
          </div>
          <button className="btn btn--secondary" onClick={() => run(() => api.openExtensionFolder(), "Đã mở thư mục tiện ích")}>
            <FolderOpen size={15} strokeWidth={1.75} /> Mở thư mục tiện ích
          </button>
        </div>
        {(browsersAllowed.length ? browsersAllowed : ["chrome.exe", "msedge.exe", "browser.exe"]).map((exe) => {
          const b = BROWSERS[exe];
          const ok = seen(b.family);
          return (
            <div key={exe} className="option">
              <div className="option__text">
                <span className="strong">{b.label}</span>
                <span className="text-2">{ok ? "Tiện ích đang hoạt động" : exe === "firefox.exe" ? "Firefox chưa được hỗ trợ" : "Chưa thấy tiện ích (mở trình duyệt sau khi cài để kết nối)"}</span>
              </div>
              {ok ? <CheckCircle2 size={18} strokeWidth={1.75} className="c-success" /> : <CircleDashed size={18} strokeWidth={1.75} className="text-3" />}
            </div>
          );
        })}
        <div className="option">
          <ol className="steps text-2">
            <li>Bấm “Mở thư mục tiện ích” ở trên.</li>
            <li>
              Trong trình duyệt, mở <span className="mono strong">chrome://extensions</span> (Edge: <span className="mono strong">edge://extensions</span>, Cốc Cốc:{" "}
              <span className="mono strong">coccoc://extensions</span>).
            </li>
            <li>Bật “Chế độ dành cho nhà phát triển”, chọn “Tải tiện ích đã giải nén” rồi chọn thư mục vừa mở.</li>
          </ol>
        </div>
      </div>

      <Dialog
        open={picker !== null}
        onClose={() => setPicker(null)}
        title="Chọn ứng dụng đang mở"
        description="Các chương trình đang có cửa sổ trên màn hình."
        footer={
          <>
            <button className="btn btn--secondary" onClick={() => setPicker(null)}>
              Huỷ
            </button>
            <button className="btn btn--primary" onClick={addPicked} disabled={picked.length === 0}>
              <Plus size={15} strokeWidth={1.75} /> Thêm {picked.length || ""}
            </button>
          </>
        }
      >
        <div className="list-rows">
          {picker?.length === 0 && <div className="empty-inline text-3">Không tìm thấy cửa sổ nào.</div>}
          {picker
            ?.filter((w) => !apps.includes(w.exe))
            .map((w) => (
              <button
                key={w.exe}
                className="row row--button"
                onClick={() => setPicked(picked.includes(w.exe) ? picked.filter((x) => x !== w.exe) : [...picked, w.exe])}
              >
                <Checkbox checked={picked.includes(w.exe)} />
                <span className="row__title">
                  <span className="block">{BROWSERS[w.exe]?.label ?? w.exe}</span>
                  <span className="text-3 small block ellipsis">{w.title}</span>
                </span>
              </button>
            ))}
        </div>
      </Dialog>
    </div>
  );
}
