package de.jogy.tv

import org.junit.Assert.*
import org.junit.Test

class EpisodePlaybackTest {
    private fun episode(season:Int,number:Int,id:String="${season}x${number}")=Channel("Folge $number","https://example.test/$id.mp4","Staffel $season",kind=MediaKind.SERIES,episodeSeason=season,episodeNumber=number)
    @Test fun nextIsOrderedAcrossSeasonsAndDuplicates(){
        val first=episode(1,1);val second=episode(1,2);val duplicate=episode(1,2,"alt")
        val third=episode(2,1);val all=listOf(third,second,first,duplicate)
        assertEquals(second,EpisodePlayback.next(all,first))
        assertEquals(third,EpisodePlayback.next(all,second))
        assertNull(EpisodePlayback.next(all,third))
        assertNull(EpisodePlayback.next(all,episode(3,1)))
        assertNull(EpisodePlayback.next(all,episode(-1,-1)))
    }
    @Test fun usesOnlyValidExplicitIntroMarks(){
        assertEquals(90_000L,EpisodePlayback.timeValue("00:01:30"))
        assertEquals(90_000L,EpisodePlayback.timeValue("90"))
        assertEquals(90_000L,EpisodePlayback.timeValue("90000",true))
        assertNull(EpisodePlayback.timeValue("1:99"))
        assertNull(EpisodePlayback.range(90_000L,30_000L))
        val e=episode(1,1).copy(introStartMs=30_000,introEndMs=90_000)
        assertNull(EpisodePlayback.introTarget(e,10_000,1_200_000,60))
        assertEquals(90_000L,EpisodePlayback.introTarget(e,35_000,1_200_000,60))
        assertNull(EpisodePlayback.introTarget(e,91_000,1_200_000,60))
    }
    @Test fun fallbackIsManualBoundedAndNotForMovies(){
        val e=episode(1,1)
        assertEquals(80_000L,EpisodePlayback.introTarget(e,20_000,1_200_000,60))
        assertNull(EpisodePlayback.introTarget(e,20_000,1_200_000,0))
        assertNull(EpisodePlayback.introTarget(e,300_000,1_200_000,60))
        assertNull(EpisodePlayback.introTarget(e.copy(kind=MediaKind.MOVIE),20_000,1_200_000,60))
        assertNull(EpisodePlayback.introTarget(e,20_000,0,60))
        assertNull(EpisodePlayback.introTarget(e,20_000,30_000,60))
    }
    @Test fun countdownAndNormalEnd(){
        assertEquals(10L,EpisodePlayback.secondsRemaining(10_000,0))
        assertEquals(1L,EpisodePlayback.secondsRemaining(10_000,9_999))
        assertEquals(0L,EpisodePlayback.secondsRemaining(10_000,10_001))
        assertTrue(EpisodePlayback.completedNormally(1_195_000,1_200_000))
        assertFalse(EpisodePlayback.completedNormally(800_000,1_200_000))
        assertFalse(EpisodePlayback.completedNormally(800_000,0))
        assertEquals(10,EpisodePlayback.countdownSetting(-1))
        assertEquals(60,EpisodePlayback.skipSetting(17))
    }
}
