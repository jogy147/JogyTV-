package de.jogy.tv

import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader

class CardMetadataTest {
    @Test fun formatsOnlyProvidedYearAndDuration(){
        assertEquals("2021  ·  44 Min.",CardMetadataTools.line("2021-08-03","2640"))
        assertEquals("105 Min.",CardMetadataTools.line("","", "01:45:00"))
        assertEquals("2025",CardMetadataTools.line("2025"))
        assertEquals("45 Min.",CardMetadataTools.line("","","","45"))
        assertEquals("",CardMetadataTools.line("unknown","-1","bad"))
        assertEquals("",CardMetadataTools.line("","", "01:90:00"))
    }
    @Test fun enrichesWithoutLosingCatalogArt(){
        val movie=Channel("Film","https://example.test/movie/a/b/1.mp4","Kino",kind=MediaKind.MOVIE,image="https://example.test/art.jpg",description="Katalog")
        assertEquals(CardMetadata(movie.image,"Neu","2020"),CardMetadataTools.merge(movie,CardMetadata(description="Neu",meta="2020")))
        assertEquals(CardMetadata(movie.image,"Katalog",""),CardMetadataTools.merge(movie,CardMetadata()))
    }
    @Test fun m3uMetadataIsOptionalAndDoesNotLeakAcrossEntries(){
        val text="""#EXTM3U
#EXTINF:-1 tvg-type="movie" tvg-logo="https://example.test/poster.jpg" jogy-description="Ein Abenteuer" jogy-meta="2024 · 90 Min.",Film
https://example.test/movie/a/b/1.mp4
#EXTINF:-1,Film 2
https://example.test/movie/a/b/2.mp4"""
        val rows=Playlist.parse(StringReader(text))
        assertEquals("Ein Abenteuer",rows[0].description)
        assertEquals("2024 · 90 Min.",rows[0].meta)
        assertEquals("",rows[1].description);assertEquals("",rows[1].meta)
    }
}
