package de.jogy.tv

import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import kotlin.concurrent.thread

/** Minimal loopback-only HTTP fixture, using Java APIs available to Android unit-test compilation. */
internal class TestHttpServer private constructor(socketAddress:InetSocketAddress){
    private val listener=ServerSocket().apply{bind(socketAddress)}
    val address:InetSocketAddress get()=listener.localSocketAddress as InetSocketAddress
    private val routes=LinkedHashMap<String,(Exchange)->Unit>()
    fun createContext(path:String,handler:(Exchange)->Unit){routes[path]=handler}
    fun start(){thread(isDaemon=true,name="test-http"){while(!listener.isClosed){try{
        listener.accept().use{socket->
            socket.soTimeout=5000
            val input=socket.getInputStream().bufferedReader(Charsets.US_ASCII)
            val line=input.readLine()?:return@use
            val uri=URI(line.split(" ")[1])
            while(true){if(input.readLine().isNullOrEmpty())break}
            val exchange=Exchange(uri,socket)
            try{routes[uri.path]?.invoke(exchange)?:exchange.sendResponseHeaders(404,-1)}catch(_:Throwable){exchange.sendResponseHeaders(500,-1)}
            exchange.finish()
        }
    }catch(_:Exception){if(listener.isClosed)break}}}}
    fun stop(@Suppress("UNUSED_PARAMETER")delay:Int){listener.close()}
    class Headers{
        internal val values=linkedMapOf<String,String>()
        fun add(name:String,value:String){values[name]=value}
    }
    class Exchange(val requestURI:URI,private val socket:Socket){
        val responseHeaders=Headers()
        val responseBody=ByteArrayOutputStream()
        private var code=200
        fun sendResponseHeaders(status:Int,@Suppress("UNUSED_PARAMETER")length:Long){code=status}
        fun close(){} // actual close happens after handler returns
        fun finish(){
            val bytes=responseBody.toByteArray()
            val out=socket.getOutputStream()
            val header=buildString{
                append("HTTP/1.1 $code Test\r\n")
                for((key,value) in responseHeaders.values)append("$key: $value\r\n")
                append("Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
            }
            out.write(header.toByteArray(Charsets.US_ASCII));out.write(bytes);out.flush()
        }
    }
    companion object{fun create(address:InetSocketAddress,@Suppress("UNUSED_PARAMETER")backlog:Int)=TestHttpServer(address)}
}
