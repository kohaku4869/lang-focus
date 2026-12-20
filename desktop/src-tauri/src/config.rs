//! Persistent settings stored in %ProgramData%\lang-focus\config.json.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Group {
    pub name: String,
    /// Icon key understood by the UI (e.g. "users", "video"). Older configs stored an emoji here.
    #[serde(alias = "emoji")]
    pub icon: String,
    pub domains: Vec<String>,
}

fn yes() -> bool {
    true
}

/// What a session or schedule does: block its groups, or allow only the allow list.
#[derive(Serialize, Deserialize, Clone, Copy, Debug, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum Mode {
    #[default]
    Block,
    Allow,
}

/// Apps (exe file names, lowercase) and websites usable in "allow only" mode.
#[derive(Serialize, Deserialize, Clone, Debug, Default)]
pub struct AllowList {
    #[serde(default)]
    pub apps: Vec<String>,
    #[serde(default)]
    pub domains: Vec<String>,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Schedule {
    #[serde(default)]
    pub name: String,
    /// Schedules created before this flag existed were always on.
    #[serde(default = "yes")]
    pub enabled: bool,
    /// While a strict schedule runs, nothing can be loosened. Schedules from
    /// before this flag existed always behaved this way, hence the default.
    #[serde(default = "yes")]
    pub strict: bool,
    #[serde(default)]
    pub mode: Mode,
    pub groups: Vec<String>,
    /// 0 = Monday .. 6 = Sunday
    pub days: Vec<u8>,
    pub start: String,
    pub end: String,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Session {
    pub groups: Vec<String>,
    pub start: i64,
    pub end: i64,
    pub hard: bool,
    #[serde(default)]
    pub mode: Mode,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Config {
    pub groups: Vec<Group>,
    #[serde(default)]
    pub schedules: Vec<Schedule>,
    #[serde(default)]
    pub session: Option<Session>,
    /// "YYYY-MM-DD" -> focused seconds
    #[serde(default)]
    pub history: BTreeMap<String, i64>,
    #[serde(default)]
    pub sessions_done: u32,
    /// Built-in schedules have been offered once (so deleting them is permanent).
    #[serde(default)]
    pub defaults_seeded: bool,
    #[serde(default)]
    pub allow: AllowList,
}

const SOCIAL: &str = "Mạng xã hội";
const VIDEO: &str = "Video";
const NEWS: &str = "Tin tức";

fn group(name: &str, icon: &str, domains: &[&str]) -> Group {
    Group {
        name: name.into(),
        icon: icon.into(),
        domains: domains.iter().map(|s| s.to_string()).collect(),
    }
}

fn schedule(name: &str, groups: &[&str], days: &[u8], start: &str, end: &str) -> Schedule {
    Schedule {
        name: name.into(),
        // Ordinary schedules, but off until the user turns them on.
        enabled: false,
        strict: false,
        mode: Mode::Block,
        groups: groups.iter().map(|s| s.to_string()).collect(),
        days: days.to_vec(),
        start: start.into(),
        end: end.into(),
    }
}

/// Ready-made schedules added (disabled) on first run. After that they are
/// ordinary schedules: editable and deletable like any other.
pub fn default_schedules() -> Vec<Schedule> {
    let weekdays = [0, 1, 2, 3, 4];
    let every_day = [0, 1, 2, 3, 4, 5, 6];
    vec![
        schedule("Giờ làm việc", &[SOCIAL, VIDEO, NEWS], &weekdays, "08:00", "17:30"),
        schedule("Giờ ngủ", &[SOCIAL, VIDEO, NEWS], &every_day, "23:00", "06:30"),
        schedule("Buổi sáng không mạng xã hội", &[SOCIAL, VIDEO], &every_day, "06:30", "08:00"),
        schedule("Buổi tối học tập", &[SOCIAL, VIDEO], &weekdays, "20:00", "22:00"),
    ]
}

impl Default for Config {
    fn default() -> Self {
        Config {
            groups: vec![
                group(
                    SOCIAL,
                    "users",
                    &["facebook.com", "instagram.com", "tiktok.com", "x.com", "twitter.com", "threads.net", "reddit.com"],
                ),
                group(VIDEO, "video", &["youtube.com", "netflix.com", "twitch.tv"]),
                group(NEWS, "newspaper", &["vnexpress.net", "kenh14.vn", "24h.com.vn", "dantri.com.vn"]),
            ],
            schedules: vec![],
            session: None,
            history: BTreeMap::new(),
            sessions_done: 0,
            defaults_seeded: false,
            allow: AllowList::default(),
        }
    }
}

/// Upgrade older configs: emoji icons -> icon keys, add the built-in schedules once.
fn migrate(cfg: &mut Config) {
    for g in cfg.groups.iter_mut() {
        if !g.icon.is_ascii() || g.icon.is_empty() {
            g.icon = match g.icon.as_str() {
                "💬" => "users",
                "🎬" => "video",
                "📰" => "newspaper",
                "🛒" => "cart",
                "🎮" => "gamepad",
                "🎵" => "music",
                "📸" => "camera",
                "💸" => "wallet",
                "⚽" => "trophy",
                "🍿" => "tv",
                _ => "shield",
            }
            .into();
        }
    }
    if !cfg.defaults_seeded {
        let names: Vec<String> = cfg.groups.iter().map(|g| g.name.clone()).collect();
        for mut s in default_schedules() {
            s.groups.retain(|g| names.contains(g));
            let exists = cfg.schedules.iter().any(|x| x.name == s.name);
            if !s.groups.is_empty() && !exists {
                cfg.schedules.push(s);
            }
        }
        cfg.defaults_seeded = true;
    }
}

fn program_data() -> PathBuf {
    PathBuf::from(std::env::var("ProgramData").unwrap_or_else(|_| r"C:\ProgramData".into()))
}

pub fn path() -> PathBuf {
    if let Ok(p) = std::env::var("LANGFOCUS_HOME") {
        return PathBuf::from(p).join("config.json");
    }
    program_data().join("lang-focus").join("config.json")
}

/// Earlier versions (named Opal) kept their settings in %ProgramData%\opal.
fn import_legacy() {
    if std::env::var("LANGFOCUS_HOME").is_ok() || path().exists() {
        return;
    }
    let old = program_data().join("opal").join("config.json");
    if old.exists() {
        if let Some(dir) = path().parent() {
            let _ = fs::create_dir_all(dir);
        }
        let _ = fs::copy(old, path());
    }
}

pub fn load() -> Config {
    import_legacy();
    let mut cfg: Config = fs::read_to_string(path())
        .ok()
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default();
    migrate(&mut cfg);
    cfg
}

pub fn save(cfg: &Config) -> std::io::Result<()> {
    let p = path();
    if let Some(dir) = p.parent() {
        fs::create_dir_all(dir)?;
    }
    let tmp = p.with_extension("tmp");
    fs::write(&tmp, serde_json::to_vec_pretty(cfg)?)?;
    fs::rename(tmp, p)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn migrates_old_config() {
        let old = r#"{"groups":[{"name":"Video","emoji":"🎬","domains":["youtube.com"]}],
                      "schedules":[{"groups":["Video"],"days":[0],"start":"08:00","end":"09:00"}]}"#;
        let mut cfg: Config = serde_json::from_str(old).unwrap();
        migrate(&mut cfg);
        assert_eq!(cfg.groups[0].icon, "video");
        assert!(cfg.schedules[0].enabled, "existing schedules stay on");
        // Defaults only reference groups that exist, and arrive disabled.
        let added: Vec<_> = cfg.schedules.iter().skip(1).collect();
        assert!(!added.is_empty());
        assert!(added.iter().all(|s| !s.enabled && s.groups == vec!["Video".to_string()]));
        let n = cfg.schedules.len();
        migrate(&mut cfg);
        assert_eq!(cfg.schedules.len(), n, "seeded only once");
    }
}
