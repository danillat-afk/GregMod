package com.danil.gregmod.voice;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Pure Java audio DSP & framing helpers for bridging Simple Voice Chat (48 kHz mono 16-bit PCM,
 * 960 samples per 20 ms frame) with Gemini Live (16 kHz input, 24 kHz output).
 */
public final class GregVoiceAudio {

    public static final int SVC_SAMPLE_RATE = 48000;
    public static final int SVC_FRAME_SAMPLES = 960;
    public static final int GEMINI_INPUT_RATE = 16000;
    public static final int GEMINI_OUTPUT_RATE = 24000;

    private GregVoiceAudio() {}

    /**
     * Downsamples 48 kHz mono signed 16-bit PCM to 16 kHz little-endian 16-bit PCM bytes (3:1 average).
     */
    public static byte[] downsample48kTo16kPcmLe(short[] pcm48k) {
        if (pcm48k == null || pcm48k.length < 3) {
            return new byte[0];
        }
        int outSamples = pcm48k.length / 3;
        byte[] out = new byte[outSamples * 2];
        for (int i = 0; i < outSamples; i++) {
            int base = i * 3;
            int avg = (pcm48k[base] + pcm48k[base + 1] + pcm48k[base + 2]) / 3;
            short sample = clampShort(avg);
            out[i * 2] = (byte) (sample & 0xFF);
            out[i * 2 + 1] = (byte) ((sample >>> 8) & 0xFF);
        }
        return out;
    }

    /**
     * Decodes 24 kHz little-endian 16-bit PCM bytes and upsamples to 48 kHz mono PCM (1:2 linear interpolation).
     */
    public static short[] upsample24kPcmLeTo48k(byte[] pcm24kLe) {
        if (pcm24kLe == null || pcm24kLe.length < 2) {
            return new short[0];
        }
        int inSamples = pcm24kLe.length / 2;
        short[] out = new short[inSamples * 2];
        for (int i = 0; i < inSamples; i++) {
            short cur = readPcm16Le(pcm24kLe, i * 2);
            short next = (i + 1 < inSamples) ? readPcm16Le(pcm24kLe, (i + 1) * 2) : cur;
            out[i * 2] = cur;
            out[i * 2 + 1] = clampShort((cur + next) / 2);
        }
        return out;
    }

    /**
     * Decodes little-endian 16-bit mono PCM bytes of the given sample rate and resamples to 48 kHz.
     */
    public static short[] upsampleTo48k(byte[] pcmLe, int sourceRate) {
        if (pcmLe == null || pcmLe.length < 2) {
            return new short[0];
        }
        int rate = sourceRate > 0 ? sourceRate : GEMINI_OUTPUT_RATE;
        if (rate == GEMINI_OUTPUT_RATE) {
            return upsample24kPcmLeTo48k(pcmLe);
        }
        int inSamples = pcmLe.length / 2;
        if (rate == SVC_SAMPLE_RATE) {
            short[] direct = new short[inSamples];
            for (int i = 0; i < inSamples; i++) {
                direct[i] = readPcm16Le(pcmLe, i * 2);
            }
            return direct;
        }
        int outSamples = Math.max(1, (int) Math.round(inSamples * (SVC_SAMPLE_RATE / (double) rate)));
        short[] out = new short[outSamples];
        if (inSamples == 1) {
            short only = readPcm16Le(pcmLe, 0);
            java.util.Arrays.fill(out, only);
            return out;
        }
        double step = (inSamples - 1) / (double) Math.max(1, outSamples - 1);
        for (int i = 0; i < outSamples; i++) {
            double pos = i * step;
            int idx = (int) pos;
            double frac = pos - idx;
            short s0 = readPcm16Le(pcmLe, idx * 2);
            short s1 = (idx + 1 < inSamples) ? readPcm16Le(pcmLe, (idx + 1) * 2) : s0;
            out[i] = clampShort((int) Math.round(s0 + (s1 - s0) * frac));
        }
        return out;
    }

    /**
     * Computes root-mean-square amplitude of signed 16-bit PCM samples (0.0 for silence/empty).
     */
    public static double computeRms(short[] samples) {
        if (samples == null || samples.length == 0) {
            return 0.0;
        }
        double sumSq = 0.0;
        for (short s : samples) {
            double v = s;
            sumSq += v * v;
        }
        return Math.sqrt(sumSq / samples.length);
    }

    private static short readPcm16Le(byte[] data, int offset) {
        int lo = data[offset] & 0xFF;
        int hi = data[offset + 1];
        return (short) ((hi << 8) | lo);
    }

    private static short clampShort(int v) {
        if (v > Short.MAX_VALUE) return Short.MAX_VALUE;
        if (v < Short.MIN_VALUE) return Short.MIN_VALUE;
        return (short) v;
    }

    /**
     * Thread-safe queue that slices variable-sized 48 kHz PCM chunks into exact 960-sample frames
     * expected by Simple Voice Chat's AudioPlayer.
     */
    public static final class PcmFrameBuffer {
        public static final int DEFAULT_MAX_FRAMES = 1500; // 30 seconds at 20 ms/frame
        public static final int PREBUFFER_FRAMES = 5; // 100 ms initial jitter buffer
        public static final long PREBUFFER_MAX_WAIT_MS = 350L;
        public static final long STREAM_UNDERRUN_GRACE_MS = 1800L;
        private static final short[] SILENCE_FRAME = new short[SVC_FRAME_SAMPLES];

        private final int maxFrames;
        private final Deque<short[]> frames = new ArrayDeque<>();
        private short[] tail = new short[SVC_FRAME_SAMPLES];
        private int tailLen = 0;
        private boolean streamActive = false;
        private boolean prebuffering = false;
        private long lastAudioOfferMs = 0L;

        public PcmFrameBuffer() {
            this(DEFAULT_MAX_FRAMES);
        }

        public PcmFrameBuffer(int maxFrames) {
            this.maxFrames = Math.max(1, maxFrames);
        }

        public synchronized void offer(short[] samples) {
            if (samples == null || samples.length == 0) {
                return;
            }
            int pos = 0;
            while (pos < samples.length) {
                int space = SVC_FRAME_SAMPLES - tailLen;
                int copy = Math.min(space, samples.length - pos);
                System.arraycopy(samples, pos, tail, tailLen, copy);
                tailLen += copy;
                pos += copy;
                if (tailLen == SVC_FRAME_SAMPLES) {
                    enqueueLocked(tail);
                    tail = new short[SVC_FRAME_SAMPLES];
                    tailLen = 0;
                }
            }
        }

        public synchronized void offerStream(short[] samples, long nowMs) {
            if (samples == null || samples.length == 0) {
                return;
            }
            if (!streamActive && frames.isEmpty() && tailLen == 0) {
                prebuffering = true;
            }
            offer(samples);
            streamActive = true;
            lastAudioOfferMs = nowMs;
            if (frames.size() >= PREBUFFER_FRAMES) {
                prebuffering = false;
            }
        }

        public synchronized void touchStream(long nowMs) {
            if (streamActive) {
                lastAudioOfferMs = nowMs;
            }
        }

        public synchronized void markStreamEnd() {
            flush();
            streamActive = false;
            prebuffering = false;
        }

        public synchronized void flush() {
            if (tailLen > 0) {
                enqueueLocked(tail);
                tail = new short[SVC_FRAME_SAMPLES];
                tailLen = 0;
            }
        }

        public synchronized short[] pollFrame() {
            return frames.pollFirst();
        }

        public synchronized short[] pollFrameStreaming(long nowMs) {
            if (prebuffering && streamActive) {
                if (frames.size() < PREBUFFER_FRAMES && (nowMs - lastAudioOfferMs) < PREBUFFER_MAX_WAIT_MS) {
                    return SILENCE_FRAME;
                }
                prebuffering = false;
            }
            if (!frames.isEmpty()) {
                return frames.pollFirst();
            }
            if (streamActive && (nowMs - lastAudioOfferMs) < STREAM_UNDERRUN_GRACE_MS) {
                return SILENCE_FRAME;
            }
            streamActive = false;
            prebuffering = false;
            return null;
        }

        public synchronized void clear() {
            frames.clear();
            tail = new short[SVC_FRAME_SAMPLES];
            tailLen = 0;
            streamActive = false;
            prebuffering = false;
            lastAudioOfferMs = 0L;
        }

        public synchronized int queuedFrames() {
            return frames.size();
        }

        public synchronized boolean hasPendingData() {
            return !frames.isEmpty() || tailLen > 0;
        }

        private void enqueueLocked(short[] frame) {
            while (frames.size() >= maxFrames) {
                frames.pollFirst();
            }
            frames.addLast(frame);
        }
    }
}
