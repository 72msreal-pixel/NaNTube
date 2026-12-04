package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

object MediaJoiner {
    private const val VIDEO_BUFFER_BYTES = 8 * 1024 * 1024
    private const val AUDIO_BUFFER_BYTES = 1024 * 1024

    class Clip(val startUs: Long, val endUs: Long, val videoPartStartUs: Long = 0, val audioPartStartUs: Long = 0)

    private class Track(val extractor: MediaExtractor, val format: MediaFormat, bufferBytes: Int) {
        val buffer: ByteBuffer = ByteBuffer.allocateDirect(bufferBytes)
        var muxerTrack = -1
        var finished = false
        var baseUs = 0L
        var endUs = Long.MAX_VALUE
        var endOnKeyframe = false
        var stoppedAtUs = -1L
        var shiftUs = 0L

        fun placeAt(partStartUs: Long) {
            val first = extractor.sampleTime
            if (partStartUs > 1_000_000 && first >= 0 && first < partStartUs / 2) shiftUs = partStartUs
        }

        fun time(): Long {
            val raw = extractor.sampleTime
            return if (raw < 0) raw else raw + shiftUs
        }

        fun seekTo(streamUs: Long) = extractor.seekTo(maxOf(0L, streamUs - shiftUs), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        fun writeSample(muxer: MediaMuxer, info: MediaCodec.BufferInfo): Boolean {
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            val timeUs = time()
            if (size < 0) return false
            val sync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
            if (timeUs >= endUs && (sync || !endOnKeyframe)) {
                stoppedAtUs = timeUs
                return false
            }
            if (timeUs < baseUs) {
                extractor.advance()
                return true
            }
            info.set(0, size, timeUs - baseUs, if (sync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer.writeSampleData(muxerTrack, buffer, info)
            extractor.advance()
            return true
        }
    }

    fun join(videoFile: File, audioFile: File, output: File) = join(videoFile, audioFile, output, null)

    fun join(videoFile: File?, audioFile: File?, output: File, clip: Clip?) {
        if (videoFile == null && audioFile == null) throw IOException(tr(TextKey.ThereAreNoThreadsToConcatenate))
        val tracks = mutableListOf<Track>()
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            val video = videoFile?.let { open(it, "video/", VIDEO_BUFFER_BYTES) }?.also { tracks += it }
            val audio = audioFile?.let { open(it, "audio/", AUDIO_BUFFER_BYTES) }?.also { tracks += it }
            if (clip != null) {
                video?.placeAt(clip.videoPartStartUs)
                audio?.placeAt(clip.audioPartStartUs)
            }
            tracks.forEach { it.muxerTrack = muxer.addTrack(it.format) }

            var baseUs = 0L
            var endUs = Long.MAX_VALUE
            if (clip != null) {
                baseUs = clip.startUs
                if (video != null) {
                    video.seekTo(clip.startUs)
                    baseUs = maxOf(0L, video.time())
                }
                if (audio != null) {
                    audio.seekTo(baseUs)
                    while (audio.time() in 0 until baseUs) audio.extractor.advance()
                }
                endUs = clip.endUs
            }
            video?.let {
                it.baseUs = baseUs
                it.endUs = endUs
                it.endOnKeyframe = true
            }
            audio?.let {
                it.baseUs = baseUs
                it.endUs = if (video != null) Long.MAX_VALUE else endUs
            }

            muxer.start()
            started = true
            val info = MediaCodec.BufferInfo()
            while (true) {
                val next = pickNext(video, audio) ?: break
                if (!next.writeSample(muxer, info)) {
                    next.finished = true
                    if (next === video && audio != null && video.stoppedAtUs >= 0) audio.endUs = video.stoppedAtUs
                }
            }
            muxer.stop()
            started = false
        } finally {
            tracks.forEach { it.extractor.release() }
            try {
                muxer.release()
            } catch (_: RuntimeException) {
            }
            if (started) output.delete()
        }
    }

    private fun pickNext(a: Track?, b: Track?): Track? {
        val aLive = a != null && !a.finished
        val bLive = b != null && !b.finished
        return when {
            aLive && bLive -> if (a!!.time() <= b!!.time()) a else b
            aLive -> a
            bLive -> b
            else -> null
        }
    }

    private fun open(file: File, mimePrefix: String, bufferBytes: Int): Track {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith(mimePrefix) == true) {
                    extractor.selectTrack(index)
                    val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
                    return Track(extractor, format, maxOf(bufferBytes, maxInput))
                }
            }
        } catch (e: Exception) {
            extractor.release()
            throw e
        }
        extractor.release()
        throw IOException(tr(TextKey.UnableToReadVideoStream0, mimePrefix.trimEnd('/')))
    }
}
