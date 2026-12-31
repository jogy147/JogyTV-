package de.jogy.tv

import com.google.gson.Gson
import java.security.MessageDigest

internal data class WatchEntry(val key:String,val parent:String?,val kind:MediaKind,val label:String,val position:Long,val duration:Long,val updated:Long,val completed:Boolean)

/** A bounded, device-local history. No stream URL or login is serialized. */
internal class WatchHistory(raw:String=""){
    private val entries=LinkedHashMap<String,WatchEntry>()
    private val candidates=HashSet<String>()
    init {
        try { Gson().fromJson(raw,Array<WatchEntry>::class.java)?.filter{it.key.matches(Regex("[0-9a-f]+:[0-9a-f]{64}"))&&it.position>=0&&it.duration>=0&&it.updated>=0}?.sortedByDescending{it.updated}?.take(LIMIT)?.forEach{entries[it.key]=it} }catch(_:Exception){}
        rebuild()
    }
    companion object {
        const val LIMIT=800
        private val hex="0123456789abcdef"
        private fun prefix(url:String)=url.hashCode().toUInt().toString(16)
        fun key(ch:Channel):String {
            val hash=MessageDigest.getInstance("SHA-256").digest(ch.url.toByteArray(Charsets.UTF_8))
            return prefix(ch.url)+":"+buildString(64){for(b in hash){val n=b.toInt() and 255;append(hex[n ushr 4]);append(hex[n and 15])}}
        }
    }
    private fun rebuild(){candidates.clear();for(e in entries.values){candidates.add(e.key.substringBefore(':'));e.parent?.let{candidates.add(it.substringBefore(':'))}}}
    fun entry(ch:Channel):WatchEntry?=if(prefix(ch.url) in candidates)entries[key(ch)]else null
    fun best(ch:Channel,unfinished:Boolean=false):WatchEntry? {
        if(prefix(ch.url) !in candidates)return null
        val k=key(ch)
        if(ch.seriesId.isBlank())return entries[k]?.takeIf{!unfinished||canResume(it)}
        return entries.values.asSequence().filter{it.parent==k&&(!unfinished||canResume(it))}.maxByOrNull{it.updated}
    }
    fun canResume(e:WatchEntry)=!e.completed&&e.kind!=MediaKind.LIVE&&e.position>=5000&&(e.duration<=0||e.position<e.duration-1000)
    fun save(ch:Channel,parent:Channel?,position:Long,duration:Long,completed:Boolean=false,now:Long=System.currentTimeMillis()):Boolean{
        if(ch.seriesId.isNotBlank()||position<0||(!completed&&ch.kind!=MediaKind.LIVE&&position<5000))return false
        val k=key(ch)
        val d=duration.coerceAtLeast(0)
        val pos=if(d>0)position.coerceAtMost(d)else position
        entries.remove(k)
        entries[k]=WatchEntry(k,parent?.let{key(it)},ch.kind,ch.name.take(180),pos,d,now,completed)
        while(entries.size>LIMIT){val oldest=entries.values.minByOrNull{it.updated}?:break;entries.remove(oldest.key)}
        rebuild()
        return true
    }
    fun clear(){entries.clear();rebuild()}
    fun json()=Gson().toJson(entries.values.toList())
    fun ranked(items:List<Channel>,unfinished:Boolean):List<Channel> = items.mapNotNull{ch->best(ch,unfinished)?.let{ch to it.updated}}.sortedByDescending{it.second}.map{it.first}
}
