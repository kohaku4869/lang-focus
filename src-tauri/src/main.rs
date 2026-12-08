// Hide the console window in release builds.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod config;
mod engine;
mod hosts;
mod system;

// Only used in release builds (see `main`).
#[cfg(debug_assertions)]
use tauri_plugin_single_instance as _;

use chrono::{Duration as ChronoDuration, Local};
use config::{Config, Group, Session};
use engine::Res;
use serde::Serialize;
use std::sync::{Arc, Mutex};
use std::time::Duration;
use tauri::menu::MenuBuilder;
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::{AppHandle, Manager, RunEvent, State, WebviewUrl, WebviewWindowBuilder};

const TICK: Duration = Duration::from_secs(3);

struct AppState {
    cfg: Mutex<Config>,
    last_error: Mutex<Option<String>>,
    autostart: Mutex<bool>,
    can_write_hosts: bool,
}

type St<'a> = State<'a, Arc<AppState>>;

impl AppState {
    /// Bring the hosts file in line with the rules; the heart of the app.
    fn enforce(&self) {
        let mut cfg = self.cfg.lock().unwrap();
        if engine::expire_session(&mut cfg, engine::now_ts()) {
            let _ = config::save(&cfg);
        }
        let (domains, _) = engine::active_rules(&cfg, &Local::now());
        drop(cfg);
        *self.last_error.lock().unwrap() = hosts::apply(&domains).err().map(|e| {
            if e.kind() == std::io::ErrorKind::PermissionDenied {
                "Không ghi được file hosts — hãy chạy Lặng với quyền Administrator.".to_string()
            } else {
                format!("Lỗi ghi file hosts: {e}")
            }
        });
    }

    fn mutate<T>(&self, f: impl FnOnce(&mut Config) -> Res<T>) -> Res<T> {
        let out = {
            let mut cfg = self.cfg.lock().unwrap();
            let mut next = cfg.clone();
            let out = f(&mut next)?;
            config::save(&next).map_err(|e| format!("Không lưu được cấu hình: {e}"))?;
            *cfg = next;
            out
        };
        self.enforce();
        Ok(out)
    }
}

// ---------------------------------------------------------------- view model

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ScheduleView {
    name: String,
    enabled: bool,
    strict: bool,
    /// Strict and running: cannot be edited, disabled or deleted right now.
    frozen: bool,
    groups: Vec<String>,
    days: Vec<u8>,
    start: String,
    end: String,
    active: bool,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct DayStat {
    date: String,
    secs: i64,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct View {
    now: i64,
    groups: Vec<Group>,
    schedules: Vec<ScheduleView>,
    session: Option<Session>,
    reasons: Vec<String>,
    blocked_count: usize,
    locked: bool,
    can_write_hosts: bool,
    autostart: bool,
    last_error: Option<String>,
    week: Vec<DayStat>,
    sessions_done: u32,
}

#[tauri::command]
fn get_state(state: St) -> View {
    let cfg = state.cfg.lock().unwrap();
    let now = Local::now();
    let (domains, reasons) = engine::active_rules(&cfg, &now);
    let today = now.date_naive();
    let mut week: Vec<DayStat> = (0..7)
        .rev()
        .map(|i| {
            let date = (today - ChronoDuration::days(i)).format("%Y-%m-%d").to_string();
            let secs = cfg.history.get(&date).copied().unwrap_or(0);
            DayStat { date, secs }
        })
        .collect();
    // Count the running session live in today's bar.
    if let Some(s) = cfg.session.as_ref().filter(|_| engine::session_active(&cfg, now.timestamp())) {
        week.last_mut().unwrap().secs += now.timestamp() - s.start;
    }
    View {
        now: now.timestamp(),
        groups: cfg.groups.clone(),
        schedules: cfg
            .schedules
            .iter()
            .map(|s| ScheduleView {
                name: s.name.clone(),
                enabled: s.enabled,
                strict: s.strict,
                frozen: engine::schedule_frozen(s, &now),
                groups: s.groups.clone(),
                days: s.days.clone(),
                start: s.start.clone(),
                end: s.end.clone(),
                active: engine::schedule_active(s, &now),
            })
            .collect(),
        session: cfg.session.clone().filter(|_| engine::session_active(&cfg, now.timestamp())),
        reasons,
        blocked_count: domains.len(),
        locked: engine::is_locked(&cfg, &now),
        can_write_hosts: state.can_write_hosts,
        autostart: *state.autostart.lock().unwrap(),
        last_error: state.last_error.lock().unwrap().clone(),
        week,
        sessions_done: cfg.sessions_done,
    }
}

// ------------------------------------------------------------------ commands

#[tauri::command]
fn start_session(state: St, groups: Vec<String>, minutes: f64, hard: bool) -> Res<()> {
    state.mutate(|c| engine::start_session(c, groups, minutes, hard))
}

#[tauri::command]
fn extend_session(state: St, minutes: f64) -> Res<()> {
    state.mutate(|c| engine::extend_session(c, minutes))
}

#[tauri::command]
fn stop_session(state: St) -> Res<()> {
    state.mutate(engine::stop_session)
}

#[tauri::command]
fn add_group(state: St, name: String, icon: String) -> Res<()> {
    state.mutate(|c| engine::add_group(c, name, icon))
}

#[tauri::command]
fn remove_group(state: St, name: String) -> Res<()> {
    state.mutate(|c| engine::remove_group(c, &name))
}

#[tauri::command]
fn add_domain(state: St, group: String, domain: String) -> Res<String> {
    state.mutate(|c| engine::add_domain(c, &group, &domain))
}

#[tauri::command]
fn remove_domain(state: St, group: String, domain: String) -> Res<()> {
    state.mutate(|c| engine::remove_domain(c, &group, &domain))
}

#[tauri::command]
fn add_schedule(state: St, schedule: engine::ScheduleInput) -> Res<()> {
    state.mutate(|c| engine::add_schedule(c, schedule))
}

#[tauri::command]
fn update_schedule(state: St, index: usize, schedule: engine::ScheduleInput) -> Res<()> {
    state.mutate(|c| engine::update_schedule(c, index, schedule))
}

#[tauri::command]
fn set_schedule_enabled(state: St, index: usize, enabled: bool) -> Res<()> {
    state.mutate(|c| engine::set_schedule_enabled(c, index, enabled))
}

#[tauri::command]
fn remove_schedule(state: St, index: usize) -> Res<()> {
    state.mutate(|c| engine::remove_schedule(c, index))
}

#[tauri::command]
fn set_autostart(state: St, enabled: bool) -> Res<()> {
    if !enabled && engine::is_locked(&state.cfg.lock().unwrap(), &Local::now()) {
        return Err("Đang có phiên hoặc lịch nghiêm ngặt chạy — không thể tắt lúc này.".into());
    }
    system::set_autostart(enabled)?;
    *state.autostart.lock().unwrap() = enabled;
    Ok(())
}

// -------------------------------------------------------------------- window

/// The window is created on demand and destroyed on close, so the WebView's
/// memory is freed while the app sits in the tray all day.
fn show_main(app: &AppHandle) {
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.unminimize();
        let _ = w.show();
        let _ = w.set_focus();
        return;
    }
    let _ = WebviewWindowBuilder::new(app, "main", WebviewUrl::default())
        .title("Lặng")
        .inner_size(1040.0, 680.0)
        .min_inner_size(860.0, 580.0)
        .resizable(true)
        .decorations(false)
        .shadow(true)
        .center()
        .build();
}

fn main() {
    let state = Arc::new(AppState {
        cfg: Mutex::new(config::load()),
        last_error: Mutex::new(None),
        autostart: Mutex::new(system::migrate_legacy_autostart()),
        can_write_hosts: system::can_write_hosts(),
    });

    // Background enforcer: tiny, wakes every few seconds, re-applies the rules
    // (also undoes manual edits of the hosts file).
    let bg = state.clone();
    std::thread::spawn(move || loop {
        bg.enforce();
        std::thread::sleep(TICK);
    });

    let background = std::env::args().any(|a| a == "--background");

    let builder = tauri::Builder::default();
    // Release: a second launch just focuses the running app. Debug builds skip
    // this so `tauri dev` can run next to an installed copy.
    #[cfg(not(debug_assertions))]
    let builder = builder.plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| show_main(app)));

    let app = builder
        .manage(state)
        .invoke_handler(tauri::generate_handler![
            get_state,
            start_session,
            extend_session,
            stop_session,
            add_group,
            remove_group,
            add_domain,
            remove_domain,
            add_schedule,
            remove_schedule,
            update_schedule,
            set_schedule_enabled,
            set_autostart,
        ])
        .setup(move |app| {
            let menu = MenuBuilder::new(app).text("open", "Mở Lặng").separator().text("quit", "Thoát").build()?;
            TrayIconBuilder::with_id("lang")
                .icon(app.default_window_icon().unwrap().clone())
                .tooltip("Lặng — chặn web gây xao nhãng")
                .menu(&menu)
                .show_menu_on_left_click(false)
                .on_menu_event(|app, e| match e.id().as_ref() {
                    "open" => show_main(app),
                    "quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(|tray, e| {
                    if let TrayIconEvent::Click { button: MouseButton::Left, button_state: MouseButtonState::Up, .. } = e {
                        show_main(tray.app_handle());
                    }
                })
                .build(app)?;
            if !background {
                show_main(app.handle());
            }
            Ok(())
        })
        .build(tauri::generate_context!())
        .expect("error while building Lang");

    app.run(|_app, event| {
        // Closing the window keeps the app running in the tray; only "Thoát" exits.
        if let RunEvent::ExitRequested { code: None, api, .. } = event {
            api.prevent_exit();
        }
    });
}
