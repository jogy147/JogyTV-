package de.jogy.tv

import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

internal data class Programme(val title:String,val start:Long,val end:Long,val description:String="")
internal object Epg {
    fun timestamp(value:String):Long? {
        val n=value.toLongOrNull()?:return null
        return if(n in 1..9_999_999_999L)n*1000L else n.takeIf{it in 10_000_000_000L..99_999_999_999_999L}
    }
    fun date(value:String,pattern:String,zone:TimeZone=TimeZone.getDefault()):Long?=try{
        SimpleDateFormat(pattern,Locale.ROOT).apply{isLenient=false;timeZone=zone}.parse(value)?.time
    }catch(_:Exception){null}
    fun xmlTime(value:String):Long? {
        val s=value.trim();if(s.length<14)return null
        return if(s.length>=20)date(s.take(20),"yyyyMMddHHmmss Z") else date(s.take(14),"yyyyMMddHHmmss",TimeZone.getTimeZone("UTC"))
    }
    // Xtream commonly Base64-encodes programme text; leave ordinary provider text untouched.
    fun decode(value:String):String {
        val v=value.trim();if(v.isEmpty()||v.length%4!=0||!v.matches(Regex("[A-Za-z0-9+/]+={0,2}")))return value
        val alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out=ByteArrayOutputStream();var bits=0;var acc=0
        for(c in v){if(c=='=')break;val x=alphabet.indexOf(c);if(x<0)return value;acc=(acc shl 6) or x;bits+=6;if(bits>=8){bits-=8;out.write((acc shr bits) and 255)}}
        val decoded=out.toByteArray().toString(Charsets.UTF_8)
        return if(decoded.isNotBlank()&&decoded.none{it=='\uFFFD'||(it.isISOControl()&&it!='\n'&&it!='\r'&&it!='\t')})decoded else value
    }
    fun current(items:List<Programme>,now:Long)=items.firstOrNull{now>=it.start&&now<it.end}
    fun next(items:List<Programme>,now:Long)=items.filter{it.start>now}.minByOrNull{it.start}
    fun time(ms:Long)=SimpleDateFormat("HH:mm",Locale.GERMANY).format(Date(ms))
    fun range(p:Programme)="${time(p.start)}–${time(p.end)}"
    fun progress(p:Programme,now:Long)=if(p.end<=p.start)0 else (((now-p.start).toDouble()/(p.end-p.start))*1000).toInt().coerceIn(0,1000)
    fun parseXml(input:InputStream,channelId:String,now:Long=System.currentTimeMillis()):List<Programme> =
        parseXmlPage(input,setOf(channelId),now)[channelId].orEmpty()
    fun parseXmlPage(input:InputStream,channelIds:Set<String>,now:Long=System.currentTimeMillis()):Map<String,List<Programme>> {
        val result=channelIds.associateWith{ArrayList<Programme>()}
        val factory=SAXParserFactory.newInstance().apply{isNamespaceAware=false;isValidating=false}
        val reader=factory.newSAXParser().xmlReader
        for(feature in listOf("http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"))try{reader.setFeature(feature,false)}catch(_:Exception){}
        reader.entityResolver=org.xml.sax.EntityResolver{_,_->InputSource(StringReader(""))}
        reader.contentHandler=object:DefaultHandler(){
            var wanted=false;var channel="";var start=0L;var end=0L;var title="";var desc="";var field="";val buffer=StringBuilder()
            override fun startElement(uri:String?,local:String?,q:String?,a:Attributes){
                when(q){
                    "programme"->{channel=a.getValue("channel").orEmpty();wanted=channel in channelIds;if(wanted){start=xmlTime(a.getValue("start").orEmpty())?:0;end=xmlTime(a.getValue("stop").orEmpty())?:0;wanted=end>now-3600000&&start<now+48*3600000&&end>start};title="";desc=""}
                    "title","desc"->if(wanted){field=q.orEmpty();buffer.setLength(0)}
                }
            }
            override fun characters(ch:CharArray,start:Int,length:Int){if(wanted&&field.isNotEmpty()&&buffer.length<4000)buffer.append(ch,start,minOf(length,4000-buffer.length))}
            override fun endElement(uri:String?,local:String?,q:String?){
                if(wanted&&q==field){if(q=="title"&&title.isBlank())title=buffer.toString().trim();if(q=="desc"&&desc.isBlank())desc=buffer.toString().trim();field=""}
                if(q=="programme"){if(wanted&&title.isNotBlank()){val items=result[channel];if(items!=null&&items.size<1000)items.add(Programme(title,start,end,desc))};wanted=false;field=""}
            }
        }
        reader.parse(InputSource(input));return result.mapValues{(_,list)->list.sortedBy{it.start}}
    }
    // Download once to disk; XML is streamed for the selected channel, not kept in RAM.
    fun download(url:String,file:File,maxBytes:Long=96L*1024*1024,short:Boolean=false){
        var target=URL(Playlist.httpUrl(url))
        repeat(5){
            val conn=target.openConnection() as HttpURLConnection
            conn.connectTimeout=if(short)4000 else 10000;conn.readTimeout=if(short)6000 else 20000;conn.instanceFollowRedirects=false;conn.setRequestProperty("Accept-Encoding","gzip")
            try{
                val code=conn.responseCode
                if(code in listOf(301,302,303,307,308)){val next=URL(target,conn.getHeaderField("Location")?:throw IOException("Weiterleitung"));Playlist.httpUrl(next.toExternalForm());if(target.protocol=="https"&&next.protocol!="https")throw IOException("Unsichere Weiterleitung");target=next;return@repeat}
                if(code !in 200..299)throw IOException("HTTP $code")
                PushbackInputStream(BufferedInputStream(conn.inputStream),2).use{raw->
                    val a=raw.read();val b=raw.read();if(b>=0)raw.unread(b);if(a>=0)raw.unread(a)
                    val input=if(a==31&&b==139)GZIPInputStream(raw)else raw
                    input.use{stream->file.outputStream().buffered().use{out->val buf=ByteArray(32768);var total=0L;while(true){val n=stream.read(buf);if(n<0)break;total+=n;if(total>maxBytes)throw IOException("Datei zu groß");out.write(buf,0,n)}}}
                };return
            }finally{conn.disconnect()}
        }
        throw IOException("Zu viele Weiterleitungen")
    }
}
