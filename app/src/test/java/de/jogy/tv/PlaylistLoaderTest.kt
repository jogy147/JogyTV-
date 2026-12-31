package de.jogy.tv

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.util.zip.GZIPOutputStream

class PlaylistLoaderTest {
    private val sample = """#EXTM3U
#EXTINF:-1 group-title="DE | Filme",Live Filmkanal
http://example.test/live/user/pass/1.ts
#EXTINF:-1 group-title='DE Filme',Film, Teil 1
http://example.test/movie/user/pass/2.mp4
#EXTINF:-1 group-title="DE Serien",Demo S01E01
http://example.test/series/user/pass/3.mkv
#EXTINF:-1 tvg-type="series" group-title="Andere",Demo S01E02
http://example.test/episode two.mp4
#EXTINF:-1,Relativer Sender
stream.m3u8
"""
    @Test fun categoriesAndRelativeUrl(){
        val parsed=Playlist.parseDetailed(sample.reader(),"https://example.test/playlist/get.php")
        assertEquals(5,parsed.channels.size)
        assertEquals(listOf(MediaKind.LIVE,MediaKind.MOVIE,MediaKind.SERIES,MediaKind.SERIES,MediaKind.LIVE),parsed.channels.map{it.kind})
        assertEquals("Film, Teil 1",parsed.channels[1].name)
        assertEquals("DE Filme",parsed.channels[1].group)
        assertEquals("http://example.test/episode%20two.mp4",parsed.channels[3].url)
        assertEquals("https://example.test/playlist/stream.m3u8",parsed.channels[4].url)
    }
    @Test fun gzipRedirectAndSavedCache(){
        val server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
        server.createContext("/start") { x -> x.responseHeaders.add("Location","/list"); x.sendResponseHeaders(302,-1); x.close() }
        val payload=ByteArrayOutputStream().also{ GZIPOutputStream(it).use{gz->gz.write(sample.toByteArray())} }.toByteArray()
        server.createContext("/list") { x -> x.responseHeaders.add("Content-Encoding","gzip");x.sendResponseHeaders(200,payload.size.toLong());x.responseBody.use{it.write(payload)} }
        server.start(); val file=File.createTempFile("jogytv", ".m3u")
        try { val parsed=PlaylistLoader.fetch("http://127.0.0.1:${server.address.port}/start",file);assertEquals(5,parsed.channels.size);assertTrue(parsed.base!!.endsWith("/list"));assertEquals(parsed.channels,PlaylistLoader.read(file,parsed.base).channels) }
        finally { server.stop(0);file.delete() }
    }
    @Test fun progressReportsReceivedBytesThenParsing(){
        val payload=sample.toByteArray()
        val server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
        server.createContext("/list"){x->x.sendResponseHeaders(200,payload.size.toLong());x.responseBody.use{it.write(payload)}}
        server.start();val file=File.createTempFile("jogytv", ".m3u")
        try{
            val events=mutableListOf<String>()
            val parsed=PlaylistLoader.fetch("http://127.0.0.1:${server.address.port}/list",file,onParsing={events.add("parse")}){events.add("bytes:$it")}
            assertEquals(5,parsed.channels.size);assertEquals(listOf("bytes:${payload.size}","parse"),events)
        }finally{server.stop(0);file.delete()}
    }
    @Test fun reportsHttp403AndHtml(){
        val server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
        server.createContext("/denied") { x->x.sendResponseHeaders(403,-1);x.close() }
        server.createContext("/html") { x->val b="<html>login</html>".toByteArray();x.sendResponseHeaders(200,b.size.toLong());x.responseBody.use{it.write(b)} }
        server.start();val file=File.createTempFile("jogytv", ".m3u")
        try { for((path,message) in listOf("denied" to "HTTP 403", "html" to "HTML oder JSON")){try{PlaylistLoader.fetch("http://127.0.0.1:${server.address.port}/$path",file);fail("Import should fail")}catch(e:PlaylistFailure){assertTrue(e.safeMessage.contains(message))}} }
        finally{server.stop(0);file.delete()}
    }
    @Test fun bomUtf16(){val f=File.createTempFile("jogytv", ".m3u");try{f.writeBytes(byteArrayOf(0xff.toByte(),0xfe.toByte())+sample.toByteArray(Charsets.UTF_16LE));assertEquals(5,PlaylistLoader.read(f,"https://example.test/list").channels.size)}finally{f.delete()}}
}
