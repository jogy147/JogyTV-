package de.jogy.tv

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

internal data class XtreamAccount(val base: String, val user: String, val password: String, val output: String) {
    private fun encode(s: String) = URLEncoder.encode(s,"UTF-8")
    private fun path(s:String) = encode(s).replace("+","%20")
    fun api(action: String? = null, parameter: Pair<String,String>? = null): String = "$base/player_api.php?username=${encode(user)}&password=${encode(password)}" + (action?.let{"&action=${encode(it)}"} ?: "")+(parameter?.let{"&${encode(it.first)}=${encode(it.second)}"} ?: "")
    fun stream(type:String,id:String,extension:String) = "$base/$type/${path(user)}/${path(password)}/${path(id)}.${path(extension)}"
    companion object {
        fun fromLink(link:String):XtreamAccount? = try {
            val u=URL(Playlist.httpUrl(link)); val p=u.path; val file=p.substringAfterLast('/')
            if(file !in setOf("get.php","player_api.php")) null else {
                val params=u.query.orEmpty().split('&').mapNotNull{val a=it.split('=',limit=2); if(a.size==2)URLDecoder.decode(a[0],"UTF-8") to URLDecoder.decode(a[1],"UTF-8") else null}.toMap()
                val user=params["username"].orEmpty();val pass=params["password"].orEmpty()
                if(user.isBlank()||pass.isBlank())null else XtreamAccount("${u.protocol}://${u.authority}${p.substringBeforeLast('/')}",user,pass,if(params["output"] in setOf("m3u8","hls"))"m3u8" else "ts")
            }
        } catch(_:Exception){null}
    }
}

/** Authenticates with the provider's Xtream API. Catalog arrays are consumed one item at a time. */
internal object XtreamClient {
    private fun JsonObject.str(key:String):String = get(key)?.takeIf{it.isJsonPrimitive}?.asString.orEmpty()
    private fun JsonObject.obj(key:String):JsonObject? = get(key)?.takeIf{it.isJsonObject}?.asJsonObject
    private fun request(url:String, short:Boolean=false, block:(JsonReader)->Unit) {
        var target=URL(url)
        repeat(5) {
            val conn=target.openConnection() as HttpURLConnection
            conn.connectTimeout=if(short)5000 else 20_000;conn.readTimeout=if(short)8000 else 60_000;conn.instanceFollowRedirects=false
            conn.setRequestProperty("User-Agent","JogyTV/0.2.1 (Android; LibVLC)");conn.setRequestProperty("Accept","application/json");conn.setRequestProperty("Accept-Encoding","gzip")
            try {
                val code=conn.responseCode
                if(code in listOf(301,302,303,307,308)) {
                    val next=URL(target,conn.getHeaderField("Location") ?: throw PlaylistFailure("Xtream-API: Weiterleitung ohne Ziel."))
                    if(!next.host.equals(target.host,true) || next.protocol !in setOf("http","https") || (target.protocol=="https" && next.protocol!="https"))throw PlaylistFailure("Xtream-API: unsichere Weiterleitung. Offizielle Serveradresse prüfen.")
                    target=next; return@repeat
                }
                if(code !in 200..299)throw PlaylistFailure("Xtream-API: HTTP $code. Anbieter und Zugang prüfen.",code)
                PushbackInputStream(BufferedInputStream(conn.inputStream),2).use{ raw ->
                    val a=raw.read();val b=raw.read();if(b>=0)raw.unread(b);if(a>=0)raw.unread(a)
                    val data=if(a==31&&b==139)GZIPInputStream(raw)else raw
                    JsonReader(InputStreamReader(data,Charsets.UTF_8)).use{r->block(r)}
                };return
            } finally {conn.disconnect()}
        }
        throw PlaylistFailure("Xtream-API: zu viele Weiterleitungen.")
    }
    private fun root(account:XtreamAccount, action:String?=null, parameter:Pair<String,String>?=null,short:Boolean=false):JsonObject {
        var obj:JsonObject?=null;request(account.api(action,parameter),short){r->val value=JsonParser.parseReader(r);if(value.isJsonObject)obj=value.asJsonObject}
        return obj ?: throw PlaylistFailure("Xtream-API: unerwartete Antwort.")
    }
    private fun rows(account:XtreamAccount, action:String, each:(JsonObject)->Unit) {
        request(account.api(action)){r->if(r.peek()!=JsonToken.BEGIN_ARRAY)throw PlaylistFailure("Xtream-API: $action liefert keine Liste.");r.beginArray();var n=0;while(r.hasNext()){val value=JsonParser.parseReader(r);if(value.isJsonObject) each(value.asJsonObject);if(++n>250_000)throw PlaylistFailure("Xtream-API: zu viele Einträge.")};r.endArray()}
    }
    private fun authenticate(account:XtreamAccount):XtreamAccount {
        val info=root(account).obj("user_info") ?: throw PlaylistFailure("Xtream-API: keine Anmeldebestätigung erhalten.")
        if(info.str("auth") !in setOf("1","true") || info.str("status").let{it.isNotBlank()&&!it.equals("Active",true)})throw PlaylistFailure("Xtream-API: Zugang nicht aktiv oder Anmeldedaten ungültig.")
        val formats=info.get("allowed_output_formats")?.takeIf{it.isJsonArray}?.asJsonArray?.mapNotNull{it.takeIf{e->e.isJsonPrimitive}?.asString}.orEmpty()
        return if(formats.isNotEmpty()&&account.output !in formats)account.copy(output=if("m3u8" in formats)"m3u8" else "ts")else account
    }
    private fun extension(value:String, fallback:String="mp4")=value.takeIf{it.matches(Regex("[A-Za-z0-9]{1,8}"))} ?: fallback
    private fun metadata(row:JsonObject):CardMetadata {
        val image=row.str("movie_image").ifBlank{row.str("cover_big")}.ifBlank{row.str("cover")}.ifBlank{row.str("stream_icon")}
        val description=row.str("plot").ifBlank{row.str("description")}
        val year=row.str("year").ifBlank{row.str("releaseDate")}.ifBlank{row.str("releasedate")}.ifBlank{row.str("release_date")}.ifBlank{row.str("air_date")}
        val meta=CardMetadataTools.line(year,row.str("duration_secs"),row.str("duration"),row.str("episode_run_time"))
        return CardMetadata(image,description.take(1800),meta)
    }
    fun movieInfo(account:XtreamAccount,channel:Channel):CardMetadata {
        if(channel.kind!=MediaKind.MOVIE)return CardMetadata()
        val id=try{URL(channel.url).path.substringAfterLast('/').substringBefore('.')}catch(_:Exception){""}
        if(id.isBlank()||!id.all{it.isDigit()})return CardMetadata()
        val response=root(account,"get_vod_info","vod_id" to id,short=true)
        return response.obj("info")?.let{metadata(it)}?:CardMetadata()
    }
    fun catalog(account:XtreamAccount, progress:(String)->Unit={}):ParsedPlaylist {
        progress("Xtream: Anmeldung…"); val a=authenticate(account); val result=ArrayList<Channel>();var rejected=0
        val specs=listOf(Triple(MediaKind.LIVE,"live","get_live_streams"),Triple(MediaKind.MOVIE,"vod","get_vod_streams"),Triple(MediaKind.SERIES,"series","get_series"))
        for((kind,type,action) in specs){
            progress("Xtream: ${kind.label} laden…");val categories=HashMap<String,String>()
            rows(a,"get_${type}_categories"){c->val id=c.str("category_id");if(id.isNotBlank())categories[id]=c.str("category_name")}
            rows(a,action){row->
                val id=row.str(if(kind==MediaKind.SERIES)"series_id" else "stream_id")
                if(id.isBlank()){rejected++;return@rows}
                val name=row.str("name").ifBlank{"Eintrag $id"};val group=categories[row.str("category_id")].orEmpty().ifBlank{"Ohne Gruppe"}
                val url=when(kind){MediaKind.LIVE->a.stream("live",id,a.output);MediaKind.MOVIE->a.stream("movie",id,extension(row.str("container_extension")));MediaKind.SERIES->a.stream("series",id,"catalog")}
                val data=if(kind==MediaKind.LIVE)CardMetadata(image=row.str("stream_icon"))else metadata(row)
                result.add(Channel(name,url,group,row.str("epg_channel_id"),kind,if(kind==MediaKind.SERIES)id else "",data.image,data.description.take(600),data.meta));if(result.size>250_000)throw PlaylistFailure("Xtream-API: mehr als 250.000 Einträge.")
            }
        }
        if(result.isEmpty())throw PlaylistFailure("Xtream-API: Konto liefert keine Einträge.")
        return ParsedPlaylist(result,rejected)
    }
    private fun introRange(row:JsonObject?):IntroRange? {
        if(row==null)return null
        fun range(start:String,end:String,ms:Boolean=false)=EpisodePlayback.range(EpisodePlayback.timeValue(start,ms),EpisodePlayback.timeValue(end,ms))
        return range(row.str("intro_start_ms"),row.str("intro_end_ms"),true)
            ?:range(row.str("intro_start"),row.str("intro_end"))
            ?:row.obj("intro")?.let{range(it.str("start_ms"),it.str("end_ms"),true)?:range(it.str("start"),it.str("end"))}
    }
    fun episodes(account:XtreamAccount, series:Channel):List<Channel> {
        val response=root(account,"get_series_info","series_id" to series.seriesId)
        val episodes=response.get("episodes") ?: throw PlaylistFailure("Xtream-API: keine Folgen verfügbar.")
        val groups=if(episodes.isJsonObject)episodes.asJsonObject.entrySet().map{it.key to it.value} else if(episodes.isJsonArray)episodes.asJsonArray.mapIndexed{i,e->(i+1).toString() to e} else emptyList()
        val result=ArrayList<Channel>()
        for((season,entries) in groups.sortedBy{it.first.toIntOrNull()?:Int.MAX_VALUE}){
            if(!entries.isJsonArray)continue
            for(value in entries.asJsonArray.sortedBy{it.takeIf{v->v.isJsonObject}?.asJsonObject?.str("episode_num")?.toIntOrNull()?:Int.MAX_VALUE}){if(!value.isJsonObject)continue;val e=value.asJsonObject;val id=e.str("id").ifBlank{e.str("stream_id")};if(id.isBlank())continue
                val number=e.str("episode_num").ifBlank{"?"};val info=e.obj("info")
                val title=EpisodeTitles.label(series.name,season,number,e.str("episode_title"),info?.str("episode_title").orEmpty(),e.str("title"),info?.str("title").orEmpty(),info?.str("name").orEmpty(),e.str("name"))
                val image=info?.str("movie_image").orEmpty().ifBlank{info?.str("cover_big").orEmpty()}.ifBlank{e.str("movie_image")}
                val data=info?.let{metadata(it)}?:CardMetadata();val fallback=metadata(e)
                val plot=data.description.ifBlank{fallback.description}
                val intro=introRange(info)?:introRange(e)
                result.add(Channel(title,account.stream("series",id,extension(e.str("container_extension"))),"Staffel $season",kind=MediaKind.SERIES,image=image,description=plot,meta=data.meta.ifBlank{fallback.meta},episodeSeason=season.toIntOrNull()?:-1,episodeNumber=number.toIntOrNull()?:-1,introStartMs=intro?.start?:-1L,introEndMs=intro?.end?:-1L))
            }
        }
        if(result.isEmpty())throw PlaylistFailure("Xtream-API: keine Folgen verfügbar.")
        return result
    }
    fun epg(account:XtreamAccount,channel:Channel):List<Programme>{
        val id=try{URL(channel.url).path.substringAfterLast('/').substringBefore('.')}catch(_:Exception){""}
        if(id.isBlank()||!id.all{it.isDigit()})return emptyList()
        val r=root(account,"get_short_epg","stream_id" to id)
        val rows=r.get("epg_listings")?.takeIf{it.isJsonArray}?.asJsonArray?:return emptyList()
        return rows.mapNotNull{v->if(!v.isJsonObject)return@mapNotNull null;val e=v.asJsonObject
            val start=Epg.timestamp(e.str("start_timestamp"))?:Epg.date(e.str("start"),"yyyy-MM-dd HH:mm:ss")?:return@mapNotNull null
            val end=Epg.timestamp(e.str("stop_timestamp").ifBlank{e.str("end_timestamp")})?:Epg.date(e.str("end"),"yyyy-MM-dd HH:mm:ss")?:return@mapNotNull null
            val title=Epg.decode(e.str("title"));if(end<=start||title.isBlank())null else Programme(title,start,end,Epg.decode(e.str("description")))
        }.sortedBy{it.start}
    }
    fun writeCache(file:File, channels:List<Channel>){
        fun clean(value:String)=value.replace('\r',' ').replace('\n',' ').replace('"','’')
        file.bufferedWriter().use{out->out.appendLine("#EXTM3U");for(ch in channels){out.appendLine("#EXTINF:-1 tvg-id=\"${clean(ch.epgId)}\" group-title=\"${clean(ch.group)}\" tvg-type=\"${ch.kind.name.lowercase()}\" jogy-series-id=\"${clean(ch.seriesId)}\" tvg-logo=\"${clean(ch.image)}\" jogy-description=\"${clean(ch.description)}\" jogy-meta=\"${clean(ch.meta)}\",${ch.name.replace('\r',' ').replace('\n',' ')}");out.appendLine(ch.url)}}
    }
}
