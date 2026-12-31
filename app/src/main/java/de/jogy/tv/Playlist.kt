package de.jogy.tv

import java.io.Reader
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

internal enum class MediaKind(val label: String) { LIVE("Live-TV"), MOVIE("Filme"), SERIES("Serien") }
internal data class Channel(val name: String, val url: String, val group: String, val epgId: String = "", val kind: MediaKind = MediaKind.LIVE, val seriesId: String = "", val image: String = "", val description: String = "", val meta:String = "", val episodeSeason:Int = -1, val episodeNumber:Int = -1, val introStartMs:Long = -1L, val introEndMs:Long = -1L)
internal data class ParsedPlaylist(val channels: List<Channel>, val rejected: Int, val base: String? = null, val epgUrl: String? = null)
internal object Playlist {
    private val attr = Regex("([\\w-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))")
    private val streamScheme = Regex("^(https?|rtsp|rtmp|udp|rtp)://", RegexOption.IGNORE_CASE)
    private val episode = Regex("(?:\\bS\\d{1,2}[ ._-]*E\\d{1,3}\\b|\\b\\d{1,2}x\\d{1,3}\\b)", RegexOption.IGNORE_CASE)
    private val seriesGroup = Regex("(?:^|[^\\p{L}])(series|serien|serie|staffeln|tv shows|tv-show|séries)(?:$|[^\\p{L}])", RegexOption.IGNORE_CASE)
    private val movieGroup = Regex("(?:^|[^\\p{L}])(vod|film|filme|movies|movie|cinema|kino|filmes|películas)(?:$|[^\\p{L}])", RegexOption.IGNORE_CASE)
    fun parse(reader: Reader): List<Channel> = parseDetailed(reader).channels
    fun parseDetailed(reader: Reader, base: String? = null): ParsedPlaylist {
        val result = ArrayList<Channel>()
        val groups = HashMap<String, String>() // share group strings across large playlists
        var rejected = 0; var name = ""; var group = ""; var epg = ""; var type = ""; var seriesId = ""; var image=""; var description=""; var meta=""; var epgUrl:String?=null; var pending = false
        reader.buffered().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim().removePrefix("\uFEFF").trim()
                if(line.startsWith("#EXTM3U",true)){
                    val attrs=attr.findAll(line).associate{m->m.groupValues[1].lowercase(Locale.ROOT) to m.groupValues.drop(2).firstOrNull{it.isNotEmpty()}.orEmpty()}
                    val rawUrl=(attrs["x-tvg-url"]?:attrs["url-tvg"]).orEmpty().substringBefore(',').trim()
                    if(rawUrl.isNotBlank())epgUrl=try{httpUrl(if(base!=null)URL(URL(base),rawUrl).toExternalForm()else rawUrl)}catch(_:Exception){null}
                } else if (line.startsWith("#EXTINF:", true)) {
                    var quote: Char? = null; var split = -1
                    for (i in line.indices) { val c = line[i]; if ((c == '"' || c == '\'') && (quote == null || quote == c)) quote = if (quote == c) null else c; if (c == ',' && quote == null) { split = i; break } }
                    val metadata = if (split >= 0) line.substring(0, split) else line
                    val map = attr.findAll(metadata).associate { m -> m.groupValues[1].lowercase(Locale.ROOT) to m.groupValues.drop(2).firstOrNull{it.isNotEmpty()}.orEmpty() }
                    name = if (split >= 0) line.substring(split + 1).trim().ifBlank { map["tvg-name"].orEmpty() } else map["tvg-name"].orEmpty()
                    group = map["group-title"].orEmpty(); epg = map["tvg-id"].orEmpty(); type = map["tvg-type"] ?: map["type"] ?: map["media-type"] ?: ""; seriesId=map["jogy-series-id"].orEmpty(); image=map["tvg-logo"].orEmpty(); description=(map["jogy-description"]?:map["tvg-description"]?:map["description"]).orEmpty().take(1800); meta=map["jogy-meta"].orEmpty().take(100); pending = true
                } else if (line.startsWith("#EXTGRP:", true)) group = line.substringAfter(':').trim()
                else if (line.isNotEmpty() && !line.startsWith('#')) {
                    val url = normalizeStream(line, if(pending) base else null)
                    if (url != null) {
                        val display = name.ifBlank { "Eintrag ${result.size + 1}" }
                        val kind = classify(url, group, display, type)
                        val category = group.ifBlank { "Ohne Gruppe" }
                        result.add(Channel(display, url, groups.getOrPut(category){category}, epg, kind, seriesId,image,description,meta))
                        if(result.size > 250_000) throw PlaylistFailure("Mehr als 250.000 Einträge. Bitte eine kleinere Playlist verwenden.")
                    } else rejected++
                    name = ""; group = ""; epg = ""; type = ""; seriesId=""; image=""; description=""; meta=""; pending = false
                }
            }
        }
        return ParsedPlaylist(result, rejected,epgUrl=epgUrl)
    }
    fun classify(url: String, group: String, name: String, type: String = ""): MediaKind {
        // Xtream paths carry the strongest signal; do not treat a live cinema channel as a film.
        val path = try { URI(url).path.orEmpty().lowercase(Locale.ROOT) } catch (_: Exception) { url.substringBefore('?').lowercase(Locale.ROOT) }
        val first = path.trimStart('/').substringBefore('/')
        if(first == "live") return MediaKind.LIVE
        if(first == "series") return MediaKind.SERIES
        if(first == "movie" || first == "vod") return MediaKind.MOVIE
        when(type.trim().lowercase(Locale.ROOT)) { "live", "tv", "channel" -> return MediaKind.LIVE; "series", "serie", "episode" -> return MediaKind.SERIES; "vod", "movie", "film" -> return MediaKind.MOVIE }
        val videoFile = path.substringAfterLast('.').lowercase(Locale.ROOT) in setOf("mp4","mkv","avi","mov","webm","m4v","wmv")
        if(seriesGroup.containsMatchIn(group) || (videoFile && episode.containsMatchIn(name))) return MediaKind.SERIES
        if(movieGroup.containsMatchIn(group) || videoFile) return MediaKind.MOVIE
        return MediaKind.LIVE
    }
    fun normalizeStream(value: String, base: String? = null): String? {
        val trimmed = value.trim().replace(" ", "%20")
        val candidate = if(streamScheme.containsMatchIn(trimmed)) trimmed else if(base != null && !trimmed.contains("://") && (trimmed.startsWith('/') || trimmed.contains('.'))) try { URL(URL(base), trimmed).toExternalForm() } catch (_: Exception) { return null } else return null
        if(!streamScheme.containsMatchIn(candidate)) return null
        // The VLC engine accepts non-ASCII URLs; avoid rejecting them with a strict java.net.URI test.
        if(candidate.startsWith("http", true)) { try { if(URL(candidate).host.isNullOrBlank()) return null } catch (_: Exception) { return null } }
        return candidate
    }
    fun validStream(value: String): Boolean = normalizeStream(value) != null
    fun httpUrl(value: String): String {
        val trimmed = value.trim().replace(" ", "%20"); val url = URL(trimmed)
        require(url.protocol.lowercase(Locale.ROOT) in setOf("http", "https") && !url.host.isNullOrBlank() && url.userInfo == null && url.ref == null) { "HTTP- oder HTTPS-Adresse erforderlich" }
        return trimmed
    }
    fun xtream(server: String, user: String, pass: String): String {
        val base = httpUrl(server).trimEnd('/'); require(URL(base).query == null && user.isNotBlank() && pass.isNotBlank()) { "Server, Benutzer und Passwort erforderlich" }
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return "$base/get.php?username=${enc(user)}&password=${enc(pass)}&type=m3u_plus&output=ts"
    }
}
