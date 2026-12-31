package de.jogy.tv

import org.junit.Test
import org.junit.Assert.*

class WatchHistoryTest {
    private val film=Channel("Film","https://example.invalid/movie/user/secret/1.mp4","DE",kind=MediaKind.MOVIE)
    private val series=Channel("Serie","https://example.invalid/series/user/secret/9","DE",kind=MediaKind.SERIES,seriesId="9")
    private val episode=Channel("Folge 1","https://example.invalid/series/user/secret/10.mp4","Staffel 1",kind=MediaKind.SERIES)
    @Test fun resumeSurvivesReloadWithoutCredentials(){
        val h=WatchHistory();assertTrue(h.save(film,null,25000,100000,now=1))
        assertFalse(h.json().contains("secret"));assertFalse(h.json().contains("https://"))
        val loaded=WatchHistory(h.json());assertEquals(25000L,loaded.entry(film)!!.position)
        assertTrue(loaded.canResume(loaded.entry(film)!!))
    }
    @Test fun seriesParentAndCompleted(){
        val h=WatchHistory();h.save(episode,series,25000,100000,now=1)
        assertEquals(episode.name,h.best(series,true)!!.label)
        h.save(episode,series,100000,100000,true,now=2)
        assertTrue(h.entry(episode)!!.completed);assertNull(h.best(series,true))
        assertEquals(listOf(series),h.ranked(listOf(series),false))
    }
    @Test fun ignoreUnstartedAndRankRecent(){
        val h=WatchHistory();assertFalse(h.save(film,null,0,100000))
        h.save(film,null,15000,100000,now=1);val second=film.copy(url="https://example.invalid/other")
        h.save(second,null,20000,100000,now=2)
        assertEquals(listOf(second,film),h.ranked(listOf(film,second),true))
    }
    @Test fun malformedHistoryIsEmpty(){assertNull(WatchHistory("invalid").entry(film))}
}
