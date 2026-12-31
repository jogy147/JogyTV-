package de.jogy.tv

import java.net.*
import java.io.*
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/** Short-lived local HTTP setup. Only accepts a small POST to a random secret path. */
internal class SetupServer(private val receive: (Map<String, String>) -> Boolean) : Closeable {
    private val closed = AtomicBoolean(false)
    private val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val listener = ServerSocket(0, 4, InetAddress.getByName("0.0.0.0"))
    val address: String = "http://${localIp()}:${listener.localPort}/$token"
    init { listener.soTimeout = 1000; Thread({ loop() }, "JogyTV-setup").apply { isDaemon = true; start() } }
    private fun localIp(): String = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().firstOrNull { it.isSiteLocalAddress }?.hostAddress ?: "127.0.0.1"
    private fun loop() {
        val expires = System.currentTimeMillis() + 10 * 60_000
        while (!closed.get() && System.currentTimeMillis() < expires) {
            try { listener.accept().use { socket -> socket.soTimeout = 3000; try { handle(socket) } catch (_: Exception) {} } } catch (_: SocketTimeoutException) {} catch (_: IOException) { break }
        }
        close()
    }
    private fun readLine(input: InputStream): String {
        val out = ByteArrayOutputStream(); while (out.size() < 8192) { val c = input.read(); if (c == -1 || c == 10) return out.toString("UTF-8").trimEnd('\r'); out.write(c) }; throw IOException("Header zu lang")
    }
    private fun handle(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream()); val request = readLine(input).split(' ')
        if (request.size < 3) return
        var length = 0; var contentType = ""
        repeat(64) { val line = readLine(input); if (line.isEmpty()) { if (request[1] != "/$token") return respond(socket, 404, "Nicht gefunden"); if (request[0] == "GET") return respond(socket, 200, page()); if (request[0] != "POST" || length !in 1..8192 || !contentType.startsWith("application/x-www-form-urlencoded")) return respond(socket, 400, "Ungültige Anfrage"); val bytes = ByteArray(length); DataInputStream(input).readFully(bytes); val form = bytes.toString(Charsets.UTF_8).split('&').mapNotNull { pair -> val parts = pair.split('=', limit=2); if (parts.size == 2) URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8") else null }.toMap(); val ok = receive(form); respond(socket, if (ok) 200 else 400, if (ok) "<h1>Übernommen</h1><p>JogyTV lädt die Senderliste. Du kannst diese Seite schließen.</p>" else "<h1>Ungültige Angaben</h1><p><a href='/$token'>Zurück</a></p>"); if (ok) close(); return }; if (line.startsWith("Content-Length:", true)) length = line.substringAfter(':').trim().toIntOrNull() ?: -1; if (line.startsWith("Content-Type:", true)) contentType = line.substringAfter(':').trim() }
    }
    private fun respond(socket: Socket, status: Int, body: String) {
        val bytes = "<!doctype html><html lang='de'><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>JogyTV</title><style>body{background:#0d151d;color:#eef6fa;font:18px system-ui;max-width:560px;margin:40px auto;padding:20px}input,select,button{box-sizing:border-box;width:100%;padding:14px;margin:8px 0 18px;font:inherit;border-radius:8px;border:1px solid #536776}button{background:#52e2c2;color:#0d151d;font-weight:bold}a{color:#52e2c2}small{color:#a6bbc9}</style>$body</html>".toByteArray(Charsets.UTF_8)
        val output = socket.getOutputStream(); output.write("HTTP/1.1 $status ${if(status==200) "OK" else "Error"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n".toByteArray()); output.write(bytes); output.flush()
    }
    private fun page() = """<h1>JogyTV einrichten</h1><p>Verbinde Deine eigene IPTV-Quelle.</p><form method="post"><label>Verbindungsart<select name="kind" id="kind" onchange="toggle()"><option value="m3u">M3U-Link</option><option value="xtream">Xtream Codes</option></select></label><div id="m3u"><label>M3U-Adresse<input name="url" type="url" placeholder="https://…" autocomplete="off"></label></div><div id="xtream" hidden><label>Server<input name="server" type="url" placeholder="https://server:port"></label><label>Benutzername<input name="user" autocomplete="off"></label><label>Passwort<input name="pass" type="password" autocomplete="off"></label></div><button>Playlist übernehmen</button></form><small>Lokale HTTP-Verbindung, nicht verschlüsselt. Nur in Deinem vertrauenswürdigen Heimnetz verwenden. Die Freigabe endet nach zehn Minuten oder nach Übernahme.</small><script>function toggle(){let x=document.getElementById('kind').value==='xtream';document.getElementById('m3u').hidden=x;document.getElementById('xtream').hidden=!x}toggle()</script>"""
    override fun close() { if (closed.compareAndSet(false,true)) try { listener.close() } catch (_: IOException) {} }
}
