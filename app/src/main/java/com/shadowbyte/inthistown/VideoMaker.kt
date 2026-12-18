package com.shadowbyte.inthistown

import android.content.Context
import android.graphics.*
import android.media.*
import android.os.Build
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

private data class Encoded(val bytes: ByteArray, val pts: Long, val flags: Int)
private data class TrackResult(val format: MediaFormat, val samples: List<Encoded>)
private data class WavData(val pcm: ByteArray, val sampleRate: Int, val channels: Int, val bits: Int)

object VideoMaker {
    private const val W = 540
    private const val H = 960
    private const val FPS = 18
    private const val SCENE_SECONDS = 3

    fun render(context: Context, story: Story, wav: File, output: File, update: (String) -> Unit) {
        val wavData = readWavPcm(wav)
        val pcm = normalizePcm(wavData)
        val voiceSeconds = pcm.size.toDouble() / (22050.0 * 2.0)
        val duration = min(30, max(story.scenes.size * 2.5, voiceSeconds + 0.8).toInt().coerceAtLeast(1))
        val video = encodeVideo(story, duration) { update("Rendering frames ${it}%...") }
        update("Preparing voice track...")
        val audio = encodeAudio(pcm)
        update("Combining video and narration...")
        mux(video, audio, output)
    }

    private fun encodeVideo(story: Story, duration: Int, progress: (Int) -> Unit): TrackResult {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val samples = mutableListOf<Encoded>()
        var outputFormat: MediaFormat? = null
        val totalFrames = duration * FPS
        val info = MediaCodec.BufferInfo()
        var frame = 0
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) {
                val inputIndex = codec.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    val input = codec.getInputBuffer(inputIndex)!!
                    if (frame < totalFrames) {
                        val sceneFrames = max(1, totalFrames / story.scenes.size)
                        val sceneIndex = min(story.scenes.lastIndex, frame / sceneFrames)
                        val local = (frame % sceneFrames).toFloat() / sceneFrames
                        val bitmap = drawFrame(story, sceneIndex, local, frame)
                        input.clear()
                        input.put(toNv12(bitmap))
                        bitmap.recycle()
                        codec.queueInputBuffer(inputIndex, 0, input.position(), frame * 1_000_000L / FPS, 0)
                        frame++
                        if (frame % 18 == 0) progress(frame * 100 / totalFrames)
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, 0, frame * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    }
                }
            }
            val outIndex = codec.dequeueOutputBuffer(info, 10_000)
            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                outIndex >= 0 -> {
                    val out = codec.getOutputBuffer(outIndex)
                    if (out != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val bytes = ByteArray(info.size)
                        out.position(info.offset); out.limit(info.offset + info.size); out.get(bytes)
                        samples.add(Encoded(bytes, info.presentationTimeUs, info.flags))
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    codec.releaseOutputBuffer(outIndex, false)
                }
            }
        }
        codec.stop(); codec.release()
        return TrackResult(outputFormat ?: throw IllegalStateException("Video encoder did not produce a format"), samples)
    }

    private fun drawFrame(story: Story, index: Int, progress: Float, frame: Int): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val palettes = arrayOf(
            intArrayOf(0xFF79B9D5.toInt(), 0xFF386B86.toInt(), 0xFFFFC56E.toInt()),
            intArrayOf(0xFFB18BD5.toInt(), 0xFF554B85.toInt(), 0xFFFFB2C7.toInt()),
            intArrayOf(0xFF85C8A1.toInt(), 0xFF397B67.toInt(), 0xFFFFD477.toInt()),
            intArrayOf(0xFFE6A27D.toInt(), 0xFF915C56.toInt(), 0xFFFFD4A2.toInt()),
            intArrayOf(0xFF7185C9.toInt(), 0xFF333D70.toInt(), 0xFFF5C66B.toInt()),
            intArrayOf(0xFF91B8C8.toInt(), 0xFF4D687C.toInt(), 0xFFE8B58D.toInt())
        )
        val p = palettes[story.palette % palettes.size]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val sky = LinearGradient(0f, 0f, 0f, H.toFloat(), p[0], p[1], Shader.TileMode.CLAMP)
        paint.shader = sky; c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint); paint.shader = null
        paint.color = 0x55FFFFFF; c.drawCircle(440f, 140f, 62f, paint)
        // distant skyline
        for (i in 0..5) {
            val x = i * 105f - 18f
            val h = 170f + ((i * 73 + story.palette * 29) % 150)
            paint.color = if (i % 2 == 0) 0xFF45546B.toInt() else 0xFF59647A.toInt()
            c.drawRect(x, 650f - h, x + 90f, 650f, paint)
            paint.color = 0xFFFFE6A0.toInt()
            for (wy in 0..2) for (wx in 0..1) c.drawRect(x + 16 + wx * 34, 670f - h + wy * 42, x + 29 + wx * 34, 690f - h + wy * 42, paint)
        }
        // street and sidewalk
        paint.color = 0xFF343B4B.toInt(); c.drawRect(0f, 650f, W.toFloat(), H.toFloat(), paint)
        paint.color = 0xFFB9B5A8.toInt(); c.drawRect(0f, 650f, W.toFloat(), 680f, paint)
        paint.color = 0xFFFFD978.toInt(); for (i in 0..4) c.drawRect(i * 130f + 10, 800f, i * 130f + 70, 808f, paint)
        // main house
        paint.color = 0xFFF0D1A3.toInt(); c.drawRect(55f, 430f, 270f, 650f, paint)
        paint.color = p[2]; val roof = Path().apply { moveTo(35f, 435f); lineTo(160f, 320f); lineTo(290f, 435f); close() }; c.drawPath(roof, paint)
        paint.color = 0xFF5A3D37.toInt(); c.drawRect(135f, 535f, 190f, 650f, paint)
        paint.color = 0xFF9ED7E8.toInt(); c.drawRect(75f, 475f, 120f, 520f, paint); c.drawRect(205f, 475f, 250f, 520f, paint)
        // trees
        for (i in 0..2) {
            val x = 335f + i * 82f
            paint.color = 0xFF684A37.toInt(); c.drawRect(x + 22, 570f, x + 42, 675f, paint)
            paint.color = if (i % 2 == 0) 0xFF4E9868.toInt() else 0xFF65A875.toInt(); c.drawCircle(x + 32, 550f, 52f, paint)
        }
        // character movement
        val bob = kotlin.math.sin(progress * Math.PI * 2).toFloat() * 7f
        drawCharacter(c, 285f + progress * 34f, 600f + bob, 0xFF2E354C.toInt(), 0xFFF2B78E.toInt(), story.hero)
        drawCharacter(c, 405f - progress * 20f, 610f - bob, 0xFFB44E69.toInt(), 0xFF9C654D.toInt(), story.friend)
        // cinematic story card
        paint.color = 0xAA101322.toInt(); c.drawRoundRect(26f, 70f, 514f, 250f, 28f, 28f, paint)
        paint.color = p[2]; paint.textSize = 21f; paint.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        c.drawText(story.scenes[index].beat, 52f, 118f, paint)
        paint.color = Color.WHITE; paint.textSize = 28f
        drawWrapped(c, story.scenes[index].caption, 52f, 165f, 430f, paint, 36f)
        // vignette overlay
        paint.shader = RadialGradient(W / 2f, H / 2f, 760f, intArrayOf(0x00000000, 0x44000000), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint); paint.shader = null
        return bmp
    }

    private fun drawCharacter(c: Canvas, x: Float, y: Float, shirt: Int, skin: Int, name: String) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x55000000; c.drawOval(x - 30, y + 38, x + 32, y + 53, p)
        p.color = shirt; c.drawRect(x - 24, y - 8, x + 24, y + 38, p)
        p.color = skin; c.drawRect(x - 20, y - 60, x + 20, y - 20, p)
        p.color = 0xFF332B2B.toInt(); c.drawRect(x - 20, y - 67, x + 20, y - 58, p)
        p.color = Color.WHITE; c.drawCircle(x - 8, y - 43, 3f, p); c.drawCircle(x + 8, y - 43, 3f, p)
        p.color = 0xFF252525.toInt(); c.drawCircle(x - 8, y - 43, 1.5f, p); c.drawCircle(x + 8, y - 43, 1.5f, p)
        p.color = 0xFF253047.toInt(); c.drawRect(x - 19, y + 38, x - 3, y + 78, p); c.drawRect(x + 4, y + 38, x + 20, y + 78, p)
        p.color = Color.WHITE; p.textSize = 14f; p.typeface = Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.CENTER
        c.drawText(name, x, y - 82, p)
    }

    private fun drawWrapped(c: Canvas, text: String, x: Float, y: Float, width: Float, p: Paint, lineHeight: Float) {
        val words = text.split(" "); var line = ""; var yy = y
        for (word in words) {
            val test = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(test) > width) { c.drawText(line, x, yy, p); yy += lineHeight; line = word } else line = test
        }
        if (line.isNotEmpty()) c.drawText(line, x, yy, p)
    }

    private fun toNv12(bitmap: Bitmap): ByteArray {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h); bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = ByteArray(w * h * 3 / 2); var yIndex = 0; var uvIndex = w * h
        for (row in 0 until h) for (col in 0 until w) {
            val c = pixels[row * w + col]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            val yy = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
            out[yIndex++] = yy.toByte()
            if (row % 2 == 0 && col % 2 == 0) {
                val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                out[uvIndex++] = u.toByte(); out[uvIndex++] = v.toByte()
            }
        }
        return out
    }

    private fun readWavPcm(file: File): WavData {
        val bytes = file.readBytes()
        if (bytes.size < 44) throw IllegalStateException("Voice file is empty")
        fun u16(i: Int) = (bytes[i].toInt() and 255) or ((bytes[i + 1].toInt() and 255) shl 8)
        fun u32(i: Int) = u16(i) or (u16(i + 2) shl 16)
        val channels = u16(22).coerceAtLeast(1)
        val sampleRate = u32(24).coerceAtLeast(8000)
        val bits = u16(34)
        if (bits != 16) throw IllegalStateException("This phone's speech engine produced an unsupported WAV format ($bits-bit).")
        var offset = 12
        while (offset + 8 < bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = u32(offset + 4)
            if (id == "data") return WavData(bytes.copyOfRange(offset + 8, min(bytes.size, offset + 8 + size)), sampleRate, channels, bits)
            offset += 8 + size
        }
        throw IllegalStateException("Speech audio has no WAV data chunk")
    }

    private fun normalizePcm(wav: WavData): ByteArray {
        val input = wav.pcm
        val frames = input.size / (2 * wav.channels)
        val mono = ShortArray(frames)
        for (i in 0 until frames) {
            var sum = 0
            for (ch in 0 until wav.channels) {
                val at = (i * wav.channels + ch) * 2
                sum += ((input[at].toInt() and 255) or (input[at + 1].toInt() shl 8)).toShort().toInt()
            }
            mono[i] = (sum / wav.channels).coerceIn(-32768, 32767).toShort()
        }
        val outFrames = (frames.toDouble() * 22050.0 / wav.sampleRate).toInt().coerceAtLeast(1)
        val out = ByteArray(outFrames * 2)
        for (i in 0 until outFrames) {
            val src = min(frames - 1, (i.toDouble() * wav.sampleRate / 22050.0).toInt())
            val value = mono[src].toInt()
            out[i * 2] = value.toByte(); out[i * 2 + 1] = (value shr 8).toByte()
        }
        return out
    }

    private fun encodeAudio(pcm: ByteArray): TrackResult {
        val sampleRate = 22050
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start()
        val samples = mutableListOf<Encoded>(); val info = MediaCodec.BufferInfo(); var inputOffset = 0; var inputDone = false; var outputDone = false; var outFormat: MediaFormat? = null
        val bytesPerSecond = sampleRate * 2
        while (!outputDone) {
            if (!inputDone) {
                val idx = codec.dequeueInputBuffer(10000)
                if (idx >= 0) {
                    val input = codec.getInputBuffer(idx)!!; input.clear()
                    if (inputOffset < pcm.size) {
                        val count = min(input.remaining(), pcm.size - inputOffset); input.put(pcm, inputOffset, count)
                        val pts = inputOffset.toLong() * 1_000_000L / bytesPerSecond
                        codec.queueInputBuffer(idx, 0, count, pts, 0); inputOffset += count
                    } else {
                        codec.queueInputBuffer(idx, 0, 0, pcm.size.toLong() * 1_000_000L / bytesPerSecond, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true
                    }
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 10000)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outFormat = codec.outputFormat
                outIdx >= 0 -> {
                    val out = codec.getOutputBuffer(outIdx)
                    if (out != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val data = ByteArray(info.size); out.position(info.offset); out.limit(info.offset + info.size); out.get(data)
                        samples.add(Encoded(data, info.presentationTimeUs, info.flags))
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }
        }
        codec.stop(); codec.release()
        return TrackResult(outFormat ?: throw IllegalStateException("Audio encoder did not produce a format"), samples)
    }

    private fun mux(video: TrackResult, audio: TrackResult, output: File) {
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val vTrack = muxer.addTrack(video.format); val aTrack = muxer.addTrack(audio.format); muxer.start()
        data class Item(val track: Int, val sample: Encoded)
        val all = (video.samples.map { Item(vTrack, it) } + audio.samples.map { Item(aTrack, it) }).sortedBy { it.sample.pts }
        for (item in all) {
            val data = ByteBuffer.wrap(item.sample.bytes)
            val info = MediaCodec.BufferInfo().apply { set(0, item.sample.bytes.size, item.sample.pts, item.sample.flags) }
            muxer.writeSampleData(item.track, data, info)
        }
        muxer.stop(); muxer.release()
    }
}
