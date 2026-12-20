package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.R
import com.example.data.AnnounceFormat
import com.example.data.CachedWeather
import com.example.data.VoicePackOption
import java.io.InputStream
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Offline pre-recorded broadcast voice engine supporting 4 distinct FVP2 IMA-ADPCM voice packs
 * (~305-383 KB each, 69 phrase-trimmed clips @ 16 kHz mono):
 *   - 女主持人 (vp_female_host)
 *   - 男主持人 (vp_male_host)
 *   - 甜美女声 (vp_sweet_female)
 *   - 阳光男声 (vp_sunny_male)
 *
 * Uses phrase-aware gentle silence padding and natural broadcast comma pauses (no rushed overlap!)
 * streamed through a single AudioTrack with fast pitch-preserving WSOLA speech rate control.
 */
class FemaleVoicePlayer(context: Context) {

    private val appContext = context.applicationContext
    private val playToken = AtomicInteger(0)

    @Volatile
    private var cachedPackResId: Int = 0

    @Volatile
    private var cachedPack: VoicePack? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    private data class ClipSpec(val clipId: Int, val pauseBeforeMs: Int)

    private class VoicePack(
        val sampleRate: Int,
        val offsets: IntArray,
        val numSamples: IntArray,
        val byteLengths: IntArray,
        val data: ByteArray,
    ) {
        fun decodeClip(clipId: Int): ShortArray {
            if (clipId < 0 || clipId >= numSamples.size) return ShortArray(0)
            val total = numSamples[clipId]
            val start = offsets[clipId]
            val byteLen = byteLengths[clipId]
            val out = ShortArray(total)
            var predictor = 0
            var stepIndex = 0
            var outPos = 0
            var i = 0
            while (i < byteLen && outPos < total) {
                val b = data[start + i].toInt() and 0xFF
                for (shift in 0..4 step 4) {
                    if (outPos >= total) break
                    val code = (b ushr shift) and 0x0F
                    val step = STEP_TABLE[stepIndex]
                    var vpdiff = step ushr 3
                    if ((code and 4) != 0) vpdiff += step
                    if ((code and 2) != 0) vpdiff += step ushr 1
                    if ((code and 1) != 0) vpdiff += step ushr 2
                    predictor = if ((code and 8) != 0) predictor - vpdiff else predictor + vpdiff
                    if (predictor > 32767) predictor = 32767
                    else if (predictor < -32768) predictor = -32768
                    stepIndex += INDEX_TABLE[code]
                    if (stepIndex < 0) stepIndex = 0
                    else if (stepIndex > 88) stepIndex = 88
                    out[outPos++] = predictor.toShort()
                }
                i++
            }
            return out
        }
    }

    fun speakTime(
        calendar: Calendar,
        weather: CachedWeather?,
        voicePackOption: VoicePackOption = VoicePackOption.FEMALE_HOST,
        announceFormat: AnnounceFormat = AnnounceFormat.CONCISE_24H,
        speechRate: Float = 1.0f,
        includeChimeIntro: Boolean = true,
    ): Boolean {
        val sequence = buildClipSequence(calendar, weather, announceFormat, includeChimeIntro)
        if (sequence.isEmpty()) return false
        val rate = speechRate.coerceIn(0.75f, 1.5f)
        val resId = rawResFor(voicePackOption)
        val token = playToken.incrementAndGet()
        stopActiveTrack()

        Thread({
            try {
                val pack = getOrLoadPack(resId) ?: return@Thread
                if (token != playToken.get()) return@Thread

                val pcm = synthesizeSentence(pack, sequence, rate)
                if (pcm.isEmpty() || token != playToken.get()) return@Thread

                streamPcm(pcm, pack.sampleRate, token)
            } catch (_: Exception) {
                // Keep UI & ticker completely safe if audio track fails
            }
        }, "broadcast-voice-player").apply {
            isDaemon = true
            start()
        }
        return true
    }

    private fun getOrLoadPack(resId: Int): VoicePack? {
        val current = cachedPack
        if (current != null && cachedPackResId == resId) return current
        synchronized(this) {
            if (cachedPack != null && cachedPackResId == resId) return cachedPack
            return try {
                appContext.resources.openRawResource(resId).use { raw ->
                    loadPackFromStream(raw)
                }?.also {
                    cachedPackResId = resId
                    cachedPack = it
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun loadPackFromStream(stream: InputStream): VoicePack? {
        val bytes = stream.readBytes()
        if (bytes.size < 12) return null
        if (bytes[0] != 'F'.code.toByte() || bytes[1] != 'V'.code.toByte() ||
            bytes[2] != 'P'.code.toByte() || bytes[3] != '2'.code.toByte()
        ) return null

        val sampleRate = readIntLE(bytes, 4)
        val count = readIntLE(bytes, 8)
        if (count <= 0 || bytes.size < 12 + count * 12) return null

        val offsets = IntArray(count)
        val numSamples = IntArray(count)
        val byteLengths = IntArray(count)
        var pos = 12
        for (i in 0 until count) {
            offsets[i] = readIntLE(bytes, pos)
            numSamples[i] = readIntLE(bytes, pos + 4)
            byteLengths[i] = readIntLE(bytes, pos + 8)
            pos += 12
        }
        return VoicePack(sampleRate, offsets, numSamples, byteLengths, bytes)
    }

    private fun synthesizeSentence(
        pack: VoicePack,
        sequence: List<ClipSpec>,
        rate: Float,
    ): ShortArray {
        val sr = pack.sampleRate
        val decodedClips = ArrayList<ShortArray>(sequence.size)
        val pauseSamplesList = IntArray(sequence.size)

        var totalEstimate = 0
        for (i in sequence.indices) {
            val spec = sequence[i]
            val raw = pack.decodeClip(spec.clipId)
            // Keep chime at natural musical pitch & tempo
            val processed = if (spec.clipId != ID_CHIME && abs(rate - 1.0f) >= 0.03f) {
                wsolaStretch(raw, sr, rate)
            } else {
                raw
            }
            decodedClips.add(processed)
            // Preserve crisp comma pauses gently scaled with speed
            val scaledPauseMs = if (spec.pauseBeforeMs > 0) {
                val factor = if (spec.pauseBeforeMs >= 240) {
                    // Comma/sentence pauses stay clearly relaxed
                    rate.coerceIn(0.85f, 1.28f)
                } else {
                    rate.coerceIn(0.80f, 1.35f)
                }
                (spec.pauseBeforeMs / factor).roundToInt()
            } else {
                0
            }
            val pauseSamps = (sr * scaledPauseMs) / 1000
            pauseSamplesList[i] = pauseSamps
            totalEstimate += processed.size + pauseSamps
        }

        // Pure sequential concatenation — every clip has baked-in gentle fade-in/out & natural tail,
        // so zero overlap ensures syllables are never rushed or swallowed.
        val out = ShortArray(totalEstimate + 64)
        var cursor = 0
        for (i in decodedClips.indices) {
            val clip = decodedClips[i]
            if (clip.isEmpty()) continue
            cursor += pauseSamplesList[i]
            if (cursor + clip.size > out.size) break
            System.arraycopy(clip, 0, out, cursor, clip.size)
            cursor += clip.size
        }
        return if (cursor == out.size) out else out.copyOf(cursor)
    }

    private fun wsolaStretch(input: ShortArray, sampleRate: Int, speed: Float): ShortArray {
        val winSize = (sampleRate * 0.040f).roundToInt().coerceAtLeast(256)
        if (input.size < winSize * 2) return input
        val hopOut = winSize / 2
        val hopInNom = hopOut * speed
        val maxSearch = (sampleRate * 0.008f).roundToInt()
        val hann = getHannWindow(winSize)

        val estOutFrames = ((input.size - winSize) / hopInNom).toInt().coerceAtLeast(1) + 2
        val out = FloatArray((estOutFrames + 2) * hopOut + winSize)

        var inPos = 0f
        var prevTailPos = 0
        var outPos = 0

        while (true) {
            val nom = inPos.roundToInt()
            if (nom + winSize >= input.size) break

            val bestOffset = if (outPos == 0) {
                nom
            } else {
                val lo = (nom - maxSearch).coerceAtLeast(0)
                val hi = (nom + maxSearch).coerceAtMost(input.size - winSize - 1)
                findBestOffset(input, prevTailPos, lo, hi, hopOut)
            }

            for (i in 0 until winSize) {
                out[outPos + i] += input[bestOffset + i] * hann[i]
            }
            prevTailPos = bestOffset + hopOut
            outPos += hopOut
            inPos += hopInNom
        }

        val finalLen = (outPos + hopOut).coerceAtMost(out.size)
        val result = ShortArray(finalLen)
        val fi = minOf(finalLen / 6, (sampleRate * 0.008f).roundToInt())
        val fo = minOf(finalLen / 6, (sampleRate * 0.016f).roundToInt())
        for (i in 0 until finalLen) {
            var v = out[i]
            if (i < fi) {
                v *= (0.5f - 0.5f * cos(PI * i / fi).toFloat())
            } else if (i >= finalLen - fo) {
                val rem = finalLen - 1 - i
                v *= (0.5f - 0.5f * cos(PI * rem / fo).toFloat())
            }
            result[i] = v.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return result
    }

    private fun findBestOffset(
        input: ShortArray,
        refStart: Int,
        lo: Int,
        hi: Int,
        len: Int,
    ): Int {
        var bestPos = lo
        var bestScore = -1f
        var cand = lo
        while (cand <= hi) {
            var num = 0f
            var denA = 0f
            var denB = 0f
            var i = 0
            while (i < len) {
                val a = input[refStart + i].toFloat()
                val b = input[cand + i].toFloat()
                num += a * b
                denA += a * a
                denB += b * b
                i += 2
            }
            val score = if (denA > 1f && denB > 1f) num / sqrt(denA * denB) else 0f
            if (score > bestScore) {
                bestScore = score
                bestPos = cand
            }
            cand += 2
        }
        return bestPos
    }

    private fun streamPcm(pcm: ShortArray, sampleRate: Int, token: Int) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRate / 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        try {
            track.play()
            val chunk = 2048
            var offset = 0
            while (offset < pcm.size && token == playToken.get()) {
                val toWrite = minOf(chunk, pcm.size - offset)
                val written = track.write(pcm, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            if (token == playToken.get()) {
                val tailMs = ((minBuf / 2).toLong() * 1000L / sampleRate).coerceIn(80L, 280L)
                Thread.sleep(tailMs)
            }
        } finally {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
            }
            runCatching { track.release() }
            if (activeTrack === track) activeTrack = null
        }
    }

    fun stop() {
        playToken.incrementAndGet()
        stopActiveTrack()
    }

    private fun stopActiveTrack() {
        val t = activeTrack ?: return
        activeTrack = null
        runCatching {
            t.pause()
            t.flush()
            t.stop()
        }
    }

    fun release() {
        stop()
    }

    companion object {
        // Exact FVP2 clip indices (69 clips per voice pack)
        private const val ID_CHIME = 0
        private const val ID_NOW = 1
        private const val ID_P_DAWN = 2
        private const val ID_P_MORNING = 3
        private const val ID_P_NOON = 4
        private const val ID_P_AFTERNOON = 5
        private const val ID_P_EVENING = 6
        private const val ID_H_BASE = 7 // 7..30 => 零点..二十三点
        private const val ID_ZHENG = 31
        private const val ID_HALF = 32
        private const val ID_ZERO = 33
        private const val ID_TEN = 34
        private const val ID_TWENTY = 35
        private const val ID_THIRTY = 36
        private const val ID_FORTY = 37
        private const val ID_FIFTY = 38
        private const val ID_FEN = 39
        private const val ID_M_BASE = 40 // 40..48 => 一..九
        private const val ID_TODAY = 49
        private const val ID_MONTH = 50
        private const val ID_DAY = 51
        private const val ID_W_BASE = 52 // 52..58 => 星期一..星期日
        private const val ID_WX_SUNNY = 59
        private const val ID_WX_CLOUDY = 60
        private const val ID_WX_OVERCAST = 61
        private const val ID_WX_FOG = 62
        private const val ID_WX_RAIN = 63
        private const val ID_WX_SNOW = 64
        private const val ID_WX_THUNDER = 65
        private const val ID_WX_TEMP = 66
        private const val ID_WX_MINUS = 67
        private const val ID_WX_DEG = 68

        // Natural broadcast pauses (milliseconds)
        private const val PAUSE_AFTER_CHIME = 320
        private const val PAUSE_AFTER_NOW = 105
        private const val PAUSE_BETWEEN_WORDS = 50
        private const val PAUSE_INNER_DIGIT = 24
        private const val PAUSE_COMMA = 390
        private const val PAUSE_SHORT_CLAUSE = 260

        private val STEP_TABLE = intArrayOf(
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
            34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143,
            157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658,
            724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
            3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
            15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
        )

        private val INDEX_TABLE = intArrayOf(
            -1, -1, -1, -1, 2, 4, 6, 8,
            -1, -1, -1, -1, 2, 4, 6, 8,
        )

        private var cachedHannSize = 0
        private var cachedHann: FloatArray = FloatArray(0)

        private fun rawResFor(option: VoicePackOption): Int = when (option) {
            VoicePackOption.FEMALE_HOST -> R.raw.vp_female_host
            VoicePackOption.MALE_HOST -> R.raw.vp_male_host
            VoicePackOption.SWEET_FEMALE -> R.raw.vp_sweet_female
            VoicePackOption.SUNNY_MALE -> R.raw.vp_sunny_male
        }

        private fun getHannWindow(size: Int): FloatArray {
            if (cachedHannSize == size) return cachedHann
            val w = FloatArray(size)
            for (i in 0 until size) {
                w[i] = 0.5f - 0.5f * cos(2.0 * PI * i / size).toFloat()
            }
            cachedHannSize = size
            cachedHann = w
            return w
        }

        private fun readIntLE(b: ByteArray, offset: Int): Int {
            return (b[offset].toInt() and 0xFF) or
                ((b[offset + 1].toInt() and 0xFF) shl 8) or
                ((b[offset + 2].toInt() and 0xFF) shl 16) or
                ((b[offset + 3].toInt() and 0xFF) shl 24)
        }

        private fun digitClipId(digit: Int): Int = if (digit == 0) ID_ZERO else ID_M_BASE + (digit - 1)

        private fun buildClipSequence(
            calendar: Calendar,
            weather: CachedWeather?,
            format: AnnounceFormat,
            includeChimeIntro: Boolean,
        ): List<ClipSpec> {
            val out = ArrayList<ClipSpec>(26)
            if (includeChimeIntro) {
                out.add(ClipSpec(ID_CHIME, 0))
                out.add(ClipSpec(ID_NOW, PAUSE_AFTER_CHIME))
            } else {
                out.add(ClipSpec(ID_NOW, 0))
            }

            val hour24 = calendar.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            val minute = calendar.get(Calendar.MINUTE).coerceIn(0, 59)

            if (format == AnnounceFormat.CONCISE_24H) {
                // "现在是20点30分，今日天气晴，气温12度。"
                out.add(ClipSpec(ID_H_BASE + hour24, PAUSE_AFTER_NOW))
                when (minute) {
                    0 -> out.add(ClipSpec(ID_ZHENG, PAUSE_BETWEEN_WORDS))
                    in 1..9 -> {
                        out.add(ClipSpec(ID_ZERO, PAUSE_BETWEEN_WORDS))
                        out.add(ClipSpec(digitClipId(minute), PAUSE_INNER_DIGIT))
                        out.add(ClipSpec(ID_FEN, PAUSE_INNER_DIGIT))
                    }
                    else -> {
                        appendChineseNumber(out, minute, firstPauseMs = PAUSE_BETWEEN_WORDS)
                        out.add(ClipSpec(ID_FEN, PAUSE_INNER_DIGIT))
                    }
                }
            } else {
                // "现在是晚上8点半，今天是12月19日，星期六，今日天气晴，气温12度。"
                val periodId = when (hour24) {
                    in 0..5 -> ID_P_DAWN
                    in 6..11 -> ID_P_MORNING
                    12 -> ID_P_NOON
                    in 13..17 -> ID_P_AFTERNOON
                    else -> ID_P_EVENING
                }
                out.add(ClipSpec(periodId, PAUSE_AFTER_NOW))
                val hour12 = when {
                    hour24 == 0 -> 12
                    hour24 > 12 -> hour24 - 12
                    else -> hour24
                }
                out.add(ClipSpec(ID_H_BASE + hour12, PAUSE_BETWEEN_WORDS))
                when (minute) {
                    0 -> out.add(ClipSpec(ID_ZHENG, PAUSE_BETWEEN_WORDS))
                    30 -> out.add(ClipSpec(ID_HALF, PAUSE_BETWEEN_WORDS))
                    in 1..9 -> {
                        out.add(ClipSpec(ID_ZERO, PAUSE_BETWEEN_WORDS))
                        out.add(ClipSpec(digitClipId(minute), PAUSE_INNER_DIGIT))
                        out.add(ClipSpec(ID_FEN, PAUSE_INNER_DIGIT))
                    }
                    else -> {
                        appendChineseNumber(out, minute, firstPauseMs = PAUSE_BETWEEN_WORDS)
                        out.add(ClipSpec(ID_FEN, PAUSE_INNER_DIGIT))
                    }
                }

                val month = calendar.get(Calendar.MONTH) + 1
                val day = calendar.get(Calendar.DAY_OF_MONTH)
                val dow = calendar.get(Calendar.DAY_OF_WEEK)
                out.add(ClipSpec(ID_TODAY, PAUSE_COMMA))
                appendChineseNumber(out, month, firstPauseMs = 70)
                out.add(ClipSpec(ID_MONTH, PAUSE_INNER_DIGIT))
                appendChineseNumber(out, day, firstPauseMs = PAUSE_BETWEEN_WORDS)
                out.add(ClipSpec(ID_DAY, PAUSE_INNER_DIGIT))
                if (dow in 1..7) {
                    val wIdx = if (dow == Calendar.SUNDAY) 6 else (dow - 2)
                    out.add(ClipSpec(ID_W_BASE + wIdx, PAUSE_SHORT_CLAUSE))
                }
            }

            // Weather & temperature clause with natural comma pause
            weather?.let { w ->
                val wxId = weatherConditionId(w.conditionText)
                out.add(ClipSpec(wxId, PAUSE_COMMA))
                out.add(ClipSpec(ID_WX_TEMP, PAUSE_COMMA))
                if (w.tempC < 0) out.add(ClipSpec(ID_WX_MINUS, PAUSE_BETWEEN_WORDS))
                appendChineseNumber(
                    out,
                    abs(w.tempC).coerceIn(0, 99),
                    firstPauseMs = if (w.tempC < 0) PAUSE_INNER_DIGIT else PAUSE_BETWEEN_WORDS,
                )
                out.add(ClipSpec(ID_WX_DEG, PAUSE_INNER_DIGIT))
            }
            return out
        }

        private fun appendChineseNumber(out: MutableList<ClipSpec>, value: Int, firstPauseMs: Int) {
            val n = value.coerceIn(0, 99)
            when {
                n < 10 -> out.add(ClipSpec(digitClipId(n), firstPauseMs))
                n == 10 -> out.add(ClipSpec(ID_TEN, firstPauseMs))
                n < 20 -> {
                    out.add(ClipSpec(ID_TEN, firstPauseMs))
                    out.add(ClipSpec(digitClipId(n - 10), PAUSE_INNER_DIGIT))
                }
                n in 20..59 -> {
                    val tensClip = when (n / 10) {
                        2 -> ID_TWENTY
                        3 -> ID_THIRTY
                        4 -> ID_FORTY
                        else -> ID_FIFTY
                    }
                    out.add(ClipSpec(tensClip, firstPauseMs))
                    if (n % 10 != 0) {
                        out.add(ClipSpec(digitClipId(n % 10), PAUSE_INNER_DIGIT))
                    }
                }
                n % 10 == 0 -> {
                    out.add(ClipSpec(digitClipId(n / 10), firstPauseMs))
                    out.add(ClipSpec(ID_TEN, PAUSE_INNER_DIGIT))
                }
                else -> {
                    out.add(ClipSpec(digitClipId(n / 10), firstPauseMs))
                    out.add(ClipSpec(ID_TEN, PAUSE_INNER_DIGIT))
                    out.add(ClipSpec(digitClipId(n % 10), PAUSE_INNER_DIGIT))
                }
            }
        }

        private fun weatherConditionId(conditionText: String): Int = when {
            conditionText.contains("雷") -> ID_WX_THUNDER
            conditionText.contains("雪") -> ID_WX_SNOW
            conditionText.contains("雨") -> ID_WX_RAIN
            conditionText.contains("雾") -> ID_WX_FOG
            conditionText.contains("阴") -> ID_WX_OVERCAST
            conditionText.contains("云") -> ID_WX_CLOUDY
            else -> ID_WX_SUNNY
        }
    }
}
