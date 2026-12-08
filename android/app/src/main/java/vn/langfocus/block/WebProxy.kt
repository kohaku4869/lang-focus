package vn.langfocus.block

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.system.OsConstants
import androidx.annotation.RequiresApi
import vn.langfocus.model.Engine
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/** Apps that open arbitrary web links, i.e. browsers. */
object Browsers {
    fun find(ctx: Context): Set<String> {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE)
        return ctx.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .filter { it != ctx.packageName }
            .toSet()
    }
}

/**
 * Local HTTP proxy that the VPN advertises to the browsers it captures.
 * It only ever sees the host name (CONNECT host:443); HTTPS stays encrypted end to end.
 * Blocked hosts are refused, everything else is tunnelled straight through.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class WebProxy(
    private val ctx: Context,
    /** Used to keep our own outgoing sockets out of the VPN. */
    private val protect: (Socket) -> Boolean,
) {
    @Volatile var blocked: Set<String> = emptySet()
    /** Only these apps may use the proxy (blocked apps must not tunnel through it). */
    @Volatile var allowedUids: Set<Int> = emptySet()

    private val server = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "lang-proxy").apply { isDaemon = true } }
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    val port: Int get() = server.localPort

    init {
        pool.execute {
            while (!server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                pool.execute { handle(client) }
            }
        }
    }

    fun close() {
        runCatching { server.close() }
        pool.shutdownNow()
    }

    private fun ownerUid(client: Socket): Int = try {
        cm.getConnectionOwnerUid(
            OsConstants.IPPROTO_TCP,
            client.remoteSocketAddress as InetSocketAddress,
            client.localSocketAddress as InetSocketAddress,
        )
    } catch (_: Exception) {
        -1
    }

    private fun handle(client: Socket) {
        client.use {
            client.soTimeout = 30_000
            if (ownerUid(client) !in allowedUids) return
            val input = client.getInputStream()
            val out = client.getOutputStream()
            val head = readHead(input) ?: return
            val requestLine = head.lineSequence().first()
            val parts = requestLine.split(' ')
            if (parts.size < 3) return
            val (method, target) = parts[0] to parts[1]

            val (host, port) = if (method.equals("CONNECT", true)) {
                hostPort(target, 443)
            } else {
                val uri = runCatching { Uri.parse(target) }.getOrNull()
                val h = uri?.host ?: head.lineSequence().firstOrNull { it.startsWith("Host:", true) }
                    ?.substringAfter(':')?.trim()?.let { hostPort(it, 80).first } ?: return
                h to (uri?.port?.takeIf { it > 0 } ?: 80)
            }

            if (Engine.hostBlocked(host, blocked)) {
                refuse(out, host, method.equals("CONNECT", true))
                return
            }

            val upstream = Socket()
            try {
                protect(upstream)
                upstream.connect(InetSocketAddress(host, port), 10_000)
                upstream.soTimeout = 0
                client.soTimeout = 0
                if (method.equals("CONNECT", true)) {
                    out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                    out.flush()
                } else {
                    upstream.getOutputStream().write(head.toByteArray(Charsets.ISO_8859_1))
                }
                val up = pool.submit { pipe(input, upstream.getOutputStream()); runCatching { upstream.shutdownOutput() } }
                pipe(upstream.getInputStream(), out)
                up.cancel(true)
            } catch (_: Exception) {
                runCatching { out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n".toByteArray()) }
            } finally {
                runCatching { upstream.close() }
            }
        }
    }

    private fun refuse(out: OutputStream, host: String, connect: Boolean) {
        val body = if (connect) "" else """
            <!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <body style="background:#111113;color:#ededef;font-family:sans-serif;display:grid;place-items:center;height:90vh;text-align:center">
            <div><h2 style="font-weight:600">$host đang bị chặn</h2><p style="color:#a1a1aa">Lặng đang giúp bạn tập trung.</p></div>
        """.trimIndent()
        val bytes = body.toByteArray()
        val head = "HTTP/1.1 403 Forbidden\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        runCatching { out.write(head.toByteArray()); out.write(bytes); out.flush() }
    }

    private fun hostPort(s: String, default: Int): Pair<String, Int> {
        if (s.startsWith("[")) { // IPv6 literal
            val end = s.indexOf(']')
            return s.substring(1, end) to (s.substring(end + 1).removePrefix(":").toIntOrNull() ?: default)
        }
        val i = s.lastIndexOf(':')
        return if (i > 0) s.substring(0, i) to (s.substring(i + 1).toIntOrNull() ?: default) else s to default
    }

    /** Read up to the blank line that ends the request head (max 32 KB). */
    private fun readHead(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var match = 0
        val end = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (buf.size() < 32 * 1024) {
            val b = input.read()
            if (b < 0) return null
            buf.write(b)
            match = if (b.toByte() == end[match]) match + 1 else if (b.toByte() == end[0]) 1 else 0
            if (match == 4) return buf.toString(Charsets.ISO_8859_1.name())
        }
        return null
    }

    private fun pipe(from: InputStream, to: OutputStream) {
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                to.write(buf, 0, n)
                to.flush()
            }
        } catch (_: Exception) {
        }
    }
}
