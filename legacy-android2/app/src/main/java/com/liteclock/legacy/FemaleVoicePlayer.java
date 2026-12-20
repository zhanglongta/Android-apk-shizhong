package com.liteclock.legacy;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline pre-recorded broadcast voice engine for Android 2.3 (API 9)+
 * supporting 4 distinct FVP2 IMA-ADPCM voice packs (~305-383 KB each, 69 clips @ 16 kHz mono):
 *   0 = 女主持人 (vp_female_host)
 *   1 = 男主持人 (vp_male_host)
 *   2 = 甜美女声 (vp_sweet_female)
 *   3 = 阳光男声 (vp_sunny_male)
 *
 * Uses phrase-aware gentle silence padding and natural broadcast comma pauses (no rushed overlap!)
 * streamed through a single AudioTrack with pure Java 7 WSOLA pitch-preserving speech rate control.
 */
public final class FemaleVoicePlayer {

    public static final String[] PACK_LABELS = {"女主持人", "男主持人", "甜美女声", "阳光男声"};
    public static final String[] FORMAT_LABELS = {
        "24小时简洁（现在是20点30分，今日天气晴，气温12度）",
        "12小时完整（含时段、日期、星期与天气气温）"
    };

    private static final int ID_CHIME = 0;
    private static final int ID_NOW = 1;
    private static final int ID_P_DAWN = 2;
    private static final int ID_P_MORNING = 3;
    private static final int ID_P_NOON = 4;
    private static final int ID_P_AFTERNOON = 5;
    private static final int ID_P_EVENING = 6;
    private static final int ID_H_BASE = 7; // 7..30 => 零点..二十三点
    private static final int ID_ZHENG = 31;
    private static final int ID_HALF = 32;
    private static final int ID_ZERO = 33;
    private static final int ID_TEN = 34;
    private static final int ID_TWENTY = 35;
    private static final int ID_THIRTY = 36;
    private static final int ID_FORTY = 37;
    private static final int ID_FIFTY = 38;
    private static final int ID_FEN = 39;
    private static final int ID_M_BASE = 40; // 40..48 => 一..九
    private static final int ID_TODAY = 49;
    private static final int ID_MONTH = 50;
    private static final int ID_DAY = 51;
    private static final int ID_W_BASE = 52; // 52..58 => 星期一..星期日
    private static final int ID_WX_SUNNY = 59;
    private static final int ID_WX_CLOUDY = 60;
    private static final int ID_WX_OVERCAST = 61;
    private static final int ID_WX_FOG = 62;
    private static final int ID_WX_RAIN = 63;
    private static final int ID_WX_SNOW = 64;
    private static final int ID_WX_THUNDER = 65;
    private static final int ID_WX_TEMP = 66;
    private static final int ID_WX_MINUS = 67;
    private static final int ID_WX_DEG = 68;

    private static final int PAUSE_AFTER_CHIME = 320;
    private static final int PAUSE_AFTER_NOW = 105;
    private static final int PAUSE_BETWEEN_WORDS = 50;
    private static final int PAUSE_INNER_DIGIT = 24;
    private static final int PAUSE_COMMA = 390;
    private static final int PAUSE_SHORT_CLAUSE = 260;

    private static final int[] STEP_TABLE = {
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
        34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143,
        157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658,
        724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
        3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    };

    private static final int[] INDEX_TABLE = {
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    };

    private static final Pattern TEMP_PATTERN = Pattern.compile("(-?\\d{1,2})\\s*°");

    private static int cachedHannSize = 0;
    private static float[] cachedHann = new float[0];

    private final Context appContext;
    private final AtomicInteger playToken = new AtomicInteger(0);
    private volatile int cachedPackResId = 0;
    private volatile VoicePack cachedPack;
    private volatile AudioTrack activeTrack;

    private static final class ClipSpec {
        final int clipId;
        final int pauseBeforeMs;

        ClipSpec(int clipId, int pauseBeforeMs) {
            this.clipId = clipId;
            this.pauseBeforeMs = pauseBeforeMs;
        }
    }

    private static final class VoicePack {
        final int sampleRate;
        final int[] offsets;
        final int[] numSamples;
        final int[] byteLengths;
        final byte[] data;

        VoicePack(int sampleRate, int[] offsets, int[] numSamples, int[] byteLengths, byte[] data) {
            this.sampleRate = sampleRate;
            this.offsets = offsets;
            this.numSamples = numSamples;
            this.byteLengths = byteLengths;
            this.data = data;
        }

        short[] decodeClip(int clipId) {
            if (clipId < 0 || clipId >= numSamples.length) return new short[0];
            int total = numSamples[clipId];
            int start = offsets[clipId];
            int byteLen = byteLengths[clipId];
            short[] out = new short[total];
            int predictor = 0;
            int stepIndex = 0;
            int outPos = 0;
            for (int i = 0; i < byteLen && outPos < total; i++) {
                int b = data[start + i] & 0xFF;
                for (int shift = 0; shift <= 4; shift += 4) {
                    if (outPos >= total) break;
                    int code = (b >>> shift) & 0x0F;
                    int step = STEP_TABLE[stepIndex];
                    int vpdiff = step >>> 3;
                    if ((code & 4) != 0) vpdiff += step;
                    if ((code & 2) != 0) vpdiff += step >>> 1;
                    if ((code & 1) != 0) vpdiff += step >>> 2;
                    predictor = ((code & 8) != 0) ? (predictor - vpdiff) : (predictor + vpdiff);
                    if (predictor > 32767) predictor = 32767;
                    else if (predictor < -32768) predictor = -32768;
                    stepIndex += INDEX_TABLE[code];
                    if (stepIndex < 0) stepIndex = 0;
                    else if (stepIndex > 88) stepIndex = 88;
                    out[outPos++] = (short) predictor;
                }
            }
            return out;
        }
    }

    public FemaleVoicePlayer(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private static int rawResForPack(int packIdx) {
        switch (packIdx) {
            case 1: return R.raw.vp_male_host;
            case 2: return R.raw.vp_sweet_female;
            case 3: return R.raw.vp_sunny_male;
            default: return R.raw.vp_female_host;
        }
    }

    public boolean speakTime(Calendar cal, String weatherText, int packIdx, boolean concise24h, float speechRate, boolean includeChimeIntro) {
        final List<ClipSpec> sequence = buildClipSequence(cal, weatherText, concise24h, includeChimeIntro);
        if (sequence.isEmpty()) return false;
        final float rate = clamp(speechRate, 0.75f, 1.5f);
        final int resId = rawResForPack(packIdx);
        final int token = playToken.incrementAndGet();
        stopActiveTrack();

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    VoicePack pack = getOrLoadPack(resId);
                    if (pack == null || token != playToken.get()) return;
                    short[] pcm = synthesizeSentence(pack, sequence, rate);
                    if (pcm.length == 0 || token != playToken.get()) return;
                    streamPcm(pcm, pack.sampleRate, token);
                } catch (Exception ignored) {
                    // Fail safely without disturbing clock display
                }
            }
        }, "broadcast-voice-legacy");
        t.setDaemon(true);
        t.start();
        return true;
    }

    private VoicePack getOrLoadPack(int resId) {
        VoicePack cached = cachedPack;
        if (cached != null && cachedPackResId == resId) return cached;
        synchronized (this) {
            if (cachedPack != null && cachedPackResId == resId) return cachedPack;
            InputStream in = null;
            try {
                in = appContext.getResources().openRawResource(resId);
                byte[] bytes = readAllBytes(in);
                VoicePack parsed = parsePack(bytes);
                if (parsed != null) {
                    cachedPackResId = resId;
                    cachedPack = parsed;
                }
                return parsed;
            } catch (Exception e) {
                return null;
            } finally {
                if (in != null) {
                    try { in.close(); } catch (Exception ignored) {}
                }
            }
        }
    }

    private static byte[] readAllBytes(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(360000);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static VoicePack parsePack(byte[] bytes) {
        if (bytes == null || bytes.length < 12) return null;
        if (bytes[0] != 'F' || bytes[1] != 'V' || bytes[2] != 'P' || bytes[3] != '2') return null;
        int sampleRate = readIntLE(bytes, 4);
        int count = readIntLE(bytes, 8);
        if (count <= 0 || bytes.length < 12 + count * 12) return null;
        int[] offsets = new int[count];
        int[] numSamples = new int[count];
        int[] byteLengths = new int[count];
        int pos = 12;
        for (int i = 0; i < count; i++) {
            offsets[i] = readIntLE(bytes, pos);
            numSamples[i] = readIntLE(bytes, pos + 4);
            byteLengths[i] = readIntLE(bytes, pos + 8);
            pos += 12;
        }
        return new VoicePack(sampleRate, offsets, numSamples, byteLengths, bytes);
    }

    private short[] synthesizeSentence(VoicePack pack, List<ClipSpec> sequence, float rate) {
        int sr = pack.sampleRate;
        List<short[]> decoded = new ArrayList<short[]>(sequence.size());
        int[] pauseSamples = new int[sequence.size()];
        int totalEstimate = 0;

        for (int i = 0; i < sequence.size(); i++) {
            ClipSpec spec = sequence.get(i);
            short[] raw = pack.decodeClip(spec.clipId);
            short[] proc;
            if (spec.clipId != ID_CHIME && Math.abs(rate - 1.0f) >= 0.03f) {
                proc = wsolaStretch(raw, sr, rate);
            } else {
                proc = raw;
            }
            decoded.add(proc);
            int scaledMs = 0;
            if (spec.pauseBeforeMs > 0) {
                float factor = (spec.pauseBeforeMs >= 240)
                    ? clamp(rate, 0.85f, 1.28f)
                    : clamp(rate, 0.80f, 1.35f);
                scaledMs = Math.round(spec.pauseBeforeMs / factor);
            }
            int ps = (sr * scaledMs) / 1000;
            pauseSamples[i] = ps;
            totalEstimate += proc.length + ps;
        }

        short[] out = new short[totalEstimate + 64];
        int cursor = 0;
        for (int i = 0; i < decoded.size(); i++) {
            short[] clip = decoded.get(i);
            if (clip.length == 0) continue;
            cursor += pauseSamples[i];
            if (cursor + clip.length > out.length) break;
            System.arraycopy(clip, 0, out, cursor, clip.length);
            cursor += clip.length;
        }
        if (cursor == out.length) return out;
        short[] trimmed = new short[cursor];
        System.arraycopy(out, 0, trimmed, 0, cursor);
        return trimmed;
    }

    private short[] wsolaStretch(short[] input, int sampleRate, float speed) {
        int winSize = Math.max(256, Math.round(sampleRate * 0.040f));
        if (input.length < winSize * 2) return input;
        int hopOut = winSize / 2;
        float hopInNom = hopOut * speed;
        int maxSearch = Math.round(sampleRate * 0.008f);
        float[] hann = getHannWindow(winSize);

        int estFrames = Math.max(1, (int) ((input.length - winSize) / hopInNom)) + 2;
        float[] out = new float[(estFrames + 2) * hopOut + winSize];

        float inPos = 0f;
        int prevTailPos = 0;
        int outPos = 0;

        while (true) {
            int nom = Math.round(inPos);
            if (nom + winSize >= input.length) break;
            int bestOffset;
            if (outPos == 0) {
                bestOffset = nom;
            } else {
                int lo = Math.max(0, nom - maxSearch);
                int hi = Math.min(input.length - winSize - 1, nom + maxSearch);
                bestOffset = findBestOffset(input, prevTailPos, lo, hi, hopOut);
            }
            for (int i = 0; i < winSize; i++) {
                out[outPos + i] += input[bestOffset + i] * hann[i];
            }
            prevTailPos = bestOffset + hopOut;
            outPos += hopOut;
            inPos += hopInNom;
        }

        int finalLen = Math.min(out.length, outPos + hopOut);
        short[] result = new short[finalLen];
        int fi = Math.min(finalLen / 6, Math.round(sampleRate * 0.008f));
        int fo = Math.min(finalLen / 6, Math.round(sampleRate * 0.016f));
        for (int i = 0; i < finalLen; i++) {
            float v = out[i];
            if (i < fi) {
                v *= 0.5f - 0.5f * (float) Math.cos(Math.PI * i / fi);
            } else if (i >= finalLen - fo) {
                int rem = finalLen - 1 - i;
                v *= 0.5f - 0.5f * (float) Math.cos(Math.PI * rem / fo);
            }
            int iv = Math.round(v);
            if (iv > 32767) iv = 32767;
            else if (iv < -32767) iv = -32767;
            result[i] = (short) iv;
        }
        return result;
    }

    private static int findBestOffset(short[] input, int refStart, int lo, int hi, int len) {
        int bestPos = lo;
        float bestScore = -1f;
        for (int cand = lo; cand <= hi; cand += 2) {
            float num = 0f;
            float denA = 0f;
            float denB = 0f;
            for (int i = 0; i < len; i += 2) {
                float a = input[refStart + i];
                float b = input[cand + i];
                num += a * b;
                denA += a * a;
                denB += b * b;
            }
            float score = (denA > 1f && denB > 1f) ? (num / (float) Math.sqrt(denA * denB)) : 0f;
            if (score > bestScore) {
                bestScore = score;
                bestPos = cand;
            }
        }
        return bestPos;
    }

    private void streamPcm(short[] pcm, int sampleRate, int token) {
        int minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        );
        if (minBuf < sampleRate / 2) minBuf = sampleRate / 2;

        AudioTrack track = null;
        try {
            track = new AudioTrack(
                AudioManager.STREAM_MUSIC,
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf,
                AudioTrack.MODE_STREAM
            );
            activeTrack = track;
            track.play();
            int chunk = 2048;
            int offset = 0;
            while (offset < pcm.length && token == playToken.get()) {
                int toWrite = Math.min(chunk, pcm.length - offset);
                int written = track.write(pcm, offset, toWrite);
                if (written <= 0) break;
                offset += written;
            }
            if (token == playToken.get()) {
                long tailMs = ((long) (minBuf / 2) * 1000L) / sampleRate;
                if (tailMs < 80L) tailMs = 80L;
                else if (tailMs > 280L) tailMs = 280L;
                try { Thread.sleep(tailMs); } catch (InterruptedException ignored) {}
            }
        } catch (Exception ignored) {
        } finally {
            if (track != null) {
                try {
                    if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop();
                    }
                } catch (Exception ignored) {}
                try { track.release(); } catch (Exception ignored) {}
                if (activeTrack == track) activeTrack = null;
            }
        }
    }

    public void stop() {
        playToken.incrementAndGet();
        stopActiveTrack();
    }

    public void release() {
        stop();
    }

    private void stopActiveTrack() {
        AudioTrack t = activeTrack;
        if (t == null) return;
        activeTrack = null;
        try { t.pause(); } catch (Exception ignored) {}
        try { t.flush(); } catch (Exception ignored) {}
        try { t.stop(); } catch (Exception ignored) {}
    }

    private static float[] getHannWindow(int size) {
        if (cachedHannSize == size) return cachedHann;
        float[] w = new float[size];
        for (int i = 0; i < size; i++) {
            w[i] = 0.5f - 0.5f * (float) Math.cos(2.0 * Math.PI * i / size);
        }
        cachedHannSize = size;
        cachedHann = w;
        return w;
    }

    private static int readIntLE(byte[] b, int offset) {
        return (b[offset] & 0xFF)
            | ((b[offset + 1] & 0xFF) << 8)
            | ((b[offset + 2] & 0xFF) << 16)
            | ((b[offset + 3] & 0xFF) << 24);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static int digitClipId(int digit) {
        return digit == 0 ? ID_ZERO : (ID_M_BASE + (digit - 1));
    }

    private static List<ClipSpec> buildClipSequence(Calendar cal, String weatherText, boolean concise24h, boolean includeChimeIntro) {
        List<ClipSpec> out = new ArrayList<ClipSpec>(26);
        if (includeChimeIntro) {
            out.add(new ClipSpec(ID_CHIME, 0));
            out.add(new ClipSpec(ID_NOW, PAUSE_AFTER_CHIME));
        } else {
            out.add(new ClipSpec(ID_NOW, 0));
        }

        int h24 = Math.max(0, Math.min(23, cal.get(Calendar.HOUR_OF_DAY)));
        int minute = Math.max(0, Math.min(59, cal.get(Calendar.MINUTE)));

        if (concise24h) {
            out.add(new ClipSpec(ID_H_BASE + h24, PAUSE_AFTER_NOW));
            if (minute == 0) {
                out.add(new ClipSpec(ID_ZHENG, PAUSE_BETWEEN_WORDS));
            } else if (minute < 10) {
                out.add(new ClipSpec(ID_ZERO, PAUSE_BETWEEN_WORDS));
                out.add(new ClipSpec(digitClipId(minute), PAUSE_INNER_DIGIT));
                out.add(new ClipSpec(ID_FEN, PAUSE_INNER_DIGIT));
            } else {
                appendChineseNumber(out, minute, PAUSE_BETWEEN_WORDS);
                out.add(new ClipSpec(ID_FEN, PAUSE_INNER_DIGIT));
            }
        } else {
            int periodId;
            if (h24 <= 5) periodId = ID_P_DAWN;
            else if (h24 <= 11) periodId = ID_P_MORNING;
            else if (h24 == 12) periodId = ID_P_NOON;
            else if (h24 <= 17) periodId = ID_P_AFTERNOON;
            else periodId = ID_P_EVENING;
            out.add(new ClipSpec(periodId, PAUSE_AFTER_NOW));

            int h12 = (h24 == 0) ? 12 : (h24 > 12 ? h24 - 12 : h24);
            out.add(new ClipSpec(ID_H_BASE + h12, PAUSE_BETWEEN_WORDS));
            if (minute == 0) {
                out.add(new ClipSpec(ID_ZHENG, PAUSE_BETWEEN_WORDS));
            } else if (minute == 30) {
                out.add(new ClipSpec(ID_HALF, PAUSE_BETWEEN_WORDS));
            } else if (minute < 10) {
                out.add(new ClipSpec(ID_ZERO, PAUSE_BETWEEN_WORDS));
                out.add(new ClipSpec(digitClipId(minute), PAUSE_INNER_DIGIT));
                out.add(new ClipSpec(ID_FEN, PAUSE_INNER_DIGIT));
            } else {
                appendChineseNumber(out, minute, PAUSE_BETWEEN_WORDS);
                out.add(new ClipSpec(ID_FEN, PAUSE_INNER_DIGIT));
            }

            int month = cal.get(Calendar.MONTH) + 1;
            int day = cal.get(Calendar.DAY_OF_MONTH);
            int dow = cal.get(Calendar.DAY_OF_WEEK);
            out.add(new ClipSpec(ID_TODAY, PAUSE_COMMA));
            appendChineseNumber(out, month, 70);
            out.add(new ClipSpec(ID_MONTH, PAUSE_INNER_DIGIT));
            appendChineseNumber(out, day, PAUSE_BETWEEN_WORDS);
            out.add(new ClipSpec(ID_DAY, PAUSE_INNER_DIGIT));
            if (dow >= 1 && dow <= 7) {
                int wIdx = (dow == Calendar.SUNDAY) ? 6 : (dow - 2);
                out.add(new ClipSpec(ID_W_BASE + wIdx, PAUSE_SHORT_CLAUSE));
            }
        }

        if (weatherText != null && weatherText.length() > 0 && !weatherText.contains("点击")) {
            int wxId = weatherConditionId(weatherText);
            Integer temp = extractTemp(weatherText);
            out.add(new ClipSpec(wxId, PAUSE_COMMA));
            if (temp != null) {
                out.add(new ClipSpec(ID_WX_TEMP, PAUSE_COMMA));
                int tVal = temp.intValue();
                if (tVal < 0) out.add(new ClipSpec(ID_WX_MINUS, PAUSE_BETWEEN_WORDS));
                appendChineseNumber(out, Math.min(99, Math.abs(tVal)), tVal < 0 ? PAUSE_INNER_DIGIT : PAUSE_BETWEEN_WORDS);
                out.add(new ClipSpec(ID_WX_DEG, PAUSE_INNER_DIGIT));
            }
        }
        return out;
    }

    private static void appendChineseNumber(List<ClipSpec> out, int value, int firstPauseMs) {
        int n = Math.max(0, Math.min(99, value));
        if (n < 10) {
            out.add(new ClipSpec(digitClipId(n), firstPauseMs));
        } else if (n == 10) {
            out.add(new ClipSpec(ID_TEN, firstPauseMs));
        } else if (n < 20) {
            out.add(new ClipSpec(ID_TEN, firstPauseMs));
            out.add(new ClipSpec(digitClipId(n - 10), PAUSE_INNER_DIGIT));
        } else if (n <= 59) {
            int tensClip;
            int t = n / 10;
            if (t == 2) tensClip = ID_TWENTY;
            else if (t == 3) tensClip = ID_THIRTY;
            else if (t == 4) tensClip = ID_FORTY;
            else tensClip = ID_FIFTY;
            out.add(new ClipSpec(tensClip, firstPauseMs));
            if (n % 10 != 0) {
                out.add(new ClipSpec(digitClipId(n % 10), PAUSE_INNER_DIGIT));
            }
        } else if (n % 10 == 0) {
            out.add(new ClipSpec(digitClipId(n / 10), firstPauseMs));
            out.add(new ClipSpec(ID_TEN, PAUSE_INNER_DIGIT));
        } else {
            out.add(new ClipSpec(digitClipId(n / 10), firstPauseMs));
            out.add(new ClipSpec(ID_TEN, PAUSE_INNER_DIGIT));
            out.add(new ClipSpec(digitClipId(n % 10), PAUSE_INNER_DIGIT));
        }
    }

    private static int weatherConditionId(String text) {
        if (text.contains("雷")) return ID_WX_THUNDER;
        if (text.contains("雪")) return ID_WX_SNOW;
        if (text.contains("雨")) return ID_WX_RAIN;
        if (text.contains("雾")) return ID_WX_FOG;
        if (text.contains("阴")) return ID_WX_OVERCAST;
        if (text.contains("云")) return ID_WX_CLOUDY;
        return ID_WX_SUNNY;
    }

    private static Integer extractTemp(String text) {
        Matcher m = TEMP_PATTERN.matcher(text);
        if (m.find()) {
            try {
                return Integer.valueOf(Integer.parseInt(m.group(1)));
            } catch (Exception ignored) {}
        }
        return null;
    }
}
