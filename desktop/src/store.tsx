import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { api, errText, type AppState } from "./api";

interface Toast {
  id: number;
  text: string;
  kind: "error" | "ok";
}

interface Store {
  state: AppState | null;
  refresh: () => Promise<void>;
  /** Run a backend action, show errors as a toast, refresh state. Returns true on success. */
  run: (action: () => Promise<unknown>, okText?: string) => Promise<boolean>;
  toasts: Toast[];
}

const Ctx = createContext<Store | null>(null);

export function StoreProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<AppState | null>(null);
  const [toasts, setToasts] = useState<Toast[]>([]);
  const nextId = useRef(0);

  const refresh = useCallback(async () => {
    try {
      setState(await api.state());
    } catch {
      /* backend not ready yet */
    }
  }, []);

  const toast = useCallback((text: string, kind: Toast["kind"]) => {
    const id = ++nextId.current;
    setToasts((t) => [...t, { id, text, kind }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 3200);
  }, []);

  const run = useCallback(
    async (action: () => Promise<unknown>, okText?: string) => {
      try {
        await action();
        if (okText) toast(okText, "ok");
        return true;
      } catch (e) {
        toast(errText(e), "error");
        return false;
      } finally {
        await refresh();
      }
    },
    [refresh, toast],
  );

  useEffect(() => {
    refresh();
    const t = setInterval(refresh, 1000);
    return () => clearInterval(t);
  }, [refresh]);

  return <Ctx.Provider value={{ state, refresh, run, toasts }}>{children}</Ctx.Provider>;
}

export function useStore(): Store {
  const s = useContext(Ctx);
  if (!s) throw new Error("useStore outside StoreProvider");
  return s;
}
