package de.jogy.tv
import org.junit.Assert.*
import org.junit.Test
class PlaylistTest {
 @Test fun m3u(){ val rows=Playlist.parse("""#EXTM3U
#EXTINF:-1 tvg-id="abc" group-title="News, Germany",News HD
https://example.org/live.m3u8
#EXTINF:-1,Other
#EXTGRP:Radio
https://example.org/radio
""".reader()); assertEquals(2,rows.size);assertEquals("News, Germany",rows[0].group);assertEquals("News HD",rows[0].name);assertEquals("abc",rows[0].epgId);assertEquals("Radio",rows[1].group) }
 @Test fun xtream(){assertEquals("https://example.org:8080/get.php?username=a%26b&password=p%2Bq&type=m3u_plus&output=ts",Playlist.xtream("https://example.org:8080/","a&b","p+q"))}
 @Test fun rejected(){assertFalse(Playlist.validStream("file:///etc/passwd"));assertTrue(Playlist.parse("#EXTM3U\ninvalid".reader()).isEmpty())}
 @Test(expected=IllegalArgumentException::class) fun invalidServer(){Playlist.httpUrl("ftp://example.org")}
}
