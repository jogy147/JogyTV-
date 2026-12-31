package de.jogy.tv

import java.io.*
import java.net.*
import java.util.zip.GZIPInputStream
import javax.net.ssl.SSLException

internal class PlaylistFailure(val safeMessage: String,val httpCode: Int? = null): IOException(safeMessage)
internal object PlaylistLoader {
    private const val MAX_BYTES = 128L * 1024 * 1024
    fun fetch(source: String, target: File, onParsing: () -> Unit = {}, progress: (Long) -> Unit = {}): ParsedPlaylist {
        var url = URL(Playlist.httpUrl(source))
        for (redirect in 0..8) {
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000; conn.readTimeout = 60_000; conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "JogyTV/0.3.0 (Android; LibVLC)")
            conn.setRequestProperty("Accept", "application/x-mpegURL, audio/x-mpegurl, text/plain, */*")
            conn.setRequestProperty("Accept-Encoding", "gzip")
            try {
                val code = conn.responseCode
                if(code in listOf(301,302,303,307,308)) {
                    val location = conn.getHeaderField("Location") ?: throw PlaylistFailure("HTTP $code: Weiterleitung ohne Ziel.")
                    url = URL(url, location); Playlist.httpUrl(url.toExternalForm()); continue
                }
                if(code !in 200..299) throw PlaylistFailure(when(code) {401,403->"HTTP $code: Anbieter verweigert den Zugriff. Link und Zugang prüfen."; 404->"HTTP 404: Playlist nicht gefunden."; 429->"HTTP 429: Zu viele Anfragen; später erneut versuchen."; 884->"HTTP 884: Der Anbieter liefert über die M3U-Adresse keine Playlist."; else->"HTTP $code: Server liefert keine Playlist."},code)
                val input = PushbackInputStream(BufferedInputStream(conn.inputStream), 2)
                input.use { raw ->
                    val a=raw.read(); val b=raw.read(); if(b>=0)raw.unread(b);if(a>=0)raw.unread(a)
                    val data = if(a==0x1f && b==0x8b) GZIPInputStream(raw) else raw
                    data.use { stream -> target.outputStream().buffered().use { out ->
                        val buffer=ByteArray(32768); var total=0L; var last=0L
                        while(true) { val n=stream.read(buffer); if(n<0)break; total+=n; if(total>MAX_BYTES)throw PlaylistFailure("Playlist größer als 128 MB. Bitte kleinere Liste verwenden.");out.write(buffer,0,n); if(total-last>=512*1024){last=total;progress(total)} }
                        progress(total)
                    }}
                }
                onParsing()
                val parsed = read(target, url.toExternalForm())
                if(parsed.channels.isEmpty()) throw PlaylistFailure(if(target.length()==0L) "Der Server hat eine leere Playlist geliefert." else "Keine abspielbaren Einträge gefunden (${parsed.rejected} ungültige Zeilen). M3U-Link prüfen.")
                return parsed.copy(base = url.toExternalForm())
            } finally { conn.disconnect() }
        }
        throw PlaylistFailure("Zu viele HTTP-Weiterleitungen.")
    }
    fun read(file: File, base: String? = null): ParsedPlaylist {
        val raw=PushbackInputStream(BufferedInputStream(file.inputStream()),3)
        raw.use { stream ->
            val bytes=ByteArray(3); val n=stream.read(bytes); if(n>0)stream.unread(bytes,0,n)
            val charset=when { n>=2 && bytes[0]==0xff.toByte() && bytes[1]==0xfe.toByte()->Charsets.UTF_16LE; n>=2 && bytes[0]==0xfe.toByte() && bytes[1]==0xff.toByte()->Charsets.UTF_16BE; else->Charsets.UTF_8 }
            val reader=InputStreamReader(stream,charset).buffered(); reader.mark(4096)
            val prefix=CharArray(1024); val count=reader.read(prefix); reader.reset()
            val start=if(count>0)String(prefix,0,count).trimStart('\uFEFF',' ','\n','\r','\t') else ""
            if(start.startsWith("<") || start.startsWith("{") || start.startsWith("["))throw PlaylistFailure("Der Server liefert HTML oder JSON statt einer M3U-Playlist.")
            return Playlist.parseDetailed(reader,base)
        }
    }
    fun explain(error: Exception): String = when(error) { is PlaylistFailure->error.safeMessage; is SocketTimeoutException->"Zeitüberschreitung beim Laden. Anbieter und Netzwerk prüfen."; is UnknownHostException->"Serveradresse nicht erreichbar (DNS)."; is SSLException->"HTTPS-Verbindung fehlgeschlagen (Zertifikat/TLS)."; is ConnectException->"Verbindung zum IPTV-Server fehlgeschlagen."; is MalformedURLException->"Ungültige M3U-Adresse."; else->"Import fehlgeschlagen (${error.javaClass.simpleName}). Netzwerk oder Speicher prüfen." }
}
