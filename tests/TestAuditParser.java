package com.danil.gregmod;

public class TestAuditParser {

    private static int passed = 0;
    private static int failed = 0;

    private static void expect(String input, GregCommandParser.Action expected) {
        GregCommandParser.ParsedCommand cmd = GregCommandParser.parse(input);
        if (cmd.action() == expected) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: \"" + input + "\" expected " + expected + " but got " + cmd.action());
        }
    }

    private static void expectNot(String input, GregCommandParser.Action forbidden) {
        GregCommandParser.ParsedCommand cmd = GregCommandParser.parse(input);
        if (cmd.action() != forbidden) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: \"" + input + "\" must NOT be " + forbidden);
        }
    }

    private static void expectDeliveryAnswer(String input, GregCommandParser.Action expected) {
        GregCommandParser.Action act = GregCommandParser.parseDeliveryAnswer(input);
        if (act == expected) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: deliveryAnswer(\"" + input + "\") expected " + expected + " but got " + act);
        }
    }

    private static void check(String name, boolean cond, String detail) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) {
        // 1. Audit fix: bare "у себя" must NOT trigger DELIVERY_KEEP in normal chat
        expectNot("глянь у себя в рюкзаке", GregCommandParser.Action.DELIVERY_KEEP);
        expect("глянь у себя в рюкзаке", GregCommandParser.Action.UNKNOWN);
        expectNot("что у себя есть?", GregCommandParser.Action.DELIVERY_KEEP);
        expect("что у себя есть?", GregCommandParser.Action.CHAT_QUESTION);
        expect("оставь у себя", GregCommandParser.Action.DELIVERY_KEEP);
        expect("собирай у себя", GregCommandParser.Action.DELIVERY_KEEP);
        expect("держи себе", GregCommandParser.Action.DELIVERY_KEEP);
        // Delivery prompt answer still accepts "у себя"
        expectDeliveryAnswer("у себя", GregCommandParser.Action.DELIVERY_KEEP);
        expectDeliveryAnswer("в сундук", GregCommandParser.Action.DELIVERY_CHEST);
        expectDeliveryAnswer("мне", GregCommandParser.Action.DELIVERY_OWNER);

        // 2. 2-task queue and single command after it
        GregCommandParser.ParsedCommand q = GregCommandParser.parse("грег наруби 16 дерева а потом домой");
        check("queue first action", q.action() == GregCommandParser.Action.CHOP_WOOD && q.amount() == 16,
                "got " + q.action() + " amount=" + q.amount());
        check("queue second action", q.queuedCommand() != null && q.queuedCommand().action() == GregCommandParser.Action.GO_HOME,
                "got queued=" + q.queuedCommand());

        GregCommandParser.ParsedCommand after = GregCommandParser.parse("сложи в сундук");
        check("single action after queue",
                after.action() == GregCommandParser.Action.DELIVERY_CHEST
                        && after.isActionCommand()
                        && after.queuedCommand() == null,
                "got " + after);

        GregCommandParser.ParsedCommand followAfter = GregCommandParser.parse("иди за мной");
        check("single follow after queue",
                followAfter.action() == GregCommandParser.Action.FOLLOW
                        && followAfter.isActionCommand()
                        && followAfter.queuedCommand() == null,
                "got " + followAfter);

        // 3. Priority invariants
        expect("грег иди нахуй", GregCommandParser.Action.CHAT_INSULT);
        expect("положи сюда", GregCommandParser.Action.DELIVERY_CHEST);
        expect("куда пойдем?", GregCommandParser.Action.CHAT_WHAT_TO_DO);
        expect("поставь факел", GregCommandParser.Action.PLACE_TORCH);
        expectNot("есть ли у тебя факелы?", GregCommandParser.Action.TORCHES_ON);
        expectNot("есть ли у тебя факелы?", GregCommandParser.Action.PLACE_TORCH);

        // 4. Tightened substring false-positive regressions
        expectNot("мне плохо", GregCommandParser.Action.CHAT_INSULT);
        expectNot("у тебя рюкзак пустой?", GregCommandParser.Action.STAY);
        expectNot("на улице дождик идет?", GregCommandParser.Action.STAY);
        expectNot("почему в доме темно?", GregCommandParser.Action.GO_HOME);
        expectNot("отпусти меня", GregCommandParser.Action.TELEPORT);
        expectNot("видишь алмазы?", GregCommandParser.Action.FOLLOW);
        expectNot("что ты недавно делал?", GregCommandParser.Action.CHAT_FOOD);
        expectNot("покажи что есть?", GregCommandParser.Action.CHAT_GOODBYE);
        expectNot("что в сундуке?", GregCommandParser.Action.DELIVERY_CHEST);
        expectNot("что в печке?", GregCommandParser.Action.SMELT);
        expectNot("забей на это все", GregCommandParser.Action.GUARD);

        // 5. Positive checks for the tightened real commands
        expect("грег лох", GregCommandParser.Action.CHAT_INSULT);
        expect("грег стой", GregCommandParser.Action.STAY);
        expect("подожди", GregCommandParser.Action.STAY);
        expect("грег в дом", GregCommandParser.Action.GO_HOME);
        expect("грег тп", GregCommandParser.Action.TELEPORT);
        expect("грег иди", GregCommandParser.Action.FOLLOW);
        expect("грег пока", GregCommandParser.Action.CHAT_GOODBYE);
        expect("бей зомби", GregCommandParser.Action.GUARD);
        expect("в сундук", GregCommandParser.Action.DELIVERY_CHEST);
        expect("в печку", GregCommandParser.Action.SMELT);
        expect("грег еда", GregCommandParser.Action.CHAT_FOOD);
        expect("переплавь руду", GregCommandParser.Action.SMELT);
        expect("помощь", GregCommandParser.Action.HELP);

        System.out.println("TestAuditParser: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
