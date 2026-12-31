package de.jogy.tv
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.util.concurrent.atomic.AtomicReference
class SetupServerTest {
 @Test fun secretPathAndImport() {
  val form=AtomicReference<Map<String,String>>()
  SetupServer { form.set(it); true }.use { server ->
   val a=URI(server.address); val base="http://127.0.0.1:${a.port}";
   val wrong=URL("$base/wrong").openConnection() as HttpURLConnection; assertEquals(404,wrong.responseCode);wrong.disconnect()
   assertTrue(URL(base+a.path).readText().contains("Xtream Codes"))
   val post=URL(base+a.path).openConnection() as HttpURLConnection;post.requestMethod="POST";post.doOutput=true;post.setRequestProperty("Content-Type","application/x-www-form-urlencoded");post.outputStream.use{it.write("kind=xtream&user=a%26b&pass=p%2Bq".toByteArray())};assertEquals(200,post.responseCode);post.inputStream.close();assertEquals("a&b",form.get()["user"]);assertEquals("p+q",form.get()["pass"]);post.disconnect()
  }
 }
}
