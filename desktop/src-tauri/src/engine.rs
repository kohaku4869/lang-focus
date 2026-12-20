//! Blocking rules: what should be blocked right now, and all mutations of the config.

use crate::config::{Config, Group, Mode, Schedule, Session};
use chrono::{DateTime, Datelike, Local, TimeZone, Timelike};
use serde::Deserialize;
use std::collections::BTreeSet;

pub type Res<T> = Result<T, String>;

pub fn now_ts() -> i64 {
    Local::now().timestamp()
}

pub fn normalize_domain(raw: &str) -> Res<String> {
    let mut s = raw.trim().to_lowercase();
    if let Some(i) = s.find("://") {
        s = s[i + 3..].to_string();
    }
    s = s.split(['/', '?', '#', ':']).next().unwrap_or("").to_string();
    for prefix in ["*.", "www.", "m.", "mobile.", "web."] {
        if s.starts_with(prefix) && s.matches('.').count() > 1 {
            s = s[prefix.len()..].to_string();
        }
    }
    let s = s.trim_matches('.').to_string();
    let labels: Vec<&str> = s.split('.').collect();
    let valid = s.len() <= 253
        && labels.len() >= 2
        && labels.iter().all(|l| {
            !l.is_empty()
                && l.len() <= 63
                && !l.starts_with('-')
                && !l.ends_with('-')
                && l.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
        })
        && labels.last().is_some_and(|tld| tld.len() >= 2 && tld.chars().all(|c| c.is_ascii_alphabetic()));
    if valid {
        Ok(s)
    } else {
        Err(format!("Tên miền không hợp lệ: \"{raw}\""))
    }
}

pub fn parse_hhmm(v: &str) -> Res<u32> {
    let err = || format!("Giờ không hợp lệ (cần HH:MM): \"{v}\"");
    let (h, m) = v.trim().split_once(':').ok_or_else(err)?;
    let (h, m): (u32, u32) = (h.parse().map_err(|_| err())?, m.parse().map_err(|_| err())?);
    if h > 23 || m > 59 {
        return Err(err());
    }
    Ok(h * 60 + m)
}

pub fn schedule_active(s: &Schedule, now: &DateTime<Local>) -> bool {
    if !s.enabled {
        return false;
    }
    let (Ok(start), Ok(end)) = (parse_hhmm(&s.start), parse_hhmm(&s.end)) else {
        return false;
    };
    let t = now.hour() * 60 + now.minute();
    let wd = now.weekday().num_days_from_monday() as u8;
    let has = |d: u8| s.days.contains(&d);
    if start == end {
        has(wd)
    } else if start < end {
        has(wd) && start <= t && t < end
    } else {
        // Overnight (e.g. 22:00–06:00) belongs to the day it starts on.
        (has(wd) && t >= start) || (has((wd + 6) % 7) && t < end)
    }
}

pub fn session_active(cfg: &Config, now: i64) -> bool {
    cfg.session.as_ref().is_some_and(|s| now < s.end)
}

fn group_domains(cfg: &Config, names: &[String], out: &mut BTreeSet<String>) {
    for g in cfg.groups.iter().filter(|g| names.contains(&g.name)) {
        out.extend(g.domains.iter().cloned());
    }
}

/// (domains to block via hosts, human-readable reasons). "Allow only" sessions and
/// schedules contribute a reason but no domains: they are enforced by the guard.
pub fn active_rules(cfg: &Config, now: &DateTime<Local>) -> (BTreeSet<String>, Vec<String>) {
    let mut domains = BTreeSet::new();
    let mut reasons = Vec::new();
    if session_active(cfg, now.timestamp()) {
        let s = cfg.session.as_ref().unwrap();
        if s.mode == Mode::Block {
            group_domains(cfg, &s.groups, &mut domains);
        }
        reasons.push(match (s.mode, s.hard) {
            (Mode::Allow, _) => "Chỉ cho phép".into(),
            (Mode::Block, true) => "Phiên nghiêm ngặt".into(),
            (Mode::Block, false) => "Phiên tập trung".into(),
        });
    }
    for s in cfg.schedules.iter().filter(|s| schedule_active(s, now)) {
        if s.mode == Mode::Block {
            group_domains(cfg, &s.groups, &mut domains);
        }
        reasons.push(if s.name.is_empty() { format!("Lịch {}–{}", s.start, s.end) } else { s.name.clone() });
    }
    (domains, reasons)
}

/// True while a session or schedule in "allow only" mode is running.
pub fn allow_mode(cfg: &Config, now: &DateTime<Local>) -> bool {
    let session = session_active(cfg, now.timestamp()) && cfg.session.as_ref().is_some_and(|s| s.mode == Mode::Allow);
    session || cfg.schedules.iter().any(|s| s.mode == Mode::Allow && schedule_active(s, now))
}

/// While a strict session or a strict schedule runs, nothing may be loosened.
pub fn is_locked(cfg: &Config, now: &DateTime<Local>) -> bool {
    let hard = session_active(cfg, now.timestamp()) && cfg.session.as_ref().is_some_and(|s| s.hard);
    hard || cfg.schedules.iter().any(|s| s.strict && schedule_active(s, now))
}

fn require_unlocked(cfg: &Config) -> Res<()> {
    if is_locked(cfg, &Local::now()) {
        Err("Đang có phiên hoặc lịch nghiêm ngặt chạy — không thể nới lỏng lúc này.".into())
    } else {
        Ok(())
    }
}

fn credit_focus(cfg: &mut Config, start: i64, end: i64) {
    if end <= start {
        return;
    }
    let day = Local
        .timestamp_opt(start, 0)
        .single()
        .unwrap_or_else(Local::now)
        .format("%Y-%m-%d")
        .to_string();
    *cfg.history.entry(day).or_insert(0) += end - start;
}

/// Clear an expired session (crediting the focus time). Returns true if cfg changed.
pub fn expire_session(cfg: &mut Config, now: i64) -> bool {
    match cfg.session.clone() {
        Some(s) if now >= s.end => {
            credit_focus(cfg, s.start, s.end);
            cfg.sessions_done += 1;
            cfg.session = None;
            true
        }
        _ => false,
    }
}

// ------------------------------------------------------------------ mutations

pub fn start_session(cfg: &mut Config, groups: Vec<String>, minutes: f64, hard: bool, mode: Mode) -> Res<()> {
    match mode {
        Mode::Block if groups.is_empty() => return Err("Hãy chọn ít nhất một nhóm để chặn.".into()),
        Mode::Allow if cfg.allow.apps.is_empty() => {
            return Err("Danh sách cho phép chưa có ứng dụng nào.".into())
        }
        _ => {}
    }
    if !(minutes > 0.0 && minutes <= 24.0 * 60.0) {
        return Err("Thời lượng phải từ 1 phút đến 24 giờ.".into());
    }
    let now = now_ts();
    if session_active(cfg, now) {
        return Err("Đang có một phiên tập trung.".into());
    }
    if let Some(g) = groups.iter().find(|g| !cfg.groups.iter().any(|x| &&x.name == g)) {
        return Err(format!("Không có nhóm \"{g}\""));
    }
    let groups = if mode == Mode::Allow { vec![] } else { groups };
    cfg.session = Some(Session { groups, start: now, end: now + (minutes * 60.0) as i64, hard, mode });
    Ok(())
}

pub fn extend_session(cfg: &mut Config, minutes: f64) -> Res<()> {
    if !session_active(cfg, now_ts()) {
        return Err("Không có phiên nào đang chạy.".into());
    }
    cfg.session.as_mut().unwrap().end += (minutes * 60.0) as i64;
    Ok(())
}

pub fn stop_session(cfg: &mut Config) -> Res<()> {
    let now = now_ts();
    if let Some(s) = cfg.session.clone() {
        if now < s.end && s.hard {
            return Err("Phiên nghiêm ngặt không thể dừng sớm.".into());
        }
        credit_focus(cfg, s.start, now.min(s.end));
    }
    cfg.session = None;
    Ok(())
}

pub fn add_group(cfg: &mut Config, name: String, icon: String) -> Res<()> {
    let name = name.trim().to_string();
    if name.is_empty() {
        return Err("Tên nhóm trống.".into());
    }
    if cfg.groups.iter().any(|g| g.name == name) {
        return Err(format!("Nhóm \"{name}\" đã tồn tại."));
    }
    let icon = if icon.trim().is_empty() { "shield".into() } else { icon };
    cfg.groups.push(Group { name, icon, domains: vec![] });
    Ok(())
}

pub fn remove_group(cfg: &mut Config, name: &str) -> Res<()> {
    require_unlocked(cfg)?;
    cfg.groups.retain(|g| g.name != name);
    for s in cfg.schedules.iter_mut() {
        s.groups.retain(|g| g != name);
    }
    cfg.schedules.retain(|s| !s.groups.is_empty());
    Ok(())
}

pub fn add_domain(cfg: &mut Config, group: &str, raw: &str) -> Res<String> {
    let d = normalize_domain(raw)?;
    let g = cfg
        .groups
        .iter_mut()
        .find(|g| g.name == group)
        .ok_or_else(|| format!("Không có nhóm \"{group}\""))?;
    if g.domains.contains(&d) {
        return Err(format!("{d} đã có trong nhóm."));
    }
    g.domains.push(d.clone());
    Ok(d)
}

pub fn remove_domain(cfg: &mut Config, group: &str, domain: &str) -> Res<()> {
    require_unlocked(cfg)?;
    if let Some(g) = cfg.groups.iter_mut().find(|g| g.name == group) {
        g.domains.retain(|d| d != domain);
    }
    Ok(())
}

/// What the UI sends when creating or editing a schedule.
#[derive(Deserialize, Debug, Clone)]
pub struct ScheduleInput {
    pub name: String,
    pub groups: Vec<String>,
    pub days: Vec<u8>,
    pub start: String,
    pub end: String,
    pub strict: bool,
    #[serde(default)]
    pub mode: Mode,
}

fn build_schedule(cfg: &Config, input: ScheduleInput, enabled: bool) -> Res<Schedule> {
    let ScheduleInput { name, mut groups, mut days, start, end, strict, mode } = input;
    groups.retain(|g| cfg.groups.iter().any(|x| &x.name == g));
    if mode == Mode::Allow {
        groups.clear();
    } else if groups.is_empty() {
        return Err("Hãy chọn ít nhất một nhóm.".into());
    }
    days.retain(|d| *d < 7);
    days.sort();
    days.dedup();
    if days.is_empty() {
        return Err("Hãy chọn ít nhất một ngày.".into());
    }
    parse_hhmm(&start)?;
    parse_hhmm(&end)?;
    let name = match name.trim() {
        "" => format!("Lịch {start}–{end}"),
        n => n.to_string(),
    };
    Ok(Schedule { name, enabled, strict, mode, groups, days, start, end })
}

pub fn add_schedule(cfg: &mut Config, input: ScheduleInput) -> Res<()> {
    let s = build_schedule(cfg, input, true)?;
    cfg.schedules.push(s);
    Ok(())
}

/// A schedule is frozen only while it is strict and running. Every other
/// schedule (not running, disabled, or not strict) can be changed freely:
/// changing it cannot loosen what is being blocked right now.
pub fn schedule_frozen(s: &Schedule, now: &DateTime<Local>) -> bool {
    s.strict && schedule_active(s, now)
}

fn require_schedule_editable(cfg: &Config, index: usize) -> Res<()> {
    let s = cfg.schedules.get(index).ok_or("Không tìm thấy lịch.")?;
    if schedule_frozen(s, &Local::now()) {
        return Err(format!(
            "Lịch nghiêm ngặt “{}” đang chạy — không thể sửa, tắt hay xoá cho tới {}.",
            s.name, s.end
        ));
    }
    Ok(())
}

pub fn update_schedule(cfg: &mut Config, index: usize, input: ScheduleInput) -> Res<()> {
    require_schedule_editable(cfg, index)?;
    let enabled = cfg.schedules[index].enabled;
    cfg.schedules[index] = build_schedule(cfg, input, enabled)?;
    Ok(())
}

pub fn set_schedule_enabled(cfg: &mut Config, index: usize, enabled: bool) -> Res<()> {
    if !enabled {
        require_schedule_editable(cfg, index)?;
    } else if index >= cfg.schedules.len() {
        return Err("Không tìm thấy lịch.".into());
    }
    cfg.schedules[index].enabled = enabled;
    Ok(())
}

pub fn remove_schedule(cfg: &mut Config, index: usize) -> Res<()> {
    require_schedule_editable(cfg, index)?;
    cfg.schedules.remove(index);
    Ok(())
}

// ------------------------------------------------------------- allow list

/// "C:\\Program Files\\Code\\Code.exe" or "code" -> "code.exe"
pub fn normalize_exe(raw: &str) -> Res<String> {
    let name = raw.trim().trim_matches('"').rsplit(['\\', '/']).next().unwrap_or("").to_lowercase();
    let name = if name.ends_with(".exe") { name } else { format!("{name}.exe") };
    let stem = &name[..name.len() - 4];
    let valid = !stem.is_empty()
        && stem.chars().all(|c| c.is_alphanumeric() || matches!(c, '.' | '-' | '_' | ' ' | '(' | ')' | '+'));
    if valid {
        Ok(name)
    } else {
        Err(format!("Tên ứng dụng không hợp lệ: \"{raw}\""))
    }
}

/// Adding to the allow list loosens "allow only" mode, so it is refused while locked.
fn require_can_loosen_allow(cfg: &Config) -> Res<()> {
    let now = Local::now();
    if allow_mode(cfg, &now) && is_locked(cfg, &now) {
        return Err("Đang ở chế độ chỉ cho phép nghiêm ngặt — không thể thêm vào danh sách lúc này.".into());
    }
    Ok(())
}

pub fn add_allowed_app(cfg: &mut Config, raw: &str) -> Res<String> {
    let exe = normalize_exe(raw)?;
    require_can_loosen_allow(cfg)?;
    if !cfg.allow.apps.contains(&exe) {
        cfg.allow.apps.push(exe.clone());
    }
    Ok(exe)
}

/// Removing only tightens, so it is always allowed.
pub fn remove_allowed_app(cfg: &mut Config, exe: &str) -> Res<()> {
    cfg.allow.apps.retain(|a| a != exe);
    Ok(())
}

pub fn add_allowed_domain(cfg: &mut Config, raw: &str) -> Res<String> {
    let d = normalize_domain(raw)?;
    require_can_loosen_allow(cfg)?;
    if cfg.allow.domains.contains(&d) {
        return Err(format!("{d} đã có trong danh sách."));
    }
    cfg.allow.domains.push(d.clone());
    Ok(d)
}

pub fn remove_allowed_domain(cfg: &mut Config, domain: &str) -> Res<()> {
    cfg.allow.domains.retain(|d| d != domain);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn at(wd_offset: i64, h: u32, m: u32) -> DateTime<Local> {
        // 2026-11-30 is a Monday.
        Local.with_ymd_and_hms(2026, 11, 30, h, m, 0).unwrap() + chrono::Duration::days(wd_offset)
    }

    fn sched(days: &[u8], start: &str, end: &str) -> Schedule {
        Schedule {
            name: String::new(),
            enabled: true,
            strict: true,
            mode: Mode::Block,
            groups: vec!["x".into()],
            days: days.to_vec(),
            start: start.into(),
            end: end.into(),
        }
    }

    #[test]
    fn normalizes_urls() {
        assert_eq!(normalize_domain("https://www.YouTube.com/watch?v=1").unwrap(), "youtube.com");
        assert_eq!(normalize_domain("m.facebook.com").unwrap(), "facebook.com");
        assert_eq!(normalize_domain("x.com").unwrap(), "x.com");
        assert!(normalize_domain("not a domain").is_err());
        assert!(normalize_domain("localhost").is_err());
    }

    #[test]
    fn daytime_schedule() {
        let s = sched(&[0, 1, 2, 3, 4], "08:00", "17:00");
        assert!(schedule_active(&s, &at(0, 9, 0)));
        assert!(!schedule_active(&s, &at(0, 17, 0)));
        assert!(!schedule_active(&s, &at(5, 9, 0))); // Saturday
    }

    #[test]
    fn overnight_schedule() {
        let s = sched(&[6], "22:00", "06:00"); // Sunday night
        assert!(schedule_active(&s, &at(6, 23, 0)));
        assert!(schedule_active(&s, &at(7, 5, 59))); // Monday early morning
        assert!(!schedule_active(&s, &at(7, 6, 0)));
        assert!(!schedule_active(&s, &at(0, 23, 0))); // Monday night
    }

    #[test]
    fn disabled_schedule_never_active_and_cannot_be_disabled_while_running() {
        let mut s = sched(&[0, 1, 2, 3, 4, 5, 6], "00:00", "00:00"); // all day, every day
        assert!(schedule_active(&s, &at(0, 12, 0)));
        s.enabled = false;
        assert!(!schedule_active(&s, &at(0, 12, 0)));

        let mut cfg = Config::default();
        cfg.schedules.push(sched(&[0, 1, 2, 3, 4, 5, 6], "00:00", "00:00"));
        assert!(set_schedule_enabled(&mut cfg, 0, false).is_err());
        cfg.schedules[0].enabled = false;
        assert!(set_schedule_enabled(&mut cfg, 0, true).is_ok());
    }

    #[test]
    fn only_strict_schedules_lock() {
        let mut cfg = Config::default();
        let mut s = sched(&[0, 1, 2, 3, 4, 5, 6], "00:00", "00:00");
        s.groups = vec!["Video".into()];
        s.strict = false;
        cfg.schedules.push(s);
        // A running normal schedule blocks sites but can be loosened.
        assert!(!active_rules(&cfg, &Local::now()).0.is_empty());
        assert!(!is_locked(&cfg, &Local::now()));
        let edit = ScheduleInput {
            name: "Sửa".into(),
            groups: vec!["Video".into()],
            days: vec![0],
            start: "09:00".into(),
            end: "10:00".into(),
            strict: true,
            mode: Mode::Block,
        };
        assert!(update_schedule(&mut cfg, 0, edit.clone()).is_ok());
        assert_eq!(cfg.schedules[0].name, "Sửa");
        assert!(cfg.schedules[0].strict);
        // Strict and running: locked, so it can no longer be edited.
        cfg.schedules[0] = sched(&[0, 1, 2, 3, 4, 5, 6], "00:00", "00:00");
        cfg.schedules[0].groups = vec!["Video".into()];
        assert!(is_locked(&cfg, &Local::now()));
        assert!(update_schedule(&mut cfg, 0, edit).is_err());
    }

    #[test]
    fn only_the_running_strict_schedule_is_frozen() {
        let mut cfg = Config::default();
        let mut running = sched(&[0, 1, 2, 3, 4, 5, 6], "00:00", "00:00"); // strict, always on
        running.groups = vec!["Video".into()];
        let mut idle = running.clone();
        idle.enabled = false; // another schedule, not running
        let mut idle_strict = running.clone();
        idle_strict.days = vec![]; // never matches a day -> never runs
        cfg.schedules = vec![running, idle, idle_strict];
        let input = ScheduleInput {
            name: "Mới".into(),
            groups: vec!["Video".into()],
            days: vec![0],
            start: "09:00".into(),
            end: "10:00".into(),
            strict: true,
            mode: Mode::Block,
        };
        // The running strict schedule is frozen...
        assert!(update_schedule(&mut cfg, 0, input.clone()).is_err());
        assert!(set_schedule_enabled(&mut cfg, 0, false).is_err());
        assert!(remove_schedule(&mut cfg, 0).is_err());
        // ...but the others are editable as usual.
        assert!(update_schedule(&mut cfg, 1, input.clone()).is_ok());
        assert!(update_schedule(&mut cfg, 2, input).is_ok());
        assert!(set_schedule_enabled(&mut cfg, 1, false).is_ok());
        assert!(remove_schedule(&mut cfg, 2).is_ok());
        assert_eq!(cfg.schedules.len(), 2);
    }

    #[test]
    fn hard_session_cannot_stop() {
        let mut cfg = Config::default();
        start_session(&mut cfg, vec!["Video".into()], 10.0, true, Mode::Block).unwrap();
        assert!(stop_session(&mut cfg).is_err());
        assert!(remove_group(&mut cfg, "Video").is_err());
        let mut soft = Config::default();
        start_session(&mut soft, vec!["Video".into()], 10.0, false, Mode::Block).unwrap();
        assert!(stop_session(&mut soft).is_ok());
    }

    #[test]
    fn allow_mode_rules() {
        let mut cfg = Config::default();
        assert!(start_session(&mut cfg, vec![], 30.0, false, Mode::Allow).is_err(), "needs allowed apps");
        add_allowed_app(&mut cfg, r"C:\Program Files\Microsoft VS Code\Code.exe").unwrap();
        assert_eq!(cfg.allow.apps, vec!["code.exe".to_string()]);
        start_session(&mut cfg, vec![], 30.0, true, Mode::Allow).unwrap();
        let now = Local::now();
        assert!(allow_mode(&cfg, &now));
        // Allow mode does not push anything into the hosts file.
        assert!(active_rules(&cfg, &now).0.is_empty());
        // Strict: adding (loosening) is refused, removing (tightening) is fine.
        assert!(add_allowed_app(&mut cfg, "chrome").is_err());
        assert!(add_allowed_domain(&mut cfg, "github.com").is_err());
        assert!(remove_allowed_app(&mut cfg, "code.exe").is_ok());
    }

    #[test]
    fn normalizes_exe_names() {
        assert_eq!(normalize_exe("Chrome").unwrap(), "chrome.exe");
        assert_eq!(normalize_exe("\"C:/x/Notepad++.exe\"").unwrap(), "notepad++.exe");
        assert!(normalize_exe("   ").is_err());
        assert!(normalize_exe("a*b").is_err());
    }
}
