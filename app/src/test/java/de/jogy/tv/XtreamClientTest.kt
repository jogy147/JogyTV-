package de.jogy.tv

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder

class XtreamClientTest {
    @Test fun decodeCredentials(){val a=XtreamAccount.fromLink("https://example.test:8080/portal/get.php?username=a%26b&password=p%2Bq&output=m3u8")!!;assertEquals("https://example.test:8080/portal",a.base);assertEquals("a&b",a.user);assertEquals("p+q",a.password);assertTrue(a.api().contains("username=a%26b&password=p%2Bq"));assertTrue(a.stream("live","2",a.output).endsWith("/live/a%26b/p%2Bq/2.m3u8"));assertNull(XtreamAccount.fromLink("https://example.test/list.m3u"))}
    @Test fun authenticatedCatalogAndEpisodes(){
      val server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
      server.createContext("/get.php"){x->x.sendResponseHeaders(884,-1);x.close()}
      var infoCalls=0
      server.createContext("/player_api.php"){x->
        val q=x.requestURI.rawQuery.orEmpty().split('&').map{it.split('=',limit=2)}.associate{it[0] to URLDecoder.decode(it.getOrElse(1){""},"UTF-8")}
        val json=if(q["username"]!="test"||q["password"]!="secret") """{"user_info":{"auth":0,"status":"Disabled"}}""" else when(q["action"]){
          "get_live_categories"->"""[{"category_id":"1","category_name":"TV"}]"""
          "get_vod_categories"->"""[{"category_id":"2","category_name":"Kino"}]"""
          "get_series_categories"->"""[{"category_id":"3","category_name":"Serien"}]"""
          "get_live_streams"->"""[{"stream_id":11,"name":"TV 1","category_id":1,"epg_channel_id":"tv1"}]"""
          "get_vod_streams"->"""[{"stream_id":22,"name":"Film 1","category_id":"2","container_extension":"mkv"}]"""
          "get_series"->"""[{"series_id":33,"name":"Serie 1","category_id":"3","cover":"https://example.test/series.jpg","plot":"Serienbeschreibung","releaseDate":"2019-01-02"}]"""
          "get_vod_info"->{assertEquals("22",q["vod_id"]);"""{"info":{"movie_image":"https://example.test/film.jpg","plot":"Filmbeschreibung","releasedate":"2020-03-04","duration_secs":5400}}"""}
          "get_short_epg"->"""{"epg_listings":[{"title":"VGVzdCBTZW5kdW5n","description":"RGVtbw==","start_timestamp":"1798711200","stop_timestamp":"1798714800"}]}"""
          "get_series_info"->{infoCalls++;assertEquals("33",q["series_id"]);"""{"episodes":{"2":[{"id":"44","episode_num":1,"title":"Serie 1 - S02E01 - Start","container_extension":"mp4","info":{"movie_image":"https://example.test/episode.jpg","plot":"Folgenbeschreibung","duration_secs":2640,"releasedate":"2022-01-01","intro_start":15,"intro_end":75}}]}}"""}
          else->"""{"user_info":{"auth":1,"status":"Active","allowed_output_formats":["ts"]}}"""
        }
        val bytes=json.toByteArray();x.sendResponseHeaders(200,bytes.size.toLong());x.responseBody.use{it.write(bytes)}
      };server.start();val file=File.createTempFile("jogytv-api", ".m3u")
      try{val url="http://127.0.0.1:${server.address.port}/get.php?username=test&password=secret&type=m3u_plus&output=ts";try{PlaylistLoader.fetch(url,file);fail("884 expected")}catch(e:PlaylistFailure){assertEquals(884,e.httpCode)}
        val a=XtreamAccount.fromLink(url)!!;val stages=mutableListOf<String>();val rows=XtreamClient.catalog(a){stages.add(it)}.channels;assertEquals(listOf("Xtream: Anmeldung…","Xtream: Live-TV laden…","Xtream: Filme laden…","Xtream: Serien laden…"),stages);assertEquals(3,rows.size);assertEquals(listOf(MediaKind.LIVE,MediaKind.MOVIE,MediaKind.SERIES),rows.map{it.kind});assertTrue(rows[1].url.endsWith("/movie/test/secret/22.mkv"));assertEquals("33",rows[2].seriesId);assertEquals(0,infoCalls);assertEquals("Serienbeschreibung",rows[2].description);assertEquals("2019",rows[2].meta);val movie=XtreamClient.movieInfo(a,rows[1]);assertEquals("Filmbeschreibung",movie.description);assertEquals("2020  ·  90 Min.",movie.meta);assertEquals("https://example.test/film.jpg",movie.image)
        XtreamClient.writeCache(file,rows);assertEquals(rows,PlaylistLoader.read(file,url).channels)
        val eps=XtreamClient.episodes(a,rows[2]);assertEquals(1,infoCalls);assertEquals("S02 E01 · Start",eps[0].name);assertTrue(eps[0].url.endsWith("/series/test/secret/44.mp4"));assertEquals("https://example.test/episode.jpg",eps[0].image);assertEquals("Folgenbeschreibung",eps[0].description);assertEquals("2022  ·  44 Min.",eps[0].meta);assertEquals(2,eps[0].episodeSeason);assertEquals(1,eps[0].episodeNumber);assertEquals(15_000L,eps[0].introStartMs);assertEquals(75_000L,eps[0].introEndMs);val epg=XtreamClient.epg(a,rows[0]);assertEquals("Test Sendung",epg.single().title);assertEquals(1798711200000L,epg.single().start)
        try{XtreamClient.catalog(a.copy(password="wrong"));fail("Auth should fail")}catch(e:PlaylistFailure){assertTrue(e.safeMessage.contains("nicht aktiv"))}
      }finally{server.stop(0);file.delete()}
    }
}
