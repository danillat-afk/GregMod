package com.danil.gregmod;

public class TestP0Fixes {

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
        // 1. TAKE_FROM_FURNACE
        var f1 = GregCommandParser.parse("забери всё из печки");
        check("take furnace all",
                f1.action() == GregCommandParser.Action.TAKE_FROM_FURNACE && f1.amount() == 512 && f1.textA() == null,
                "got " + f1);

        var f2 = GregCommandParser.parse("достань железо из плавильни");
        check("take furnace iron",
                f2.action() == GregCommandParser.Action.TAKE_FROM_FURNACE && f2.textA() != null && f2.textA().contains("желез"),
                "got " + f2);

        var f3 = GregCommandParser.parse("вытащи 5 рыбы из коптильни");
        check("take smoker 5 fish",
                f3.action() == GregCommandParser.Action.TAKE_FROM_FURNACE && f3.amount() == 5 && f3.textA() != null && f3.textA().contains("рыб"),
                "got " + f3);

        var f4 = GregCommandParser.parse("выгрузи из печки");
        check("unload furnace not delivery chest",
                f4.action() == GregCommandParser.Action.TAKE_FROM_FURNACE,
                "got " + f4);

        // 2. TAKE_FROM_CHEST (and ensure DELIVERY_CHEST is preserved)
        var c1 = GregCommandParser.parse("возьми 16 досок из сундука");
        check("take chest 16 planks",
                c1.action() == GregCommandParser.Action.TAKE_FROM_CHEST && c1.amount() == 16 && c1.textA() != null && c1.textA().contains("дос"),
                "got " + c1);

        var c2 = GregCommandParser.parse("забери топор из сундука");
        check("take chest axe",
                c2.action() == GregCommandParser.Action.TAKE_FROM_CHEST && c2.textA() != null && c2.textA().contains("топор"),
                "got " + c2);

        var c3 = GregCommandParser.parse("положи вещи в сундук");
        check("put in chest stays DELIVERY_CHEST",
                c3.action() == GregCommandParser.Action.DELIVERY_CHEST,
                "got " + c3);

        // 3. BUILD_AREA material extraction
        var b1 = GregCommandParser.parse("сделай пол из досок");
        check("build floor planks",
                b1.action() == GregCommandParser.Action.BUILD_AREA && "FLOOR".equals(b1.textA()) && "досок".equals(b1.textB()),
                "got " + b1);

        var b2 = GregCommandParser.parse("построй стены из булыжника");
        check("build walls cobble",
                b2.action() == GregCommandParser.Action.BUILD_AREA && "WALLS".equals(b2.textA()) && "булыжника".equals(b2.textB()),
                "got " + b2);

        var b3 = GregCommandParser.parse("построй забор");
        check("build fence",
                b3.action() == GregCommandParser.Action.BUILD_AREA && "WALLS".equals(b3.textA()) && "FENCE".equals(b3.textB()),
                "got " + b3);

        // 4. EQUIP_ITEM hand hints
        var e1 = GregCommandParser.parse("достань щит");
        check("equip shield auto",
                e1.action() == GregCommandParser.Action.EQUIP_ITEM && "AUTO".equals(e1.textB()),
                "got " + e1);

        var e2 = GregCommandParser.parse("возьми щит в правую руку");
        check("equip shield mainhand",
                e2.action() == GregCommandParser.Action.EQUIP_ITEM && "MAINHAND".equals(e2.textB()),
                "got " + e2);

        var e3 = GregCommandParser.parse("возьми щит в левую руку");
        check("equip shield offhand",
                e3.action() == GregCommandParser.Action.EQUIP_ITEM && "OFFHAND".equals(e3.textB()),
                "got " + e3);

        // 5. Multi-step chain parsing
        var ch1 = GregCommandParser.parse("достань топор, потом сруби 5 берёзы, потом сложи в сундук");
        check("chain step 1 EQUIP_ITEM",
                ch1.action() == GregCommandParser.Action.EQUIP_ITEM && ch1.queuedCommand() != null,
                "got " + ch1);
        check("chain step 2 CHOP_WOOD",
                ch1.queuedCommand() != null
                        && ch1.queuedCommand().action() == GregCommandParser.Action.CHOP_WOOD
                        && ch1.queuedCommand().amount() == 5
                        && "birch".equals(ch1.queuedCommand().textA()),
                "got " + ch1.queuedCommand());
        check("chain step 3 DELIVERY_CHEST",
                ch1.queuedCommand() != null
                        && ch1.queuedCommand().queuedCommand() != null
                        && ch1.queuedCommand().queuedCommand().action() == GregCommandParser.Action.DELIVERY_CHEST,
                "got " + (ch1.queuedCommand() != null ? ch1.queuedCommand().queuedCommand() : null));

        // 6. Russian pluralization & wood names
        check("plural 1 log", "1 бревно".equals(GregSpeech.formatLogsRu(1)), "got " + GregSpeech.formatLogsRu(1));
        check("plural 2 logs", "2 бревна".equals(GregSpeech.formatLogsRu(2)), "got " + GregSpeech.formatLogsRu(2));
        check("plural 5 logs", "5 брёвен".equals(GregSpeech.formatLogsRu(5)), "got " + GregSpeech.formatLogsRu(5));
        check("plural 11 logs", "11 брёвен".equals(GregSpeech.formatLogsRu(11)), "got " + GregSpeech.formatLogsRu(11));
        check("plural 21 logs", "21 бревно".equals(GregSpeech.formatLogsRu(21)), "got " + GregSpeech.formatLogsRu(21));
        check("woodNameRu birch", "берёзу".equals(GregSpeech.woodNameRu("birch")), "got " + GregSpeech.woodNameRu("birch"));
        check("woodNameRu oak", "дуб".equals(GregSpeech.woodNameRu("oak")), "got " + GregSpeech.woodNameRu("oak"));
        check("isActionCommand TAKE_FROM_FURNACE",
                new GregCommandParser.ParsedCommand(GregCommandParser.Action.TAKE_FROM_FURNACE, 0).isActionCommand(),
                "expected true");
        check("isActionCommand TAKE_FROM_CHEST",
                new GregCommandParser.ParsedCommand(GregCommandParser.Action.TAKE_FROM_CHEST, 0).isActionCommand(),
                "expected true");

        System.out.println("TestP0Fixes: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
