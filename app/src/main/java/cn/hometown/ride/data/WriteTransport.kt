package cn.hometown.ride.data

import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink

/** Recover connection establishment and stale pooled sockets, never replay a sent body. */
internal fun mutationClient(reader:OkHttpClient):OkHttpClient = reader.newBuilder()
    .retryOnConnectionFailure(true)
    .addInterceptor {chain ->
        val request=chain.request()
        val body=request.body
        val protected=if(body==null || body.isOneShot())request else request.newBuilder()
            .method(request.method,SingleSendBody(body)).build()
        chain.proceed(protected)
    }.build()

private class SingleSendBody(private val body:RequestBody):RequestBody() {
    override fun contentType()=body.contentType()
    override fun contentLength()=body.contentLength()
    override fun isOneShot()=true
    override fun writeTo(sink:BufferedSink)=body.writeTo(sink)
}
