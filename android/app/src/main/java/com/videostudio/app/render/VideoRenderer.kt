package com.videostudio.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** How frames are drawn: on the graphics chip (fastest), on several CPU cores at once, or on one thread (safe). */
enum class RenderMode { GPU, PARALLEL, ONE_THREAD }

/** Longest one frame may take to draw before the render is stopped (seconds). */
private const val FRAME_TIMEOUT_S = 240L

/** Paints every frame with [ScenePainter] and encodes H.264 + AAC into an MP4, all on the phone. */
class VideoRenderer(private val width: Int, private val height: Int, private val fps: Int = 30) {
    // Upload bitrates creators use for 9:16 1080p: 8-12 Mbps at 30 fps, 12-16 Mbps at 60 fps.
    // The platforms re-encode anyway; a clean, high-bitrate master survives that best.
    private val bitrate = when {
        height >= 1920 && fps >= 50 -> 16_000_000
        height >= 1920 -> 12_000_000
        fps >= 50 -> 10_000_000
        else -> 8_000_000
    }

    fun render(
        painter: ScenePainter,
        durationSec: Double,
        audioFile: File,
        audioPlan: AudioMix.Plan,
        out: File,
        cancelled: () -> Boolean,
        mode: RenderMode = RenderMode.GPU,
        /** More painters for [RenderMode.PARALLEL]: each draws every n-th frame on its own CPU core. */
        helpers: List<ScenePainter> = emptyList(),
        /**
         * 3.35 (owner: "it goes back and starts 30 minutes of rendering again"): with a folder, the video is made in
         * pieces that are kept on disk ([cuts] = scene starts in seconds), so a render cut off by Android goes on
         * from the last finished piece instead of from 0 %. Null = one piece, as before.
         */
        checkpoint: File? = null,
        cuts: List<Double> = emptyList(),
        progress: (Float) -> Unit,
    ) {
        // The voice/music mix and its AAC encoding run alongside the video frames, not before them.
        val audioJob = java.util.concurrent.Executors.newSingleThreadExecutor()
        val audioFuture = audioJob.submit<EncodedAudio> { encodeAudio(audioFile, audioPlan) }
        audioJob.shutdown()
        out.parentFile?.mkdirs()
        val part = File(out.parentFile, out.name + ".part")
        part.delete()
        val frames = (durationSec * fps).toInt().coerceAtLeast(1)
        if (checkpoint == null) {
            try {
                encodeRange(painter, helpers, mode, 0, frames, frames, part, MuxState(audioFuture), cancelled, progress)
            } finally { if (!audioFuture.isDone) audioFuture.cancel(true) }
        } else {
            try {
                val pieces = pieces(frames, cuts)
                checkpoint.mkdirs()
                val cfg = File(checkpoint, "encoder.txt")
                configStart = cfg.takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0
                var done = pieces.filter { (a, b) -> pieceOk(checkpoint, a, b) }.sumOf { (a, b) -> b - a }
                if (done > 0) progress(done.toFloat() / frames)
                for ((a, b) in pieces) {
                    if (pieceOk(checkpoint, a, b)) continue
                    if (cancelled()) throw RenderError("cancelled")
                    val f = File(checkpoint, "piece_%06d_%06d.mp4".format(a, b))
                    val tmp = File(checkpoint, f.name + ".part")
                    tmp.delete()
                    val before = done
                    encodeRange(painter, helpers, mode, a, b, frames, tmp, MuxState(null), cancelled) { x ->
                        progress((before + x * (b - a)) / frames.toFloat())
                    }
                    f.delete()
                    if (!tmp.renameTo(f)) throw RenderError("could not save a finished piece")
                    cfg.writeText(configStart.toString())
                    File(checkpoint, f.name + ".ok").writeText("ok")
                    done += b - a
                }
                joinPieces(checkpoint, pieces, part, audioFuture.get())
            } catch (e: java.util.concurrent.ExecutionException) {
                throw e.cause ?: e
            } finally { if (!audioFuture.isDone) audioFuture.cancel(true) }
            progress(1f)
        }
        if (part.length() < 10_000) throw RenderError("the encoder produced no video")
        out.delete()
        if (!part.renameTo(out)) throw RenderError("could not save the video file")
    }

    /** Pieces of the video [first, last) in frames, cut at scene starts, each at least about 3 s (at most ~20). */
    fun pieces(frames: Int, cuts: List<Double>): List<Pair<Int, Int>> {
        val min = fps * 3
        val max = fps * 20
        val marks = (cuts.map { (it * fps).toInt() } + frames).filter { it in 1..frames }.distinct().sorted()
        val out = ArrayList<Pair<Int, Int>>()
        var a = 0
        for (m in marks) {
            while (m - a > max) { out += a to a + max; a += max }
            if (m - a >= min || m == frames) { if (m > a) out += a to m; a = m }
        }
        if (a < frames) out += a to frames
        // A tiny last piece joins the one before it.
        if (out.size >= 2 && out.last().let { it.second - it.first } < fps) {
            val l = out.removeAt(out.lastIndex); val p = out.removeAt(out.lastIndex); out += p.first to l.second
        }
        return out
    }

    private fun pieceOk(dir: File, a: Int, b: Int): Boolean {
        val f = File(dir, "piece_%06d_%06d.mp4".format(a, b))
        return File(dir, f.name + ".ok").exists() && f.length() > 1000
    }

    /** Joins the finished pieces (video only) and the voice/music track into one MP4, without encoding again. */
    private fun joinPieces(dir: File, pieces: List<Pair<Int, Int>>, part: File, audio: EncodedAudio) {
        val muxer = MediaMuxer(part.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            var videoTrack = -1
            val buf = ByteBuffer.allocate(4 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            for ((a, b) in pieces) {
                val ex = MediaExtractor()
                try {
                    ex.setDataSource(File(dir, "piece_%06d_%06d.mp4".format(a, b)).absolutePath)
                    val t = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                    ex.selectTrack(t)
                    if (!started) {
                        videoTrack = muxer.addTrack(ex.getTrackFormat(t))
                        val audioTrack = muxer.addTrack(audio.format)
                        muxer.start(); started = true
                        val ai = MediaCodec.BufferInfo()
                        for (s in audio.samples) { ai.set(0, s.data.size, s.ptsUs, s.flags); muxer.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), ai) }
                    }
                    val offset = a * 1_000_000L / fps
                    while (true) {
                        buf.clear()
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) break
                        val key = ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                        info.set(0, n, ex.sampleTime + offset, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        muxer.writeSampleData(videoTrack, buf, info)
                        ex.advance()
                    }
                } finally { ex.release() }
            }
        } finally {
            runCatching { if (started) muxer.stop() }
            muxer.release()
        }
        if (!started) throw RenderError("no finished pieces to join")
    }

    /** Draws and encodes frames [first, last) of [frames] into [part] (with the audio when [mux] has it). */
    private fun encodeRange(
        painter: ScenePainter, helpers: List<ScenePainter>, mode: RenderMode, first: Int, last: Int, frames: Int,
        part: File, mux: MuxState, cancelled: () -> Boolean, progress: (Float) -> Unit,
    ) {
        val count = last - first
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        // Best settings first; phones whose encoder refuses some of them fall back step by step.
        // 3.35: the setting that worked is kept, so every piece of one video has the same encoder settings.
        val attempts = listOf(Triple(true, true, true), Triple(true, true, false), Triple(false, true, false), Triple(false, false, false))
        var surface: Surface? = null
        for ((n, cfg) in attempts.withIndex()) {
            if (n < configStart) continue
            val (high, extras, speed) = cfg
            try {
                encoder.configure(videoFormat(high, extras, speed), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                surface = encoder.createInputSurface()
                encoder.start()
                configStart = n
                break
            } catch (e: Exception) {
                runCatching { encoder.reset() }
            }
        }
        if (surface == null) {
            encoder.release()
            throw RenderError("This phone's video encoder does not support ${width}x$height. Try 720p in Settings.")
        }

        val muxer = MediaMuxer(part.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val egl = Egl(surface)
        val drawer = TextureDrawer()
        val scale = width / ScenePainter.W
        val info = MediaCodec.BufferInfo()
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)

        // CPU modes: [workers] painters, each drawing frames i where (i - first) % workers == its number, in
        // order, into its own two bitmaps. This (GL) thread takes frame i from worker (i - first) % workers.
        val painters = when (mode) { RenderMode.GPU -> emptyList(); RenderMode.PARALLEL -> listOf(painter) + helpers; RenderMode.ONE_THREAD -> listOf(painter) }
        val workers = painters.size
        val threaded = mode == RenderMode.PARALLEL
        val pools = List(workers) { java.util.concurrent.ArrayBlockingQueue<Bitmap>(if (threaded) 2 else 1) }
        val readies = List(workers) { java.util.concurrent.ArrayBlockingQueue<Any>(3) }
        val canvases = HashMap<Bitmap, Canvas>()
        for (q in pools) repeat(q.remainingCapacity()) { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { q.add(it); canvases[it] = Canvas(it) } }
        fun paint(p: ScenePainter, bmp: Bitmap, i: Int) {
            val canvas = canvases.getValue(bmp)
            canvas.save()
            canvas.scale(scale, scale)
            p.draw(canvas, i.toDouble() / fps, captions = true)
            canvas.restore()
        }
        val threads = if (!threaded) emptyList() else painters.mapIndexed { k, p ->
            Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY)
                try {
                    var i = k // frame first + i of this piece
                    while (i < count) {
                        if (stop.get()) return@Thread
                        val bmp = pools[k].poll(30, java.util.concurrent.TimeUnit.SECONDS) ?: throw RenderError("the encoder stalled")
                        paint(p, bmp, first + i)
                        readies[k].put(bmp)
                        i += workers
                    }
                } catch (e: Throwable) {
                    runCatching { readies[k].put(e) }
                }
            }, "frame-painter-$k")
        }
        threads.forEach { it.start() }
        // GPU mode: the phone's graphics chip draws each frame (10x+ faster than the CPU), into a
        // texture that is then encoded with an exact 1/fps timestamp, so quality is unchanged.
        val gpu = if (mode == RenderMode.GPU) GpuFrames(painter, width, height, scale, fps) else null
        try {
            // i counts the frames of this piece; the frame drawn is first + i (its time in the whole video).
            for (i in 0 until count) {
                if (cancelled()) throw RenderError("cancelled")
                if (gpu != null) {
                    gpu.frame(first + i)
                } else if (!threaded) {
                    val bmp = pools[0].peek()!!
                    paint(painter, bmp, first + i)
                    drawer.draw(bmp)
                } else {
                    val k = i % workers
                    // Generous: a scene's pictures load on its first frame. Only a real hang stops the render.
                    val item = readies[k].poll(FRAME_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS)
                        ?: throw RenderError("frame ${first + i + 1} of $frames did not finish drawing in $FRAME_TIMEOUT_S s")
                    if (item is Throwable) throw item
                    val bmp = item as Bitmap
                    drawer.draw(bmp)
                    pools[k].put(bmp)
                }
                egl.present(i * 1_000_000_000L / fps)
                drain(encoder, info, muxer, mux, end = false)
                if (i % 15 == 0) progress(i.toFloat() / count)
            }
            drain(encoder, info, muxer, mux, end = true)
            progress(1f)
        } finally {
            stop.set(true)
            pools.forEach { it.clear() }; readies.forEach { it.clear() }
            gpu?.release()
            threads.forEach { it.interrupt() }
            threads.forEach { runCatching { it.join(5000) } }
            canvases.keys.forEach { runCatching { it.recycle() } }
            runCatching { encoder.stop() }
            encoder.release()
            drawer.release()
            egl.release()
            surface.release()
            runCatching { if (mux.started) muxer.stop() }
            muxer.release()
        }
        if (!mux.started || part.length() < 1000) throw RenderError("the encoder produced no video")
    }

    /** The first encoder setting to try (3.35: the one that worked for the first piece of this video). */
    @Volatile private var configStart = 0

    /**
     * [high]: H.264 High profile (better quality per bit than Baseline). [extras]: variable bitrate
     * (Android 12+ keeps a minimum quality in VBR) and BT.709 colour tags, the HD standard, so
     * colours look the same after the platforms re-encode.
     */
    private fun videoFormat(high: Boolean, extras: Boolean, speed: Boolean = false) =
        MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (high) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                setInteger(MediaFormat.KEY_LEVEL, if (fps >= 50) MediaCodecInfo.CodecProfileLevel.AVCLevel42 else MediaCodecInfo.CodecProfileLevel.AVCLevel41)
            }
            if (extras) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            if (speed) {
                // Not a live stream: let the encoder run as fast as it can instead of pacing at real time.
                setInteger(MediaFormat.KEY_PRIORITY, 1)
                setInteger(MediaFormat.KEY_OPERATING_RATE, if (fps >= 50) 240 else 120)
            }
        }

    private class MuxState(val audio: java.util.concurrent.Future<EncodedAudio>?) {
        var videoTrack = -1
        var started = false
        var videoFormat: MediaFormat? = null
        /** Encoded video waiting for the audio track (the muxer can only start once both formats are known). */
        val waiting = ArrayList<Sample>()
    }

    /** Starts the muxer once the video format is known and the audio is encoded ([wait]: block for the audio). */
    private fun startMuxer(muxer: MediaMuxer, mux: MuxState, wait: Boolean) {
        val vf = mux.videoFormat ?: return
        if (mux.started) return
        val future = mux.audio
        if (future == null) {
            // 3.35: a piece of a longer video: picture only (the sound is added when the pieces are joined).
            mux.videoTrack = muxer.addTrack(vf)
            muxer.start()
            mux.started = true
            val vi = MediaCodec.BufferInfo()
            for (s in mux.waiting) { vi.set(0, s.data.size, s.ptsUs, s.flags); muxer.writeSampleData(mux.videoTrack, ByteBuffer.wrap(s.data), vi) }
            mux.waiting.clear()
            return
        }
        if (!wait && !future.isDone) return
        val audio = try { future.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        mux.videoTrack = muxer.addTrack(vf)
        val audioTrack = muxer.addTrack(audio.format)
        muxer.start()
        mux.started = true
        // The whole voice track is encoded: write it in one go, then the video that was waiting.
        val ai = MediaCodec.BufferInfo()
        for (s in audio.samples) {
            ai.set(0, s.data.size, s.ptsUs, s.flags)
            muxer.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), ai)
        }
        for (s in mux.waiting) {
            ai.set(0, s.data.size, s.ptsUs, s.flags)
            muxer.writeSampleData(mux.videoTrack, ByteBuffer.wrap(s.data), ai)
        }
        mux.waiting.clear()
    }

    private fun drain(encoder: MediaCodec, info: MediaCodec.BufferInfo, muxer: MediaMuxer, mux: MuxState, end: Boolean) {
        if (end) encoder.signalEndOfInputStream()
        startMuxer(muxer, mux, wait = false)
        while (true) {
            val idx = encoder.dequeueOutputBuffer(info, if (end) 10_000L else 0L)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    mux.videoFormat = encoder.outputFormat
                    startMuxer(muxer, mux, wait = false)
                }
                idx >= 0 -> {
                    val buf = encoder.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        if (mux.started) muxer.writeSampleData(mux.videoTrack, buf, info)
                        else mux.waiting.add(Sample(ByteArray(info.size).also { buf.get(it) }, info.presentationTimeUs, info.flags))
                    }
                    encoder.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { startMuxer(muxer, mux, wait = true); return }
                }
            }
        }
    }

    fun thumbnail(painter: ScenePainter, t: Double, out: File) {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = width / ScenePainter.W
        c.scale(s, s)
        painter.draw(c, t, captions = false)
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
    }

    // ---- Audio: decode the voice (MP3 or WAV) to PCM, pad to the video length, encode AAC ----

    private class Sample(val data: ByteArray, val ptsUs: Long, val flags: Int)
    private class EncodedAudio(val format: MediaFormat, val samples: List<Sample>)
    private class Pcm(val data: ShortArray, val rate: Int, val channels: Int)

    private fun decode(file: File): Pcm {
        if (file.name.endsWith(".wav", ignoreCase = true)) return readWav(file)
        val ex = MediaExtractor()
        ex.setDataSource(file.absolutePath)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw RenderError("the voice file has no audio")
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0)
        dec.start()
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val pcm = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) {
                val inIdx = dec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val n = ex.readSampleData(dec.getInputBuffer(inIdx)!!, 0)
                    if (n < 0) {
                        dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        dec.queueInputBuffer(inIdx, 0, n, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
            }
            val outIdx = dec.dequeueOutputBuffer(info, 10_000L)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                rate = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (outIdx >= 0) {
                val buf = dec.getOutputBuffer(outIdx)!!
                val bytes = ByteArray(info.size)
                buf.position(info.offset)
                buf.get(bytes)
                pcm.write(bytes)
                dec.releaseOutputBuffer(outIdx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }
        dec.stop()
        dec.release()
        ex.release()
        val raw = pcm.toByteArray()
        val shorts = ShortArray(raw.size / 2)
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return Pcm(shorts, rate, channels)
    }

    private fun readWav(file: File): Pcm = RandomAccessFile(file, "r").use { raf ->
        val len = raf.length().toInt()
        val b = ByteArray(len)
        raf.readFully(b)
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        var channels: Short = 1
        var rate = 22050
        var dataStart = 44
        var dataLen = len - 44
        var pos = 12
        while (pos + 8 <= len) {
            val id = String(b, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            if (id == "fmt ") {
                channels = bb.getShort(pos + 10)
                rate = bb.getInt(pos + 12)
            }
            if (id == "data") {
                dataStart = pos + 8
                val declared = if (size <= 0) Long.MAX_VALUE else size.toLong()
                dataLen = minOf(declared, (len - dataStart).toLong()).toInt()
                break
            }
            pos += size + 8 + (size and 1)
        }
        val shorts = ShortArray(dataLen / 2)
        ByteBuffer.wrap(b, dataStart, dataLen).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        Pcm(shorts, rate, channels.toInt())
    }

    /**
     * 3.36: a finished soundtrack alone (voice, music, sound effects, loudness) as an .m4a, the length of the video:
     * the dubbed audio for another language. Audio only, so it is quick and never touches the picture.
     */
    fun writeSoundtrack(voice: File, plan: AudioMix.Plan, out: File) {
        val audio = encodeAudio(voice, plan)
        val tmp = File(out.parentFile, out.name + ".part")
        tmp.delete()
        val mux = android.media.MediaMuxer(tmp.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val track = mux.addTrack(audio.format)
            mux.start()
            val info = MediaCodec.BufferInfo()
            for (s in audio.samples) {
                info.set(0, s.data.size, s.ptsUs, s.flags)
                mux.writeSampleData(track, ByteBuffer.wrap(s.data), info)
            }
            mux.stop()
        } finally { runCatching { mux.release() } }
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
    }

    private fun encodeAudio(file: File, plan: AudioMix.Plan): EncodedAudio {
        val voice = decode(file)
        // Voice cleanup, music bed, whooshes and loudness, as one 48 kHz mono track.
        val data = AudioMix.mix(voice.data, voice.rate, voice.channels, plan)
        val pcm = Pcm(data, AudioMix.RATE, 1)
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, pcm.rate, pcm.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        val samples = ArrayList<Sample>()
        var outFormat: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var pos = 0
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) {
                val inIdx = enc.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val buf = enc.getInputBuffer(inIdx)!!
                    buf.clear()
                    val n = minOf(buf.capacity() / 2, minOf(data.size - pos, pcm.channels * 2048))
                    val pts = (pos / pcm.channels) * 1_000_000L / pcm.rate
                    if (n <= 0) {
                        enc.queueInputBuffer(inIdx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(data, pos, n)
                        enc.queueInputBuffer(inIdx, 0, n * 2, pts, 0)
                        pos += n
                    }
                }
            }
            val outIdx = enc.dequeueOutputBuffer(info, 10_000L)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                outFormat = enc.outputFormat
            } else if (outIdx >= 0) {
                val buf = enc.getOutputBuffer(outIdx)!!
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val bytes = ByteArray(info.size)
                    buf.position(info.offset)
                    buf.get(bytes)
                    samples.add(Sample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                }
                enc.releaseOutputBuffer(outIdx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }
        enc.stop()
        enc.release()
        return EncodedAudio(outFormat ?: throw RenderError("the audio encoder gave no format"), samples)
    }

    // ---- OpenGL: push each painted bitmap into the encoder's input surface ----

    private class Egl(surface: Surface) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: EGLContext
        private val eglSurface: EGLSurface

        init {
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize failed" }
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE
            )
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) && count[0] > 0) { "no EGL config" }
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "eglMakeCurrent failed" }
        }

        fun present(nanos: Long) {
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, nanos)
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }

        companion object {
            const val EGL_RECORDABLE_ANDROID = 0x3142
        }
    }

    /**
     * Draws frames with a hardware (GPU) canvas into a SurfaceTexture, then copies that texture to the
     * encoder's surface on this thread's EGL context. Checks a few frames for real picture content;
     * any problem throws, and the caller renders again on the CPU.
     */
    private class GpuFrames(private val painter: ScenePainter, private val w: Int, private val h: Int, private val scale: Float, private val fps: Int) {
        private val oes = OesDrawer()
        private val texture = android.graphics.SurfaceTexture(oes.tex).apply { setDefaultBufferSize(w, h) }
        private val looper = android.os.HandlerThread("gpu-frames").apply { start() }
        private val available = java.util.concurrent.Semaphore(0)
        private val input = Surface(texture)
        private val matrix = FloatArray(16)
        private val pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())

        init {
            texture.setOnFrameAvailableListener({ available.release() }, android.os.Handler(looper.looper))
        }

        fun frame(i: Int) {
            val c = input.lockHardwareCanvas()
            try {
                c.save()
                c.scale(scale, scale)
                painter.draw(c, i.toDouble() / fps, captions = true)
                c.restore()
            } finally {
                input.unlockCanvasAndPost(c)
            }
            if (!available.tryAcquire(15, java.util.concurrent.TimeUnit.SECONDS)) throw RenderError("the graphics chip did not deliver frame ${i + 1}")
            texture.updateTexImage()
            texture.getTransformMatrix(matrix)
            oes.draw(matrix, w, h)
            if (i == 3 || i % 300 == 150) check(i)
        }

        /** A frame with no picture at all (every sample pure black) means the GPU path is not working here. */
        private fun check(i: Int) {
            var content = false
            for ((fx, fy) in listOf(0.5f to 0.5f, 0.2f to 0.3f, 0.8f to 0.7f, 0.5f to 0.15f, 0.3f to 0.85f)) {
                pixel.clear()
                GLES20.glReadPixels((w * fx).toInt(), (h * fy).toInt(), 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel)
                val r = pixel.get(0).toInt() and 255; val g = pixel.get(1).toInt() and 255; val b = pixel.get(2).toInt() and 255
                if (r + g + b > 0) { content = true; break }
            }
            if (!content) throw RenderError("the graphics chip drew an empty frame ${i + 1}")
        }

        fun release() {
            runCatching { input.release() }
            runCatching { texture.release() }
            runCatching { looper.quitSafely() }
            runCatching { oes.release() }
        }
    }

    /** Draws an external (SurfaceTexture) texture over the whole viewport. */
    private class OesDrawer {
        private val program = GLES20.glCreateProgram()
        val tex: Int
        private val quad: FloatBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
        private val posLoc: Int
        private val texLoc: Int
        private val mtxLoc: Int

        init {
            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER,
                "uniform mat4 uTexMatrix; attribute vec4 aPos; attribute vec4 aTex; varying vec2 vTex;\nvoid main() { gl_Position = aPos; vTex = (uTexMatrix * aTex).xy; }"))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER,
                "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex;\nvoid main() { gl_FragColor = texture2D(uTex, vTex); }"))
            GLES20.glLinkProgram(program)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
            if (linked[0] == 0) throw RenderError("GPU shader did not link")
            posLoc = GLES20.glGetAttribLocation(program, "aPos")
            texLoc = GLES20.glGetAttribLocation(program, "aTex")
            mtxLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            tex = ids[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        private fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            return s
        }

        fun draw(m: FloatArray, w: Int, h: Int) {
            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
            GLES20.glUniformMatrix4fv(mtxLoc, 1, false, m, 0)
            quad.position(0)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(posLoc)
            quad.position(2)
            GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(texLoc)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
            GLES20.glDeleteProgram(program)
        }
    }

    private class TextureDrawer {
        private val program = GLES20.glCreateProgram()
        private val tex: Int
        private var uploaded = false
        private val quad: FloatBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f))
        private val posLoc: Int
        private val texLoc: Int

        init {
            GLES20.glAttachShader(
                program, shader(
                    GLES20.GL_VERTEX_SHADER,
                    "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex;\nvoid main() { gl_Position = aPos; vTex = aTex; }"
                )
            )
            GLES20.glAttachShader(
                program, shader(
                    GLES20.GL_FRAGMENT_SHADER,
                    "precision mediump float; varying vec2 vTex; uniform sampler2D uTex;\nvoid main() { gl_FragColor = texture2D(uTex, vTex); }"
                )
            )
            GLES20.glLinkProgram(program)
            posLoc = GLES20.glGetAttribLocation(program, "aPos")
            texLoc = GLES20.glGetAttribLocation(program, "aTex")
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            tex = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        private fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            return s
        }

        fun draw(bmp: Bitmap) {
            GLES20.glViewport(0, 0, bmp.width, bmp.height)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            if (uploaded) GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
            else {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
                uploaded = true
            }
            quad.position(0)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(posLoc)
            quad.position(2)
            GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(texLoc)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
            GLES20.glDeleteProgram(program)
        }
    }
}
