import com.danil.gregmod.voice.GregVoiceAudio;

public class TestGregVoiceAudio {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] args) {
        // 1. 48k -> 16k downsampling (3:1 average, little-endian bytes)
        short[] frame48k = new short[960];
        for (int i = 0; i < frame48k.length; i += 3) {
            frame48k[i] = 300;
            frame48k[i + 1] = 600;
            frame48k[i + 2] = 900;
        }
        byte[] pcm16k = GregVoiceAudio.downsample48kTo16kPcmLe(frame48k);
        check("downsample byte length 960 -> 320 samples (640 bytes)", pcm16k.length == 640);
        short first = (short) (((pcm16k[1]) << 8) | (pcm16k[0] & 0xFF));
        check("downsample average (300+600+900)/3 == 600", first == 600);

        // Negative values & short array edge cases
        short[] neg = new short[]{-3000, -6000, -9000, 1234};
        byte[] negOut = GregVoiceAudio.downsample48kTo16kPcmLe(neg);
        check("downsample drops incomplete trailing triplet", negOut.length == 2);
        short negFirst = (short) (((negOut[1]) << 8) | (negOut[0] & 0xFF));
        check("downsample negative average == -6000", negFirst == -6000);
        check("downsample empty", GregVoiceAudio.downsample48kTo16kPcmLe(new short[2]).length == 0);
        check("downsample null", GregVoiceAudio.downsample48kTo16kPcmLe(null).length == 0);

        // 2. 24k -> 48k upsampling (1:2 linear interpolation)
        byte[] pcm24k = new byte[]{
                (byte) (1000 & 0xFF), (byte) ((1000 >>> 8) & 0xFF),
                (byte) (2000 & 0xFF), (byte) ((2000 >>> 8) & 0xFF),
                (byte) (4000 & 0xFF), (byte) ((4000 >>> 8) & 0xFF)
        };
        short[] up48k = GregVoiceAudio.upsample24kPcmLeTo48k(pcm24k);
        check("upsample length 3 -> 6", up48k.length == 6);
        check("upsample s0 == 1000", up48k[0] == 1000);
        check("upsample interp(1000,2000) == 1500", up48k[1] == 1500);
        check("upsample s2 == 2000", up48k[2] == 2000);
        check("upsample interp(2000,4000) == 3000", up48k[3] == 3000);
        check("upsample s4 == 4000", up48k[4] == 4000);
        check("upsample tail hold == 4000", up48k[5] == 4000);

        // 3. upsampleTo48k fallback for 48k and 16k
        short[] direct48k = GregVoiceAudio.upsampleTo48k(pcm24k, 48000);
        check("upsampleTo48k 48k passthrough length", direct48k.length == 3);
        check("upsampleTo48k 48k passthrough value", direct48k[1] == 2000);
        short[] from16k = GregVoiceAudio.upsampleTo48k(pcm24k, 16000);
        check("upsampleTo48k 16k length == 9", from16k.length == 9);
        check("upsampleTo48k 16k endpoints", from16k[0] == 1000 && from16k[8] == 4000);

        // 4. PcmFrameBuffer slicing, flush, clear (barge-in), and cap
        GregVoiceAudio.PcmFrameBuffer buf = new GregVoiceAudio.PcmFrameBuffer(3);
        short[] chunk = new short[1000];
        for (int i = 0; i < chunk.length; i++) chunk[i] = (short) (i + 1);
        buf.offer(chunk);
        check("buffer queued 1 full frame", buf.queuedFrames() == 1);
        check("buffer has pending tail", buf.hasPendingData());
        short[] f1 = buf.pollFrame();
        check("polled frame exact 960 samples", f1 != null && f1.length == 960);
        check("polled frame first/last", f1[0] == 1 && f1[959] == 960);
        check("poll empty before flush", buf.pollFrame() == null);

        buf.flush();
        check("flush creates 1 padded frame", buf.queuedFrames() == 1);
        short[] f2 = buf.pollFrame();
        check("flushed frame tail values", f2 != null && f2[0] == 961 && f2[39] == 1000 && f2[40] == 0 && f2[959] == 0);
        check("buffer completely empty after flush poll", !buf.hasPendingData());

        // Clear (barge-in)
        buf.offer(new short[2000]);
        check("buffer has 2 frames before clear", buf.queuedFrames() == 2);
        buf.clear();
        check("buffer empty after clear", buf.queuedFrames() == 0 && !buf.hasPendingData());

        // Max-frame cap (3)
        buf.offer(new short[960 * 5]);
        check("buffer capped at maxFrames=3", buf.queuedFrames() == 3);

        // 5. Streaming jitter buffer: prebuffer silence, underrun grace silence, markStreamEnd, timeout
        GregVoiceAudio.PcmFrameBuffer sbuf = new GregVoiceAudio.PcmFrameBuffer();
        long t0 = 10_000L;
        sbuf.offerStream(new short[960 * 2], t0); // less than PREBUFFER_FRAMES (5)
        short[] preSil = sbuf.pollFrameStreaming(t0 + 20);
        check("stream prebuffer returns silence before 5 frames", preSil != null && preSil.length == 960 && preSil[0] == 0);
        short[] realChunk = new short[960 * 4];
        for (int i = 0; i < realChunk.length; i++) realChunk[i] = 777;
        sbuf.offerStream(realChunk, t0 + 40);
        short[] firstReal = sbuf.pollFrameStreaming(t0 + 50);
        check("stream exits prebuffer and returns queued audio", firstReal != null && firstReal[0] == 0);
        for (int i = 0; i < 5; i++) sbuf.pollFrameStreaming(t0 + 60 + i * 20);
        short[] graceSil = sbuf.pollFrameStreaming(t0 + 200);
        check("stream underrun grace returns silence instead of null", graceSil != null && graceSil.length == 960 && graceSil[0] == 0);
        sbuf.touchStream(t0 + 1500);
        short[] touchedSil = sbuf.pollFrameStreaming(t0 + 2000);
        check("stream touchStream extends underrun grace", touchedSil != null && touchedSil.length == 960);
        short[] timedOut = sbuf.pollFrameStreaming(t0 + 1500 + GregVoiceAudio.PcmFrameBuffer.STREAM_UNDERRUN_GRACE_MS + 10);
        check("stream returns null after underrun grace timeout", timedOut == null);

        sbuf.offerStream(new short[]{123, 456}, t0 + 5000);
        sbuf.markStreamEnd();
        short[] endTail = sbuf.pollFrameStreaming(t0 + 5010);
        check("markStreamEnd flushes tail frame", endTail != null && endTail[0] == 123 && endTail[1] == 456 && endTail[2] == 0);
        check("markStreamEnd returns null immediately after tail", sbuf.pollFrameStreaming(t0 + 5030) == null);

        System.out.println("TestGregVoiceAudio: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
