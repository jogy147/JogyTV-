package de.jogy.tv

/** Display-only normalization for structured series episodes. Stream URLs are unchanged. */
internal object EpisodeTitles {
    private val localePrefix=Regex("^\\s*\\|?[A-Z]{2,3}\\s*[-:|–—]\\s*",RegexOption.IGNORE_CASE)
    private val qualifier=Regex("\\s*\\((?:[A-Z]{2,3}|\\d{4})\\)\\s*$",RegexOption.IGNORE_CASE)
    private val separators=Regex("^[\\s·:|._–—-]+")
    private fun clean(value:String)=value.trim().replace(Regex("\\s+")," ")
    private fun stripSeparators(value:String)=value.replace(separators,"").trim()
    private fun codePattern(season:String,number:String):Regex? {
        val s=season.toIntOrNull()?:return null
        val e=number.toIntOrNull()?:return null
        return Regex("^(?:S0*${s}[ ._-]*E0*${e}|0*${s}x0*${e})(?![0-9])(?=\\s|[·:|._–—-]|$)",RegexOption.IGNORE_CASE)
    }
    fun label(series:String,season:String,number:String,vararg rawTitles:String):String {
        val code="S${season.padStart(2,'0')} E${number.padStart(2,'0')}"
        val marker=codePattern(season,number)
        val name=clean(series)
        val plain=name.replace(localePrefix,"")
        val prefix=localePrefix.find(name)?.value.orEmpty()
        val seriesNames=listOf(name,plain,name.replace(qualifier,""),plain.replace(qualifier,""))
            .filter{it.isNotBlank()}.distinct().sortedByDescending{it.length}
        fun removeMarker(value:String):String {
            val m=marker?.find(value)?:return value
            return stripSeparators(value.substring(m.range.last+1))
        }
        fun removeSeries(value:String):String {
            val candidate=seriesNames.firstOrNull { n ->
                if(!value.startsWith(n,ignoreCase=true)) false
                else {
                    val tail=value.substring(n.length)
                    val trimmed=tail.trimStart()
                    trimmed.isEmpty() || trimmed.first() in "·:|._–—-" || marker?.containsMatchIn(trimmed)==true
                }
            }?:return value
            return stripSeparators(value.substring(candidate.length))
        }
        for(raw in rawTitles) {
            var title=clean(raw)
            if(title.isEmpty())continue
            // Some providers use the full series name, then an episode code, then the actual title.
            // Remove only matching prefixes or matching season/episode numbers.
            repeat(3) {
                title=removeMarker(title)
                val stripped=removeSeries(title)
                if(stripped!=title)title=stripped
                else if(prefix.isNotEmpty()&&title.startsWith(prefix,ignoreCase=true)) {
                    val without=title.substring(prefix.length).trim()
                    val withoutSeries=removeSeries(without)
                    if(withoutSeries!=without || marker?.containsMatchIn(without)==true)title=withoutSeries
                }
            }
            if(title.isNotBlank())return "$code · $title"
        }
        return "$code · Kein Folgentitel verfügbar"
    }
}
