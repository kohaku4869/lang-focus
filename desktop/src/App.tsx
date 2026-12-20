import { useState } from "react";
import { AlertTriangle } from "lucide-react";
import { NavContext, Sidebar, TitleBar, Toasts, type Tab } from "./components";
import { useStore } from "./store";
import FocusPage from "./pages/Focus";
import SchedulesPage from "./pages/Schedules";
import BlocklistPage from "./pages/Blocklist";
import StatsPage from "./pages/Stats";
import AllowPage from "./pages/Allow";

const PAGES: Record<Tab, React.ComponentType> = {
  focus: FocusPage,
  schedules: SchedulesPage,
  blocklist: BlocklistPage,
  allow: AllowPage,
  stats: StatsPage,
};

export default function App() {
  const [tab, setTab] = useState<Tab>("focus");
  const { state } = useStore();
  const Page = PAGES[tab];

  return (
    <NavContext.Provider value={setTab}>
    <div className="app">
      <Sidebar tab={tab} onChange={setTab} />
      <div className="main">
        <TitleBar />
        {state && !state.canWriteHosts && (
          <div className="banner">
            <AlertTriangle size={16} strokeWidth={1.75} />
            <span>Lặng không có quyền Administrator nên chưa thể chặn web. Hãy mở lại ứng dụng bằng “Run as administrator”.</span>
          </div>
        )}
        <main className="content" key={tab}>
          {state ? <Page /> : null}
        </main>
      </div>
      <Toasts />
    </div>
    </NavContext.Provider>
  );
}
