package de.jogy.tv

internal data class IntroRange(val start:Long,val end:Long)

/** Pure playback decisions. Intro values are milliseconds internally. */
internal object EpisodePlayback {
    val countdownChoices=listOf(5,10,20,30)
    val skipChoices=listOf(0,30,45,60,90,120)
    fun countdownSetting(value:Int)=value.takeIf{it in countdownChoices}?:10
    fun skipSetting(value:Int)=value.takeIf{it in skipChoices}?:60

    fun timeValue(value:String, milliseconds:Boolean=false):Long? {
        val raw=value.trim()
        if(raw.isBlank())return null
        val parts=raw.split(':')
        val result=if(parts.size==1){
            val n=raw.toDoubleOrNull()?.takeIf{it.isFinite()&&it>=0}?:return null
            (if(milliseconds)n else n*1000).takeIf{it<=900_000}?.toLong()
        }else if(!milliseconds&&parts.size in 2..3){
            val nums=parts.map{it.toLongOrNull()?:return null}
            if(nums.any{it<0||it>999}||nums.drop(1).any{it>=60})return null
            nums.fold(0L){total,x->total*60+x}.times(1000).takeIf{it<=900_000}
        }else null
        return result
    }
    fun range(start:Long?,end:Long?):IntroRange? {
        if(start==null||end==null||start !in 0L..600_000L||end>900_000L||end-start !in 1000L..300_000L)return null
        return IntroRange(start,end)
    }
    fun introTarget(ch:Channel,position:Long,duration:Long,manualSeconds:Int):Long? {
        if(ch.kind!=MediaKind.SERIES||ch.seriesId.isNotBlank()||position<1000||duration<=0)return null
        val range=range(ch.introStartMs.takeIf{it>=0},ch.introEndMs.takeIf{it>=0})?.takeIf{it.end<duration-1000}
        if(range!=null)return range.end.takeIf{position in range.start until range.end}
        val seconds=skipSetting(manualSeconds)
        if(seconds==0||position>240_000L||duration-position<15_000L)return null
        val target=(position+seconds*1000L).coerceAtMost(duration-10_000L)
        return target.takeIf{it-position>=5000}
    }
    fun usesIntroMark(ch:Channel,duration:Long)=range(ch.introStartMs.takeIf{it>=0},ch.introEndMs.takeIf{it>=0})?.let{it.end<duration-1000}==true
    fun next(items:List<Channel>,current:Channel):Channel? {
        if(current.kind!=MediaKind.SERIES||current.seriesId.isNotBlank()||current.episodeSeason<0||current.episodeNumber<0||items.none{it.url==current.url})return null
        return items.asSequence().filter{it.kind==MediaKind.SERIES&&it.seriesId.isBlank()&&it.url!=current.url&&it.episodeSeason>=0&&it.episodeNumber>=0&&
            (it.episodeSeason>current.episodeSeason||(it.episodeSeason==current.episodeSeason&&it.episodeNumber>current.episodeNumber))}
            .minWithOrNull(compareBy<Channel>{it.episodeSeason}.thenBy{it.episodeNumber})
    }
    fun completedNormally(lastPosition:Long,duration:Long)=duration>0&&lastPosition>0&&lastPosition>= (duration-8000L).coerceAtLeast(1L)
    fun secondsRemaining(deadline:Long,now:Long)=((deadline-now).coerceAtLeast(0L)+999L)/1000L
}
