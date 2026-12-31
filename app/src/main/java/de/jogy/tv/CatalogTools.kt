package de.jogy.tv

import java.text.Normalizer
import java.util.Locale

/** Pure catalog and sync logic, shared by TV UI and tests. */
internal object CatalogTools {
    private val special = mapOf("DE" to listOf("DE","DEUTSCH","DEUTSCHLAND","GERMAN","GERMANY","DACH"), "AT" to listOf("AT","AUSTRIA","ÖSTERREICH","OESTERREICH"), "CH" to listOf("CH","SCHWEIZ","SWISS","SWITZERLAND"))
    private val marks=Regex("\\p{M}+")
    private val separator=Regex("[^\\p{L}\\p{N}]+")
    private val whitespace=Regex("\\s+")
    private fun stripped(s:String)=Normalizer.normalize(s,Normalizer.Form.NFD).replace(marks,"").uppercase(Locale.ROOT)
    private fun words(s:String)=stripped(s).replace(separator," ").trim().split(whitespace).filter{it.isNotBlank()}
    fun preferred(group:String, prefix:String):Boolean {
        if(prefix.isBlank())return false
        val code=prefix.trim().uppercase(Locale.ROOT)
        if((code=="DE"&&group.trimStart().startsWith("🇩🇪"))||(code=="AT"&&group.trimStart().startsWith("🇦🇹"))||(code=="CH"&&group.trimStart().startsWith("🇨🇭")))return true
        val token=words(group).firstOrNull() ?: return false
        return (special[code]?:listOf(code)).any{stripped(it)==token}
    }
    // Shorten only display labels, never the source group keys.
    private val roundTheClock=Regex("""^\s*(?:(?:\[[A-Z]{2,3}]|[A-Z]{2,3})\s*(?:[|:\-–—]\s*|\s+))?24\s*/\s*7(?:\s*[|:\-–—]\s*|\s+)(.+)$""", RegexOption.IGNORE_CASE)
    fun groupDisplayNames(groups:List<String>):List<String> {
        val short=groups.map{original->roundTheClock.matchEntire(original)?.groupValues?.get(1)?.trim()?.takeIf{it.isNotBlank()}?:original}
        val counts=short.groupingBy{it.lowercase(Locale.ROOT)}.eachCount()
        return groups.mapIndexed{i,original->if(counts[short[i].lowercase(Locale.ROOT)]==1)short[i] else original}
    }
    fun groups(items:List<Channel>,prefix:String):List<String> = items.map{it.group}.distinct().sortedWith(compareBy<String>{if(preferred(it,prefix))0 else 1}.then(String.CASE_INSENSITIVE_ORDER))
    /** Preserve provider's channel order within preferred and remaining groups. */
    fun prioritize(items:List<Channel>,prefix:String):List<Channel> {
        if(prefix.isBlank())return items
        val matching=HashMap<String,Boolean>();val (first,rest)=items.partition{matching.getOrPut(it.group){preferred(it.group,prefix)}};return first+rest
    }
    fun search(items:List<Channel>,query:String):List<Channel> {
        val terms=words(query);if(terms.isEmpty())return items
        return items.filter{val title=stripped(it.name).replace(separator," ");terms.all{word->title.contains(word)}}
    }
    fun navigationLabel(section:MediaKind,group:String,query:String?,count:Int):String {
        val scope=if(!query.isNullOrBlank())"Suche: „$query“" else group.ifBlank{"Alle ${if(section==MediaKind.LIVE)"Sender" else section.label}"}
        return "${section.label} › $scope · $count ${if(!query.isNullOrBlank())"Treffer" else "Einträge"}"
    }
    fun seekTarget(current:Long,direction:Int,repeat:Int,duration:Long):Long{
        val step=if(repeat>=6)30_000L else 10_000L
        val start=current.coerceAtLeast(0L)
        val next=if(direction<0)(start-step).coerceAtLeast(0L) else if(start>Long.MAX_VALUE-step)Long.MAX_VALUE else start+step
        return if(duration>0)next.coerceAtMost((duration-1000L).coerceAtLeast(0L)) else next
    }
    fun playbackTime(ms:Long):String{
        val seconds=ms.coerceAtLeast(0L)/1000L
        return if(seconds>=3600)String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)else String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
    }
    fun playbackProgress(position:Long,duration:Long):Int=if(duration<=0)0 else (position.coerceIn(0L,duration).toDouble()/duration*1000).toInt()
    fun delayMs(value:Int)=value.coerceIn(-5000,5000)
    fun delayUs(value:Int)=delayMs(value)*1000L
}
