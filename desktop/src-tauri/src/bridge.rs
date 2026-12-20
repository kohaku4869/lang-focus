//! Tiny local HTTP endpoint for the browser extension (127.0.0.1 only).
//!
//! `GET /rules?b=<browser>` with header `X-Lang: 1` returns the "allow only" rules
//! and records that browser's extension as alive. The custom header keeps ordinary
//! web pages from calling it (they would need a CORS preflight we never answer).

use crate::guard;
use serde_json::json;
use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream};
use std::time::Duration;

pub const PORT: u16 = 47811;

pub fn start() {
    let Ok(listener) = TcpListener::bind(("127.0.0.1", PORT)) else {
        eprintln!("[lang] bridge: port {PORT} unavailable");
        return;
    };
    std::thread::Builder::new()
        .name("lang-bridge".into())
        .spawn(move || {
            for stream in listener.incoming().flatten() {
                std::thread::spawn(move || {
                    let _ = handle(stream);
                });
            }
        })
        .expect("bridge thread");
}

fn handle(mut s: TcpStream) -> std::io::Result<()> {
    s.set_read_timeout(Some(Duration::from_secs(3)))?;
    let mut buf = [0u8; 4096];
    let mut n = 0;
    while n < buf.len() {
        let k = s.read(&mut buf[n..])?;
        if k == 0 {
            break;
        }
        n += k;
        if buf[..n].windows(4).any(|w| w == b"\r\n\r\n") {
            break;
        }
    }
    let head = String::from_utf8_lossy(&buf[..n]);
    let mut lines = head.lines();
    let request = lines.next().unwrap_or("");
    let has_header = lines.any(|l| l.to_ascii_lowercase().replace(' ', "") == "x-lang:1");
    let path = request.split_whitespace().nth(1).unwrap_or("");

    let (status, body) = if !request.starts_with("GET ") || !has_header || !path.starts_with("/rules") {
        ("404 Not Found", "{}".to_string())
    } else {
        let browser = path
            .split_once("b=")
            .map(|(_, v)| v.split('&').next().unwrap_or("").to_string())
            .unwrap_or_default();
        guard::heartbeat(&browser);
        let r = guard::current_rules();
        ("200 OK", json!({ "active": r.active, "allow": r.domains, "strict": r.strict }).to_string())
    };
    write!(
        s,
        "HTTP/1.1 {status}\r\nContent-Type: application/json\r\nCache-Control: no-store\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
        body.len()
    )
}
