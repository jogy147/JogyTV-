package de.jogy.tv

import org.junit.Assert.*
import org.junit.Test

class EpisodeTitlesTest {
    @Test fun removesRepeatedSeriesAndEpisodeCode() {
        val series="DE - Beispielserie (US)"
        for(raw in listOf(
            "DE - Beispielserie (US) - S02 E02 - Der Besuch",
            "DE - Beispielserie - S02E02 - Der Besuch",
            "Beispielserie 2x02: Der Besuch",
            "S02 E02 · DE - Beispielserie (US) · Der Besuch",
            "Der Besuch"
        )) assertEquals(raw,"S02 E02 · Der Besuch",EpisodeTitles.label(series,"2","2",raw))
    }
    @Test fun fallsBackToInfoTitleWhenProviderHasNoTitle() {
        assertEquals("S02 E02 · Der Besuch",EpisodeTitles.label("DE - Beispielserie","2","2","DE - Beispielserie S02E02","","Der Besuch"))
        assertEquals("S02 E02 · Kein Folgentitel verfügbar",EpisodeTitles.label("DE - Beispielserie","2","2","DE - Beispielserie S02E02"))
        assertEquals("S02 E02 · Kein Folgentitel verfügbar",EpisodeTitles.label("DE - Beispielserie","2","2",""))
    }
    @Test fun preservesRealTitlesAndDifferentNumbers() {
        assertEquals("S02 E02 · Beispielserie im Urlaub",EpisodeTitles.label("Beispielserie","2","2","Beispielserie im Urlaub"))
        assertEquals("S02 E02 · S02E20 – Rückblick",EpisodeTitles.label("Beispielserie","2","2","S02E20 – Rückblick"))
        assertEquals("S02 E02 · Der Besuch – Teil 2",EpisodeTitles.label("Beispielserie","2","2","Der Besuch – Teil 2"))
    }
}
