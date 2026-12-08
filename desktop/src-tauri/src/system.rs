//! Windows integration: hidden child processes and the auto-start task.

use std::process::Command;

pub const TASK_NAME: &str = "LangFocus";
/// Auto-start task created by earlier versions (when the app was called Opal).
const LEGACY_TASK_NAME: &str = "OpalWebBlocker";

pub fn hidden_command(program: &str) -> Command {
    #[allow(unused_mut)]
    let mut cmd = Command::new(program);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        cmd.creation_flags(CREATE_NO_WINDOW);
    }
    cmd
}

/// True if the process can write the hosts file (i.e. runs elevated).
pub fn can_write_hosts() -> bool {
    std::fs::OpenOptions::new().append(true).open(crate::hosts::path()).is_ok()
}

pub fn autostart_installed() -> bool {
    hidden_command("schtasks")
        .args(["/Query", "/TN", TASK_NAME])
        .output()
        .is_ok_and(|o| o.status.success())
}

/// Start Lang silently (tray only) at every logon, elevated, with no UAC prompt.
pub fn set_autostart(enabled: bool) -> Result<(), String> {
    let out = if enabled {
        let exe = std::env::current_exe().map_err(|e| e.to_string())?;
        let tr = format!("\"{}\" --background", exe.display());
        hidden_command("schtasks")
            .args(["/Create", "/F", "/TN", TASK_NAME, "/SC", "ONLOGON", "/RL", "HIGHEST", "/TR", &tr])
            .output()
    } else {
        hidden_command("schtasks").args(["/Delete", "/F", "/TN", TASK_NAME]).output()
    }
    .map_err(|e| e.to_string())?;
    if out.status.success() {
        Ok(())
    } else {
        Err(String::from_utf8_lossy(&out.stderr).trim().to_string())
    }
}

/// Replace the old "Opal" logon task with ours, keeping the user's choice.
/// Returns true if auto-start ends up installed.
pub fn migrate_legacy_autostart() -> bool {
    // Dev builds must never touch the real machine's logon tasks.
    if cfg!(debug_assertions) {
        return autostart_installed();
    }
    let legacy = hidden_command("schtasks")
        .args(["/Query", "/TN", LEGACY_TASK_NAME])
        .output()
        .is_ok_and(|o| o.status.success());
    if legacy {
        let _ = hidden_command("schtasks").args(["/Delete", "/F", "/TN", LEGACY_TASK_NAME]).output();
        if !autostart_installed() {
            let _ = set_autostart(true);
        }
    }
    autostart_installed()
}
