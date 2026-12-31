package de.jogy.tv

/** Small, display-only metadata; missing values are never invented. */
internal data class CardMetadata(val image:String="",val description:String="",val meta:String="")

internal object CardMetadataTools {
    fun line(yearOrDate:String,seconds:String="",duration:String="",minutes:String=""):String {
        val year=Regex("^(?:19|20)\\d{2}(?=$|[-/ .])").find(yearOrDate.trim())?.value.orEmpty()
        val sec=seconds.toLongOrNull()?.takeIf{it in 60..86400}
        val clock=duration.trim().split(':').map{it.toLongOrNull()}
        val clockSeconds=if(clock.size in 2..3&&clock.all{it!=null&&it in 0..999}&&clock.drop(1).all{it!!<60})clock.fold(0L){total,v->total*60+v!!}.takeIf{it in 60..86400}else null
        val runtime=(sec?:clockSeconds)?.let{(it+30)/60}?:minutes.toLongOrNull()?.takeIf{it in 1..1440}
        return listOfNotNull(year.takeIf{it.isNotBlank()},runtime?.let{"$it Min."}).joinToString("  ·  ")
    }
    fun merge(item:Channel,loaded:CardMetadata?):CardMetadata=CardMetadata(
        loaded?.image.orEmpty().ifBlank{item.image},
        loaded?.description.orEmpty().ifBlank{item.description},
        loaded?.meta.orEmpty().ifBlank{item.meta}
    )
}
