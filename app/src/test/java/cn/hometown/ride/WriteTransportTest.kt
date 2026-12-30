package cn.hometown.ride
import cn.hometown.ride.data.mutationClient
import okhttp3.*
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
class WriteTransportTest {
 private fun consume(s:Socket) {
  val input=s.getInputStream()
  fun line():String {val out=java.io.ByteArrayOutputStream();while(true){val b=input.read();if(b<0 || b==10)break;if(b!=13)out.write(b)};return out.toString("UTF-8")}
  line();var length=0
  while(true){val h=line();if(h.isEmpty())break;if(h.startsWith("Content-Length:",true))length=h.substringAfter(':').trim().toInt()}
  repeat(length){check(input.read()>=0)}
 }
 @Test fun fallsBackBeforeSendingBody() {
  ServerSocket(0,50,InetAddress.getByName("127.0.0.1")).use {server->
   val count=AtomicInteger();val executor=Executors.newSingleThreadExecutor()
   try {
    val served=executor.submit {server.accept().use {s->consume(s);count.incrementAndGet();s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".toByteArray())}}
    val read=OkHttpClient.Builder().dns(object:Dns {override fun lookup(hostname:String)=listOf(InetAddress.getByName("127.0.0.2"),InetAddress.getByName("127.0.0.1"))}).connectTimeout(1,TimeUnit.SECONDS).build()
    mutationClient(read).newCall(Request.Builder().url("http://test.invalid:${server.localPort}/send").post("hello".toRequestBody()).build()).execute().use {assertEquals(200,it.code)}
    served.get(3,TimeUnit.SECONDS);assertEquals(1,count.get())
   } finally {executor.shutdownNow()}
  }
 }
 @Test fun doesNotReplayAfterBodyWasReceived() {
  ServerSocket(0,50,InetAddress.getByName("127.0.0.1")).use {server->
   server.soTimeout=1200;val count=AtomicInteger();val executor=Executors.newSingleThreadExecutor()
   try {
    val served=executor.submit {server.accept().use {consume(it);count.incrementAndGet()};try{server.accept().use {count.incrementAndGet()}}catch(_:SocketTimeoutException){}}
    val reader=OkHttpClient.Builder().readTimeout(2,TimeUnit.SECONDS).build()
    try {mutationClient(reader).newCall(Request.Builder().url("http://127.0.0.1:${server.localPort}/send").post("hello".toRequestBody()).build()).execute().close();fail("Response was deliberately lost")}catch(_:java.io.IOException){}
    served.get(3,TimeUnit.SECONDS);assertEquals(1,count.get())
   } finally {executor.shutdownNow()}
  }
 }
}
