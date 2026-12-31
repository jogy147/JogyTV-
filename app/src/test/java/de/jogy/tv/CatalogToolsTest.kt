package de.jogy.tv
import org.junit.Assert.*
import org.junit.Test
class CatalogToolsTest {
    private fun ch(name:String, group:String, kind:MediaKind=MediaKind.LIVE)=Channel(name,"http://example.test/$name",group,kind=kind)
    @Test fun germanGroupsFirstWithoutFalsePositive(){
        val input=listOf(ch("A","US| News"),ch("B","DE| 24/7"),ch("C","DE: Regional"),ch("D","DENMARK"),ch("E","[DE] HD"),ch("F","Deutschland"),ch("G","🇩🇪 Filme"))
        assertEquals(listOf("B","C","E","F","G","A","D"),CatalogTools.prioritize(input,"DE").map{it.name})
        assertFalse(CatalogTools.preferred("DENMARK","DE"));assertTrue(CatalogTools.preferred("[DE] HD","DE"));assertTrue(CatalogTools.preferred("🇩🇪 HD","DE"));assertEquals(input,CatalogTools.prioritize(input,""))
        assertEquals(5,CatalogTools.groups(input,"DE").take(5).count{CatalogTools.preferred(it,"DE")})
        assertTrue(CatalogTools.preferred("AT| Regional","AT"));assertTrue(CatalogTools.preferred("Schweiz HD","CH"));assertTrue(CatalogTools.preferred("FR - Cinema","FR"))
    }
    @Test fun shortGroupLabelsDoNotChangeKeysOrHideDuplicates(){
        val raw=listOf("Alle Sender","DE| 24/7 PRIME VIDEO","DE| 24/7 MAGENTA SPORT","DE| Bundesliga","24/7 PLEX 4K","DE| 24/7","DE| 24/7 NEWS","AT| 24/7 NEWS","DE| 24/7 SPORT","SPORT")
        assertEquals(listOf("Alle Sender","PRIME VIDEO","MAGENTA SPORT","DE| Bundesliga","PLEX 4K","DE| 24/7","DE| 24/7 NEWS","AT| 24/7 NEWS","DE| 24/7 SPORT","SPORT"),CatalogTools.groupDisplayNames(raw))
        assertEquals("DE| 24/7 PRIME VIDEO",raw[1])
        assertEquals(listOf("KINO","DOKU","Comedy 24/7"),CatalogTools.groupDisplayNames(listOf("[DE] 24/7 KINO","DE: 24/7 - DOKU","Comedy 24/7")))
    }
    @Test fun searchesAllTitlesAcrossLargeCatalog(){
        val movies=(0 until 23945).map{ch("Film $it","US | Kino",MediaKind.MOVIE)}+ch("Die große Geschichte – Teil 2","DE | Kino",MediaKind.MOVIE)
        val series=(0 until 7256).map{ch("Serie $it","DE | Serien",MediaKind.SERIES)}+ch("Kommissar Müller","AT | Serien",MediaKind.SERIES)
        assertEquals("Die große Geschichte – Teil 2",CatalogTools.search(movies,"geschichte teil 2").single().name)
        assertEquals("Kommissar Müller",CatalogTools.search(series,"kommissar muller").single().name)
        assertTrue(CatalogTools.search(movies,"unbekannter titel").isEmpty());assertEquals(movies.size,CatalogTools.search(movies,"").size)
    }
    @Test fun navigationLabelsTrackSectionGroupAndSearch(){
        assertEquals("Filme › DE| KINO · 240 Einträge",CatalogTools.navigationLabel(MediaKind.MOVIE,"DE| KINO",null,240))
        assertEquals("Serien › ★ Favoriten · 3 Einträge",CatalogTools.navigationLabel(MediaKind.SERIES,"★ Favoriten",null,3))
        assertEquals("Live-TV › Alle Sender · 0 Einträge",CatalogTools.navigationLabel(MediaKind.LIVE,"",null,0))
        assertEquals("Filme › Suche: „Komödie“ · 5 Treffer",CatalogTools.navigationLabel(MediaKind.MOVIE,"DE| KINO","Komödie",5))
    }
    @Test fun seekingUsesMillisecondsAndClampsToPlayableRange(){
        assertEquals(70_000L,CatalogTools.seekTarget(60_000L,1,0,120_000L))
        assertEquals(50_000L,CatalogTools.seekTarget(60_000L,-1,0,120_000L))
        assertEquals(90_000L,CatalogTools.seekTarget(60_000L,1,6,120_000L))
        assertEquals(0L,CatalogTools.seekTarget(5_000L,-1,0,120_000L))
        assertEquals(119_000L,CatalogTools.seekTarget(117_000L,1,0,120_000L))
        assertEquals(70_000L,CatalogTools.seekTarget(60_000L,1,0,-1L))
    }
    @Test fun playbackTimeAndProgressUseRealDuration(){
        assertEquals("00:00",CatalogTools.playbackTime(-1))
        assertEquals("01:05",CatalogTools.playbackTime(65_000))
        assertEquals("1:01:01",CatalogTools.playbackTime(3_661_000))
        assertEquals(250,CatalogTools.playbackProgress(30_000,120_000))
        assertEquals(1000,CatalogTools.playbackProgress(130_000,120_000))
        assertEquals(0,CatalogTools.playbackProgress(123,0))
    }
    @Test fun syncUnitsAndBounds(){assertEquals(-200000L,CatalogTools.delayUs(-200));assertEquals(300000L,CatalogTools.delayUs(300));assertEquals(0L,CatalogTools.delayUs(0));assertEquals(5000000L,CatalogTools.delayUs(7000));assertEquals(-5000000L,CatalogTools.delayUs(-7000))}
}
