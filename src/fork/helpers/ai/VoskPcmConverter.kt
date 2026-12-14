package com.xgram.helpers.ai

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import org.telegram.messenger.FileLog
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer

// xgram: Kotlin port of exteraGram's FormatConverter/LazyPcmInputStream; output is normalized
// to s16le mono 16 kHz PCM so one vosk Recognizer config works for every container (ogg/opus, ogg/vorbis, m4a, ...)
object VoskPcmConverter {

    private const val TARGET_SAMPLE_RATE = 16000
    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val ONE_MINUTE_US = 60_000_000L

    // xgram: scan for the first audio track sample rate; 48000 is a safe fallback for ogg/opus
    @JvmStatic
    fun detectSampleRate(path: String): Int {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    return format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
            }
        } catch (e: Exception) {
            FileLog.e("VoskPcmConverter detectSampleRate failed", e)
        } finally {
            try {
                extractor.release()
            } catch (e: Exception) {
                FileLog.e(e)
            }
        }
        return 48000
    }

    class PcmInputStream(path: String, private val limitToOneMinute: Boolean) : InputStream() {

        private val extractor: MediaExtractor
        private val codec: MediaCodec
        private val bufferInfo = MediaCodec.BufferInfo()

        private var inputDone = false
        private var outputDone = false

        private var sourceRate = TARGET_SAMPLE_RATE
        private var sourceChannels = 1
        private var sourceFloat = false

        // decoded, downmixed mono samples still awaiting resample, consumed from index floor(resamplePos)
        private var mono = ShortArray(1 shl 14)
        private var monoLen = 0
        private var resamplePos = 0.0

        // normalized s16le 16 kHz bytes ready to be handed to the reader
        private var pending = ByteArray(1 shl 14)
        private var pendingPos = 0
        private var pendingLen = 0

        init {
            var ex: MediaExtractor? = null
            var cd: MediaCodec? = null
            try {
                ex = MediaExtractor()
                ex.setDataSource(path)
                var trackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        trackIndex = i
                        format = f
                        break
                    }
                }
                val trackFormat = format ?: throw IOException("No audio track: $path")
                ex.selectTrack(trackIndex)
                ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
                sourceRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else {
                    TARGET_SAMPLE_RATE
                }
                sourceChannels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else {
                    1
                }

                // xgram: track format carries csd-0 (opus/vorbis codec config) which the decoder requires
                cd = MediaCodec.createDecoderByType(mime)
                cd.configure(trackFormat, null, null, 0)
                cd.start()

                extractor = ex
                codec = cd
            } catch (t: Throwable) {
                try { cd?.stop() } catch (_: Exception) { }
                try { cd?.release() } catch (_: Exception) { }
                try { ex?.release() } catch (_: Exception) { }
                throw if (t is IOException) t else IOException("Failed to open $path for PCM conversion", t)
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (true) {
                if (pendingPos < pendingLen) {
                    val n = minOf(len, pendingLen - pendingPos)
                    System.arraycopy(pending, pendingPos, b, off, n)
                    pendingPos += n
                    return n
                }
                if (outputDone && resamplePos >= monoLen) return -1
                pendingPos = 0
                pendingLen = 0
                produce()
            }
        }

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n < 0) -1 else one[0].toInt() and 0xFF
        }

        private fun produce() {
            if (outputDone) {
                drainResample(true)
                return
            }
            while (pendingPos >= pendingLen && !outputDone) {
                feedInput()
                val res = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                if (res >= 0) {
                    consumeOutput(res)
                    drainResample(false)
                } else if (res == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    applyOutputFormat()
                }
                // INFO_TRY_AGAIN_LATER / INFO_OUTPUT_BUFFERS_CHANGED: keep pumping
            }
            if (outputDone) {
                drainResample(true)
            }
        }

        private fun feedInput() {
            if (inputDone) return
            val idx = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            if (idx < 0) return
            val input = codec.getInputBuffer(idx)
            if (input == null) {
                codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
                return
            }
            input.clear()
            val sampleSize = extractor.readSampleData(input, 0)
            if (sampleSize < 0) {
                codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                codec.queueInputBuffer(idx, 0, sampleSize, extractor.sampleTime, 0)
                extractor.advance()
            }
        }

        private fun consumeOutput(index: Int) {
            val buffer = codec.getOutputBuffer(index)
            if (buffer != null && bufferInfo.size > 0) {
                if (limitToOneMinute && bufferInfo.presentationTimeUs >= ONE_MINUTE_US) {
                    // xgram: cap recognition at 60s of decoded audio; flush what was already decoded
                    outputDone = true
                } else {
                    buffer.position(bufferInfo.offset)
                    buffer.limit(bufferInfo.offset + bufferInfo.size)
                    appendPcm(buffer)
                }
            }
            codec.releaseOutputBuffer(index, false)
            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                outputDone = true
            }
        }

        private fun applyOutputFormat() {
            val f = codec.outputFormat
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                sourceChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                sourceRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            // xgram: some decoders emit 32-bit float PCM instead of s16 — handle both
            sourceFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
        }

        private fun appendPcm(buffer: ByteBuffer) {
            val channels = sourceChannels.coerceAtLeast(1)
            if (sourceFloat) {
                val fb = buffer.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                while (fb.remaining() >= channels) {
                    var sum = 0f
                    for (c in 0 until channels) sum += fb.get()
                    appendMono((sum / channels * 32767f).toInt().toShort())
                }
            } else {
                val shorts = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (shorts.remaining() >= channels) {
                    var sum = 0
                    for (c in 0 until channels) sum += shorts.get().toInt()
                    appendMono((sum / channels).toShort())
                }
            }
        }

        private fun appendMono(sample: Short) {
            if (monoLen == mono.size) {
                mono = mono.copyOf(mono.size * 2)
            }
            mono[monoLen++] = sample
        }

        // xgram: linear resample to 16 kHz; ratio of 1.0 degrades to a plain passthrough
        private fun drainResample(final: Boolean) {
            val ratio = sourceRate.toDouble() / TARGET_SAMPLE_RATE
            while (true) {
                val idx = resamplePos.toInt()
                val canEmit = if (final) idx < monoLen else idx + 1 < monoLen
                if (!canEmit) break
                val frac = resamplePos - idx
                val a = mono[idx].toInt()
                val next = if (idx + 1 < monoLen) mono[idx + 1].toInt() else a
                emitShort((a + (next - a) * frac).toInt().toShort())
                resamplePos += ratio
                if (final && resamplePos.toInt() == idx) {
                    // xgram: upsampling already emitted this source sample; force advance to avoid duplicates
                    resamplePos = idx + 1.0
                }
            }
            compact()
        }

        private fun compact() {
            val base = resamplePos.toInt().coerceIn(0, monoLen)
            if (base > 0) {
                System.arraycopy(mono, base, mono, 0, monoLen - base)
                monoLen -= base
                resamplePos -= base
            }
        }

        private fun emitShort(value: Short) {
            if (pendingLen + 2 > pending.size) {
                pending = pending.copyOf(maxOf(pending.size * 2, pendingLen + 2))
            }
            pending[pendingLen] = (value.toInt() and 0xFF).toByte()
            pending[pendingLen + 1] = (value.toInt() shr 8 and 0xFF).toByte()
            pendingLen += 2
        }

        override fun close() {
            try { codec.stop() } catch (_: Exception) { }
            try { codec.release() } catch (_: Exception) { }
            try { extractor.release() } catch (_: Exception) { }
            super.close()
        }
    }
}
