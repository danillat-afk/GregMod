package com.danil.gregmod;

import com.danil.gregmod.voice.GregVoiceAudio;

public class TestP1Fixes {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond, String detail) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) {
        // 1. Expanded WHERE_ARE_WE phrases
        for (String phrase : new String[]{"ты где?", "где ты", "где грег", "куда пропал", "потерял тебя"}) {
            var c = GregCommandParser.parse(phrase);
            check("where are we: " + phrase,
                    c.action() == GregCommandParser.Action.CHAT_WHERE_ARE_WE,
                    "got " + c);
        }
        // Make sure CHECK_INVENTORY and CHAT_MEMORY_PLACES still win
        check("where diamonds stays CHECK_INVENTORY",
                GregCommandParser.parse("где мои алмазы").action() == GregCommandParser.Action.CHECK_INVENTORY,
                "got " + GregCommandParser.parse("где мои алмазы"));
        check("where died stays CHAT_MEMORY_PLACES",
                GregCommandParser.parse("где я умер").action() == GregCommandParser.Action.CHAT_MEMORY_PLACES,
                "got " + GregCommandParser.parse("где я умер"));

        // 2. RMS silence gate DSP math
        check("rms null", GregVoiceAudio.computeRms(null) == 0.0, "expected 0");
        check("rms empty", GregVoiceAudio.computeRms(new short[0]) == 0.0, "expected 0");
        check("rms silence", GregVoiceAudio.computeRms(new short[960]) == 0.0, "expected 0");
        short[] quiet = new short[960];
        for (int i = 0; i < quiet.length; i++) quiet[i] = (short) ((i % 2 == 0) ? 20 : -20);
        check("rms quiet noise below gate", GregVoiceAudio.computeRms(quiet) < 180.0,
                "got " + GregVoiceAudio.computeRms(quiet));
        short[] speech = new short[960];
        for (int i = 0; i < speech.length; i++) speech[i] = (short) (Math.sin(i * 0.1) * 2000.0);
        check("rms speech above gate", GregVoiceAudio.computeRms(speech) > 180.0,
                "got " + GregVoiceAudio.computeRms(speech));

        // 3. Tool broken gender-neutral & mineStairsBlocked
        for (int i = 0; i < 12; i++) {
            String msg = GregSpeech.toolBroken("Алмазная кирка");
            check("toolBroken no masculine mismatch",
                    !msg.contains("накрылся") && !msg.contains("Давай новый"),
                    "got " + msg);
        }
        String blocked = GregSpeech.mineStairsBlocked(57);
        check("mineStairsBlocked contains Y=57", blocked.contains("57"), "got " + blocked);

        // 4. Verify toolBroken/mineStairsBlocked and pure cardinal direction math mirrors GregEntity
        String[] dirs = {"север", "северо-восток", "восток", "юго-восток", "юг", "юго-запад", "запад", "северо-запад"};
        check("dir formula N", "север".equals(cardinalFormula(0, -20, dirs)), "got " + cardinalFormula(0, -20, dirs));
        check("dir formula S", "юг".equals(cardinalFormula(0, 20, dirs)), "got " + cardinalFormula(0, 20, dirs));
        check("dir formula E", "восток".equals(cardinalFormula(20, 0, dirs)), "got " + cardinalFormula(20, 0, dirs));
        check("dir formula W", "запад".equals(cardinalFormula(-20, 0, dirs)), "got " + cardinalFormula(-20, 0, dirs));
        check("dir formula NE", "северо-восток".equals(cardinalFormula(15, -15, dirs)), "got " + cardinalFormula(15, -15, dirs));
        check("dir formula SW", "юго-запад".equals(cardinalFormula(-15, 15, dirs)), "got " + cardinalFormula(-15, 15, dirs));

        System.out.println("TestP1Fixes: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static String cardinalFormula(double dx, double dz, String[] dirs) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) angle += 360.0;
        int idx = (int) (((angle + 22.5) % 360.0) / 45.0);
        return dirs[idx];
    }
}
