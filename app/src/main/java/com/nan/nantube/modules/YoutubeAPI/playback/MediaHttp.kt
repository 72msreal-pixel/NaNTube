package com.nan.nantube.data

import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Protocol

internal object MediaHttp {
    private const val PING_INTERVAL_MS = 10_000L
    private const val CONNECT_TIMEOUT_MS = 8_000L
    private const val READ_TIMEOUT_MS = 4_000L
    private const val WRITE_TIMEOUT_MS = 4_000L
    private const val V4_PREFERENCE_MS = 6L * 60 * 60 * 1000

    private val v4Until = AtomicLong(0L)

    private val stalledV6 = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.WeakHashMap<Call, Boolean>()))

    private fun isGoogleVideo(host: String) = host == "googlevideo.com" || host.endsWith(".googlevideo.com")

    private val dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            if (!isGoogleVideo(hostname) || System.currentTimeMillis() >= v4Until.get()) return all
            return all.sortedBy { it is Inet6Address }
        }
    }

    private class Watch : EventListener() {
        override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) {
            val address = inetSocketAddress.address
            val direct = proxy.type() == Proxy.Type.DIRECT
            if (direct && address is Inet6Address && isGoogleVideo(call.request().url.host) && ioe is SocketTimeoutException) {
                stalledV6.add(call)
            }
        }

        override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) {
            val direct = proxy.type() == Proxy.Type.DIRECT
            if (direct && inetSocketAddress.address !is Inet6Address && isGoogleVideo(call.request().url.host) && stalledV6.remove(call)) {
                v4Until.set(System.currentTimeMillis() + V4_PREFERENCE_MS)
            }
        }
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .dns(dns)
            .eventListenerFactory { Watch() }
            .build()
    }

    fun clientWithReadTimeout(ms: Long): OkHttpClient =
        client.newBuilder().readTimeout(ms, TimeUnit.MILLISECONDS).build()
}
