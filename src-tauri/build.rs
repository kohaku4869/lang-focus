fn main() {
    // Release builds always run as administrator (needed to edit the hosts file).
    // Debug builds don't, so `cargo tauri dev` works from a normal terminal.
    let mut windows = tauri_build::WindowsAttributes::new();
    if std::env::var("PROFILE").as_deref() == Ok("release") {
        windows = windows.app_manifest(include_str!("app.manifest"));
    }
    tauri_build::try_build(tauri_build::Attributes::new().windows_attributes(windows))
        .expect("failed to run tauri-build");
}
