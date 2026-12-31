package de.jogy.tv
import org.junit.Assert.*
import org.junit.Test
class EpgTest{
    @Test fun xmltvFiltersChannelAndReadsTimeZone(){
        val xml="""<tv><programme channel="a" start="20261231120000 +0100" stop="20261231130000 +0100"><title>Mittag</title><desc>Beschreibung</desc></programme><programme channel="b" start="20261231120000 +0100" stop="20261231130000 +0100"><title>Anderer Sender</title></programme><programme channel="a" start="20261231130000 +0100" stop="20261231140000 +0100"><title>Danach</title></programme></tv>"""
        val now=Epg.xmlTime("20261231123000 +0100")!!
        val items=Epg.parseXml(xml.byteInputStream(),"a",now)
        assertEquals(2,items.size);assertEquals("Mittag",Epg.current(items,now)?.title);assertEquals("Danach",Epg.next(items,now)?.title);assertEquals(500,Epg.progress(items[0],now));assertEquals("Beschreibung",items[0].description)
        val page=Epg.parseXmlPage(xml.byteInputStream(),setOf("a","b","missing"),now)
        assertEquals(2,page["a"]!!.size);assertEquals("Anderer Sender",page["b"]!!.single().title);assertTrue(page["missing"]!!.isEmpty())
    }
    @Test fun detectsM3uEpgAndEpisodeImage(){
        val raw="""#EXTM3U x-tvg-url="https://example.test/guide.xml.gz"
#EXTINF:-1 tvg-id="a" tvg-logo="https://example.test/episode.jpg" tvg-type="series",Folge 1
https://example.test/series/user/password/10.mp4"""
        val p=Playlist.parseDetailed(raw.reader());assertEquals("https://example.test/guide.xml.gz",p.epgUrl);assertEquals("a",p.channels.single().epgId);assertEquals("https://example.test/episode.jpg",p.channels.single().image)
    }
    @Test fun epgDecodesTextAndSeconds(){assertEquals("Test Sendung",Epg.decode("VGVzdCBTZW5kdW5n"));assertEquals("Live TV",Epg.decode("Live TV"));assertEquals(1798711200000L,Epg.timestamp("1798711200"));assertNull(Epg.timestamp("unbekannt"))}
}
