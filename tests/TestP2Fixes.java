package com.danil.gregmod;

public class TestP2Fixes {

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
        // 1. Plain block mining parser
        var s1 = GregCommandParser.parse("добудь 32 камня");
        check("mine 32 stone",
                s1.action() == GregCommandParser.Action.MINE_ORE && s1.amount() == 32 && "STONE".equals(s1.textA()),
                "got " + s1);

        var s2 = GregCommandParser.parse("накопай 16 земли");
        check("mine 16 dirt",
                s2.action() == GregCommandParser.Action.MINE_ORE && s2.amount() == 16 && "DIRT".equals(s2.textA()),
                "got " + s2);

        var s3 = GregCommandParser.parse("принеси 20 песка");
        check("mine 20 sand",
                s3.action() == GregCommandParser.Action.MINE_ORE && s3.amount() == 20 && "SAND".equals(s3.textA()),
                "got " + s3);

        var s4 = GregCommandParser.parse("добудь сланца");
        check("mine deepslate",
                s4.action() == GregCommandParser.Action.MINE_ORE && "DEEPSLATE".equals(s4.textA()),
                "got " + s4);

        var s5 = GregCommandParser.parse("накопай гравия");
        check("mine gravel",
                s5.action() == GregCommandParser.Action.MINE_ORE && "GRAVEL".equals(s5.textA()),
                "got " + s5);

        var s6 = GregCommandParser.parse("добудь глины");
        check("mine clay",
                s6.action() == GregCommandParser.Action.MINE_ORE && "CLAY".equals(s6.textA()),
                "got " + s6);

        var s7 = GregCommandParser.parse("добудь 64 булыжника");
        check("mine 64 cobble -> STONE",
                s7.action() == GregCommandParser.Action.MINE_ORE && s7.amount() == 64 && "STONE".equals(s7.textA()),
                "got " + s7);

        // 2. Non-conflict checks
        check("stone pickaxe is not MINE_ORE",
                GregCommandParser.parse("возьми каменную кирку в руки").action() == GregCommandParser.Action.EQUIP_ITEM,
                "got " + GregCommandParser.parse("возьми каменную кирку в руки"));

        check("pickup from ground is not DIRT",
                GregCommandParser.parse("подбери с земли").action() == GregCommandParser.Action.PRONOUN_PICKUP,
                "got " + GregCommandParser.parse("подбери с земли"));

        check("build floor of stone stays BUILD_AREA",
                GregCommandParser.parse("сделай пол из камня").action() == GregCommandParser.Action.BUILD_AREA,
                "got " + GregCommandParser.parse("сделай пол из камня"));

        check("dig underground is not DIRT",
                !"DIRT".equals(GregCommandParser.parse("копай под землю").textA()),
                "got " + GregCommandParser.parse("копай под землю"));

        check("drop dirt stays DROP_ITEM",
                GregCommandParser.parse("выкинь землю").action() == GregCommandParser.Action.DROP_ITEM,
                "got " + GregCommandParser.parse("выкинь землю"));

        System.out.println("TestP2Fixes: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
