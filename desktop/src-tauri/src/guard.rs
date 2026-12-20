//! "Allow only" mode for apps: watch which window comes to the foreground and
//! minimize it if its program is not on the allow list.
//!
//! Event driven (SetWinEventHook), so it costs nothing while you stay in one app.

use std::collections::{HashMap, HashSet};
use std::sync::atomic::{AtomicIsize, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

/// What the guard enforces, refreshed by the main enforcer every few seconds.
#[derive(Default, Clone)]
pub struct Rules {
    pub active: bool,
    pub apps: HashSet<String>,
    pub domains: Vec<String>,
    pub strict: bool,
}

/// Shell and system windows that must always work (taskbar, Start, lock screen, UAC…).
const ALWAYS_ALLOWED: &[&str] = &[
    "explorer.exe",
    "searchhost.exe",
    "searchapp.exe",
    "startmenuexperiencehost.exe",
    "shellexperiencehost.exe",
    "shellhost.exe",
    "textinputhost.exe",
    "lockapp.exe",
    "logonui.exe",
    "consent.exe",
    "applicationframehost.exe",
];

/// Browsers the companion extension supports, by exe -> family reported by the extension.
pub const BROWSERS: &[(&str, &str)] = &[
    ("chrome.exe", "chrome"),
    ("msedge.exe", "edge"),
    ("browser.exe", "coccoc"),
    ("brave.exe", "brave"),
    ("opera.exe", "opera"),
    ("vivaldi.exe", "vivaldi"),
    ("firefox.exe", "firefox"), // no extension: never reports, so never usable in allow mode
];

/// A browser counts as controlled if its extension reported within this window.
const HEARTBEAT_TTL: Duration = Duration::from_secs(90);

fn rules() -> &'static Mutex<Rules> {
    static R: OnceLock<Mutex<Rules>> = OnceLock::new();
    R.get_or_init(Default::default)
}

fn beats() -> &'static Mutex<HashMap<String, Instant>> {
    static B: OnceLock<Mutex<HashMap<String, Instant>>> = OnceLock::new();
    B.get_or_init(Default::default)
}

pub fn set_rules(r: Rules) {
    *rules().lock().unwrap() = r;
}

pub fn current_rules() -> Rules {
    rules().lock().unwrap().clone()
}

/// Called by the browser extension (through the local bridge).
pub fn heartbeat(family: &str) {
    if BROWSERS.iter().any(|(_, f)| *f == family) {
        beats().lock().unwrap().insert(family.to_string(), Instant::now());
    }
}

/// Seconds since each browser's extension last reported (for the UI).
pub fn heartbeats() -> Vec<(String, u64)> {
    let b = beats().lock().unwrap();
    b.iter().map(|(k, t)| (k.clone(), t.elapsed().as_secs())).collect()
}

fn browser_controlled(exe: &str) -> bool {
    let Some((_, family)) = BROWSERS.iter().find(|(e, _)| *e == exe) else { return true };
    beats().lock().unwrap().get(*family).is_some_and(|t| t.elapsed() < HEARTBEAT_TTL)
}

/// Why `exe` may (Ok) or may not (Err with a user-facing reason) be used right now.
pub fn verdict(r: &Rules, exe: &str, own_exe: &str) -> Result<(), String> {
    if exe == own_exe || ALWAYS_ALLOWED.contains(&exe) {
        return Ok(());
    }
    if !r.apps.contains(exe) {
        return Err(format!("{exe} không nằm trong danh sách cho phép."));
    }
    if !browser_controlled(exe) {
        return Err(format!("Hãy cài và bật tiện ích Lặng cho {exe} để dùng trình duyệt trong chế độ này."));
    }
    Ok(())
}

#[cfg(windows)]
mod win {
    use super::*;
    use std::ffi::c_void;
    use std::ptr::null_mut;
    use tauri::AppHandle;
    use tauri_plugin_notification::NotificationExt;
    use windows_sys::Win32::Foundation::{CloseHandle, HWND, LPARAM, TRUE};
    use windows_sys::Win32::System::Threading::{
        OpenProcess, QueryFullProcessImageNameW, PROCESS_NAME_WIN32, PROCESS_QUERY_LIMITED_INFORMATION,
    };
    use windows_sys::Win32::UI::Accessibility::{SetWinEventHook, HWINEVENTHOOK};
    use windows_sys::Win32::UI::WindowsAndMessaging::{
        DispatchMessageW, EnumChildWindows, EnumWindows, GetForegroundWindow, GetMessageW, GetWindowTextLengthW,
        GetWindowTextW, GetWindowThreadProcessId, IsIconic, IsWindow, IsWindowVisible, SetForegroundWindow,
        ShowWindow, TranslateMessage, EVENT_SYSTEM_FOREGROUND, MSG, SW_MINIMIZE, WINEVENT_OUTOFCONTEXT,
        WINEVENT_SKIPOWNPROCESS,
    };

    static APP: OnceLock<AppHandle> = OnceLock::new();
    static OWN_EXE: OnceLock<String> = OnceLock::new();
    /// Last foreground window that was allowed, to return the user to it.
    static LAST_OK: AtomicIsize = AtomicIsize::new(0);

    fn own_exe() -> &'static str {
        OWN_EXE.get_or_init(|| {
            std::env::current_exe()
                .ok()
                .and_then(|p| p.file_name().map(|n| n.to_string_lossy().to_lowercase()))
                .unwrap_or_default()
        })
    }

    fn exe_of_pid(pid: u32) -> Option<String> {
        unsafe {
            let h = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, 0, pid);
            if h.is_null() {
                return None;
            }
            let mut buf = [0u16; 1024];
            let mut len = buf.len() as u32;
            let ok = QueryFullProcessImageNameW(h, PROCESS_NAME_WIN32, buf.as_mut_ptr(), &mut len);
            CloseHandle(h);
            if ok == 0 {
                return None;
            }
            let path = String::from_utf16_lossy(&buf[..len as usize]);
            path.rsplit('\\').next().map(|s| s.to_lowercase())
        }
    }

    fn pid_of(hwnd: HWND) -> u32 {
        let mut pid = 0u32;
        unsafe { GetWindowThreadProcessId(hwnd, &mut pid) };
        pid
    }

    /// UWP apps live inside ApplicationFrameHost; find the real app's process.
    fn exe_of_window(hwnd: HWND) -> Option<String> {
        let host_pid = pid_of(hwnd);
        let exe = exe_of_pid(host_pid)?;
        if exe != "applicationframehost.exe" {
            return Some(exe);
        }
        struct Find {
            host: u32,
            found: u32,
        }
        unsafe extern "system" fn child(h: HWND, l: LPARAM) -> i32 {
            let f = &mut *(l as *mut Find);
            let pid = pid_of(h);
            if pid != f.host {
                f.found = pid;
                return 0;
            }
            TRUE
        }
        let mut f = Find { host: host_pid, found: 0 };
        unsafe { EnumChildWindows(hwnd, Some(child), &mut f as *mut Find as LPARAM) };
        if f.found != 0 {
            exe_of_pid(f.found)
        } else {
            Some(exe)
        }
    }

    fn notify(text: &str) {
        static LAST: Mutex<Option<(String, Instant)>> = Mutex::new(None);
        let mut last = LAST.lock().unwrap();
        if last.as_ref().is_some_and(|(t, at)| t == text && at.elapsed() < Duration::from_secs(15)) {
            return;
        }
        *last = Some((text.to_string(), Instant::now()));
        if let Some(app) = APP.get() {
            let _ = app.notification().builder().title("Lặng · Chỉ cho phép").body(text).show();
        }
    }

    fn check(hwnd: HWND) {
        if hwnd.is_null() {
            return;
        }
        let r = current_rules();
        if !r.active {
            LAST_OK.store(hwnd as isize, Ordering::Relaxed);
            return;
        }
        let Some(exe) = exe_of_window(hwnd) else { return };
        match verdict(&r, &exe, own_exe()) {
            Ok(()) => LAST_OK.store(hwnd as isize, Ordering::Relaxed),
            Err(reason) => unsafe {
                ShowWindow(hwnd, SW_MINIMIZE);
                let last = LAST_OK.load(Ordering::Relaxed) as HWND;
                if !last.is_null() && last != hwnd && IsWindow(last) != 0 && IsIconic(last) == 0 {
                    SetForegroundWindow(last);
                }
                notify(&reason);
            },
        }
    }

    unsafe extern "system" fn on_foreground(
        _hook: HWINEVENTHOOK,
        _event: u32,
        hwnd: HWND,
        id_object: i32,
        _id_child: i32,
        _thread: u32,
        _time: u32,
    ) {
        if id_object == 0 {
            check(hwnd);
        }
    }

    /// Start the hook thread. Safe to call once.
    pub fn start(app: AppHandle) {
        let _ = APP.set(app);
        std::thread::Builder::new()
            .name("lang-guard".into())
            .spawn(|| unsafe {
                SetWinEventHook(
                    EVENT_SYSTEM_FOREGROUND,
                    EVENT_SYSTEM_FOREGROUND,
                    null_mut(),
                    Some(on_foreground),
                    0,
                    0,
                    WINEVENT_OUTOFCONTEXT | WINEVENT_SKIPOWNPROCESS,
                );
                let mut msg: MSG = std::mem::zeroed();
                while GetMessageW(&mut msg, null_mut(), 0, 0) > 0 {
                    TranslateMessage(&msg);
                    DispatchMessageW(&msg);
                }
            })
            .expect("guard thread");
    }

    /// Re-check the current window (mode just turned on, or a browser's extension went quiet).
    pub fn check_foreground() {
        check(unsafe { GetForegroundWindow() });
    }

    /// Visible top-level windows, one per program: (exe, window title).
    pub fn open_windows() -> Vec<(String, String)> {
        unsafe extern "system" fn each(h: HWND, l: LPARAM) -> i32 {
            let out = &mut *(l as *mut Vec<(String, String)>);
            if IsWindowVisible(h) == 0 {
                return TRUE;
            }
            let len = GetWindowTextLengthW(h);
            if len == 0 {
                return TRUE;
            }
            let mut buf = vec![0u16; len as usize + 1];
            let n = GetWindowTextW(h, buf.as_mut_ptr(), buf.len() as i32);
            let title = String::from_utf16_lossy(&buf[..n as usize]);
            if let Some(exe) = exe_of_window(h) {
                if exe != own_exe() && !ALWAYS_ALLOWED.contains(&exe.as_str()) && !out.iter().any(|(e, _)| *e == exe) {
                    out.push((exe, title));
                }
            }
            TRUE
        }
        let mut out: Vec<(String, String)> = Vec::new();
        unsafe { EnumWindows(Some(each), &mut out as *mut _ as *mut c_void as LPARAM) };
        out.sort_by(|a, b| a.0.cmp(&b.0));
        out
    }
}

#[cfg(windows)]
pub use win::{check_foreground, open_windows, start};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn verdicts() {
        let r = Rules { active: true, apps: ["code.exe".to_string(), "chrome.exe".to_string()].into(), ..Default::default() };
        assert!(verdict(&r, "code.exe", "lang.exe").is_ok());
        assert!(verdict(&r, "explorer.exe", "lang.exe").is_ok());
        assert!(verdict(&r, "lang.exe", "lang.exe").is_ok());
        assert!(verdict(&r, "discord.exe", "lang.exe").is_err());
        // An allowed browser still needs its extension to report in.
        assert!(verdict(&r, "chrome.exe", "lang.exe").is_err());
        heartbeat("chrome");
        assert!(verdict(&r, "chrome.exe", "lang.exe").is_ok());
        heartbeat("not-a-browser");
        assert!(heartbeats().iter().all(|(f, _)| f != "not-a-browser"));
    }
}
