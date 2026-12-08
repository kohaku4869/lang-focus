//! Rewrites a managed block inside the Windows hosts file.

use std::collections::BTreeSet;
use std::fs;
use std::io;
use std::path::PathBuf;

const MARK_START: &str = "# >>> lang-focus-block (managed by Lang, do not edit) >>>";
const MARK_END: &str = "# <<< lang-focus-block <<<";
/// Markers written by earlier versions (when the app was called Opal); still cleaned up.
const LEGACY_START: &str = "# >>> opal-block (managed by Opal, do not edit) >>>";
const LEGACY_END: &str = "# <<< opal-block <<<";

/// Hosts files have no wildcards, so the usual subdomains are listed explicitly.
const PREFIXES: [&str; 5] = ["", "www.", "m.", "mobile.", "web."];

pub fn path() -> PathBuf {
    if let Ok(p) = std::env::var("LANGFOCUS_HOSTS_FILE") {
        return PathBuf::from(p);
    }
    let root = std::env::var("SystemRoot").unwrap_or_else(|_| r"C:\Windows".into());
    PathBuf::from(root).join(r"System32\drivers\etc\hosts")
}

/// Bytes <-> String as latin-1 so any foreign bytes in the file survive untouched.
fn read() -> String {
    fs::read(path())
        .map(|b| b.iter().map(|&c| c as char).collect::<String>().replace("\r\n", "\n"))
        .unwrap_or_default()
}

fn write(text: &str) -> io::Result<()> {
    let bytes: Vec<u8> = text.replace('\n', "\r\n").chars().map(|c| c as u8).collect();
    fs::write(path(), bytes)
}

fn strip_block(text: &str) -> String {
    let mut out: Vec<&str> = Vec::new();
    let mut inside = false;
    for line in text.lines() {
        match line.trim() {
            MARK_START | LEGACY_START => inside = true,
            MARK_END | LEGACY_END => inside = false,
            _ if !inside => out.push(line),
            _ => {}
        }
    }
    while out.last().is_some_and(|l| l.trim().is_empty()) {
        out.pop();
    }
    if out.is_empty() {
        String::new()
    } else {
        out.join("\n") + "\n"
    }
}

fn render_block(domains: &BTreeSet<String>) -> String {
    let mut s = String::from(MARK_START);
    s.push('\n');
    for d in domains {
        for p in PREFIXES {
            s.push_str(&format!("0.0.0.0 {p}{d}\n:: {p}{d}\n"));
        }
    }
    s.push_str(MARK_END);
    s.push('\n');
    s
}

/// Make the hosts file block exactly `domains`. Returns Ok(true) if it changed.
pub fn apply(domains: &BTreeSet<String>) -> io::Result<bool> {
    let current = read();
    let base = strip_block(&current);
    let new = if domains.is_empty() {
        base
    } else if base.is_empty() {
        render_block(domains)
    } else {
        format!("{base}\n{}", render_block(domains))
    };
    if new == current {
        return Ok(false);
    }
    let p = path();
    let backup = p.with_file_name("hosts.lang-focus.bak");
    if p.exists() && !backup.exists() {
        let _ = fs::copy(&p, &backup);
    }
    write(&new)?;
    flush_dns();
    Ok(true)
}

fn flush_dns() {
    if std::env::var("LANGFOCUS_HOSTS_FILE").is_ok() {
        return;
    }
    let _ = crate::system::hidden_command("ipconfig").arg("/flushdns").output();
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn strip_and_render_roundtrip() {
        let base = "127.0.0.1 localhost\n";
        let mut set = BTreeSet::new();
        set.insert("youtube.com".to_string());
        let with = format!("{base}\n{}", render_block(&set));
        assert!(with.contains("0.0.0.0 m.youtube.com"));
        assert_eq!(strip_block(&with), base);
    }

    #[test]
    fn strips_legacy_block() {
        let old = format!("127.0.0.1 localhost\n\n{LEGACY_START}\n0.0.0.0 x.com\n{LEGACY_END}\n");
        assert_eq!(strip_block(&old), "127.0.0.1 localhost\n");
    }
}
