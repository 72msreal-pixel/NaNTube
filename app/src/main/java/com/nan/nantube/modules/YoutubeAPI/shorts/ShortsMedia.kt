@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.io.ByteArrayInputStream
import java.io.File
import com.newtube.sabr.SabrException
import com.newtube.sabr.SabrMediaSource
import com.newtube.sabr.SabrStreamInfo
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object ShortsMedia {
    private const val CACHE_DIR = "shorts-media-cache"
    private const val MAX_CACHE_BYTES = 128L * 1024 * 1024
    private const val LIVE_READ_TIMEOUT_MS = 10_000
    private const val LOAD_RETRY_COUNT = 6
    private const val PREFETCH_VIDEO_BYTES = 900_000L
    private const val PREFETCH_AUDIO_BYTES = 160_000L
    private val GENERATED_MANIFEST_URI: Uri = Uri.parse("https://youtube.com/generated.mpd")

    @Volatile
    private var cache: SimpleCache? = null
    private val prefetching = ConcurrentHashMap<String, Boolean>()

    private val cacheKeys = CacheKeyFactory { spec ->
        val uri = spec.uri
        val id = uri.getQueryParameter("id")
        val itag = uri.getQueryParameter("itag")
        if (id == null || itag == null) {
            spec.key ?: uri.toString()
        } else {
            "yt.$id.$itag.${uri.getQueryParameter("lmt").orEmpty()}.${uri.getQueryParameter("xtags").orEmpty()}"
        }
    }

    @Synchronized
    private fun cache(context: Context): Cache? {
        cache?.let { return it }
        return try {
            val app = context.applicationContext
            SimpleCache(File(app.cacheDir, CACHE_DIR), LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES), StandaloneDatabaseProvider(app))
                .also { cache = it }
        } catch (_: Throwable) {
            null
        }
    }

    private fun http(): HttpDataSource.Factory = OkHttpDataSource.Factory(MediaHttp.client)
        .setUserAgent(InnerTube.MEDIA_UA)

    fun dataSourceFactory(context: Context): DataSource.Factory {
        val upstream = http()
        val store = cache(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory(cacheKeys)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun loadControl(): LoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(5_000, 12_000, 500, 1_500)
        .setTargetBufferBytes(12 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()

    /**
     * Video / live: đệm xa hơn Shorts và chỉ phát lại sau khi mạng đã tải được vài giây.
     * prioritizeTimeOverSize: luôn đệm đủ theo thời gian, không dừng tải sớm vì chạm ngưỡng dung lượng
     * (video độ phân giải cao dễ chạm ngưỡng này khiến phát một chút rồi khựng).
     * rebuffer 5s: khi hết đệm thì chờ đủ 5s mới phát tiếp, tránh vòng lặp phát 1-2 giây rồi lại load.
     */
    fun watchLoadControl(): LoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(25_000, 45_000, 1_500, 5_000)
        .setTargetBufferBytes(48 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(0, false)
        .build()

    /**
     * Nhạc nền: audio rất nhẹ nên đệm vẫn dài (chịu được mạng chập chờn khi chơi game) nhưng chặn trần dung lượng
     * và không giữ back buffer để RAM thấp.
     */
    fun musicLoadControl(): LoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(30_000, 60_000, 1_500, 4_000)
        .setTargetBufferBytes(16 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .setBackBuffer(0, false)
        .build()

    private class FailFastPolicy : DefaultLoadErrorHandlingPolicy(LOAD_RETRY_COUNT) {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val e = loadErrorInfo.exception
            if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in REFUSED) return C.TIME_UNSET
            val delay = super.getRetryDelayMsFor(loadErrorInfo)
            return if (delay == C.TIME_UNSET) delay else minOf(delay, 1_000L)
        }
    }

    private val REFUSED = intArrayOf(403, 404, 410, 416)

    fun isRefused(cause: Throwable?): Boolean {
        var t = cause
        while (t != null) {
            if (t is SabrException) return true
            if (t is HttpDataSource.InvalidResponseCodeException && t.responseCode in REFUSED) return true
            t = t.cause
        }
        return false
    }

    fun buildSource(context: Context, plan: PlayPlan): MediaSource {
        plan.hlsUrl?.let { return buildLive(it) }
        plan.sabr?.let { return buildSabr(context, it) }
        val factory = dataSourceFactory(context)
        val policy = FailFastPolicy()
        val audio = plan.audio
        if (plan.videos.isNotEmpty() && audio != null) {
            try {
                val manifest = DashManifestParser().parse(GENERATED_MANIFEST_URI, ByteArrayInputStream(mpd(plan, audio).toByteArray(Charsets.UTF_8)))
                return DashMediaSource.Factory(DefaultDashChunkSource.Factory(factory), factory)
                    .setLoadErrorHandlingPolicy(policy)
                    .createMediaSource(manifest, MediaItem.fromUri(GENERATED_MANIFEST_URI))
            } catch (e: Exception) {
                if (plan.muxed == null) throw e
            }
        }
        val muxed = plan.muxed ?: error(tr(TextKey.ThereIsNoStreamToPlay))
        return ProgressiveMediaSource.Factory(factory)
            .setLoadErrorHandlingPolicy(policy)
            .createMediaSource(MediaItem.fromUri(muxed.url))
    }

    private fun buildSabr(context: Context, info: SabrStreamInfo): MediaSource {
        val meter = DefaultBandwidthMeter.getSingletonInstance(context)
        val client = MediaHttp.client.newBuilder()
            .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false)
            .callTimeout(20, TimeUnit.SECONDS).build()
        val factory = OkHttpDataSource.Factory(client).setUserAgent(InnerTube.MEDIA_UA).setTransferListener(meter)
        return SabrMediaSource(info, factory, meter)
    }

    private fun buildLive(url: String): MediaSource {
        val factory = OkHttpDataSource.Factory(MediaHttp.clientWithReadTimeout(LIVE_READ_TIMEOUT_MS.toLong()))
            .setUserAgent(InnerTube.MEDIA_UA)
        return HlsMediaSource.Factory(factory)
            .setAllowChunklessPreparation(true)
            .createMediaSource(MediaItem.fromUri(url))
    }

    private fun mpd(plan: PlayPlan, audio: MediaStream): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<MPD xmlns=\"urn:mpeg:DASH:schema:MPD:2011\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" ")
        append("type=\"static\" minBufferTime=\"PT1.500S\" mediaPresentationDuration=\"PT${durationLabel(plan)}S\">\n")
        append("<Period>\n")
        val video = plan.videos.first()
        append("<AdaptationSet id=\"0\" mimeType=\"${esc(video.mime)}\" subsegmentAlignment=\"true\">\n")
        append("<Role schemeIdUri=\"urn:mpeg:DASH:role:2011\" value=\"main\"/>\n")
        for (v in plan.videos) {
            append("<Representation id=\"${v.itag}\" codecs=\"${esc(v.codecs)}\" startWithSAP=\"1\" bandwidth=\"${v.bitrate}\" ")
            append("width=\"${v.width}\" height=\"${v.height}\" maxPlayoutRate=\"1\" frameRate=\"${v.fps.coerceAtLeast(1)}\">\n")
            representationBody(v)
            append("</Representation>\n")
        }
        append("</AdaptationSet>\n")
        plan.audios.ifEmpty { listOf(audio) }.forEachIndexed { index, a ->
            val role = when (a.acont) {
                null, "original" -> "main"
                "descriptive" -> "description"
                "secondary" -> "alternate"
                else -> "dub"
            }
            val lang = a.lang?.replace('_', '-')?.replace('\u2010', '-')?.replace('\u2011', '-')
            append("<AdaptationSet id=\"${index + 1}\" mimeType=\"${esc(a.mime)}\"")
            if (lang != null) append(" lang=\"${esc(lang)}\"")
            append(" label=\"${esc(ShortsPlayback.audioLabel(a))}\" subsegmentAlignment=\"true\">\n")
            append("<Role schemeIdUri=\"urn:mpeg:DASH:role:2011\" value=\"$role\"/>\n")
            append("<Representation id=\"aud${index}_${a.itag}\" codecs=\"${esc(a.codecs)}\" startWithSAP=\"1\" bandwidth=\"${a.bitrate}\" ")
            append("audioSamplingRate=\"${a.sampleRate ?: "44100"}\">\n")
            append("<AudioChannelConfiguration schemeIdUri=\"urn:mpeg:dash:23003:3:audio_channel_configuration:2011\" value=\"2\"/>\n")
            representationBody(a)
            append("</Representation>\n")
            append("</AdaptationSet>\n")
        }
        append("</Period>\n</MPD>\n")
    }

    private fun durationLabel(plan: PlayPlan): String =
        String.format(java.util.Locale.US, "%.3f", maxOf(plan.durationMs, 1_000L) / 1000.0)

    private fun StringBuilder.representationBody(s: MediaStream) {
        append("<BaseURL>${esc(s.url)}</BaseURL>\n")
        append("<SegmentBase indexRange=\"${s.indexRange}\" indexRangeExact=\"true\"><Initialization range=\"${s.initRange}\"/></SegmentBase>\n")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

    fun prefetch(context: Context, plan: PlayPlan) {
        if (plan.sabr != null || cache(context) == null || prefetching.putIfAbsent(plan.videoId, true) != null) return
        try {
            val factory = dataSourceFactory(context)
            val audio = plan.audio
            val video = if (plan.videos.isNotEmpty() && audio != null) {
                val estimate = DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate * 0.7
                plan.videos.lastOrNull { it.bitrate <= estimate } ?: plan.videos.first()
            } else {
                plan.muxed
            }
            video?.let { warm(factory, it, PREFETCH_VIDEO_BYTES) }
            if (plan.videos.isNotEmpty() && audio != null) warm(factory, audio, PREFETCH_AUDIO_BYTES)
        } finally {
            prefetching.remove(plan.videoId)
        }
    }

    private fun warm(factory: DataSource.Factory, stream: MediaStream, bytes: Long) {
        val length = if (stream.size > 0) minOf(bytes, stream.size) else bytes
        val spec = DataSpec.Builder().setUri(stream.url).setPosition(0).setLength(length).build()
        try {
            CacheWriter(factory.createDataSource() as CacheDataSource, spec, ByteArray(64 * 1024), null).cache()
        } catch (_: Exception) {
        }
    }
}
