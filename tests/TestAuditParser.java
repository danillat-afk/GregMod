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

        // 6. Farmer (FARM) parsing and non-conflict checks
        GregCommandParser.ParsedCommand fAll = GregCommandParser.parse("займись фермой");
        check("farm all", fAll.action() == GregCommandParser.Action.FARM && fAll.amount() == 0 && "ANY".equals(fAll.textA()), "got " + fAll);
        GregCommandParser.ParsedCommand fWheat = GregCommandParser.parse("собери 20 пшеницы");
        check("farm 20 wheat", fWheat.action() == GregCommandParser.Action.FARM && fWheat.amount() == 20 && "WHEAT".equals(fWheat.textA()), "got " + fWheat);
        GregCommandParser.ParsedCommand fCarrot = GregCommandParser.parse("посади морковку");
        check("farm carrot", fCarrot.action() == GregCommandParser.Action.FARM && fCarrot.amount() == 0 && "CARROT".equals(fCarrot.textA()), "got " + fCarrot);
        GregCommandParser.ParsedCommand fPotato = GregCommandParser.parse("собери картошку");
        check("farm potato", fPotato.action() == GregCommandParser.Action.FARM && "POTATO".equals(fPotato.textA()), "got " + fPotato);
        GregCommandParser.ParsedCommand fBeet = GregCommandParser.parse("собери свеклу");
        check("farm beetroot", fBeet.action() == GregCommandParser.Action.FARM && "BEETROOT".equals(fBeet.textA()), "got " + fBeet);
        GregCommandParser.ParsedCommand fWart = GregCommandParser.parse("собери нарост");
        check("farm nether wart", fWart.action() == GregCommandParser.Action.FARM && "NETHER_WART".equals(fWart.textA()), "got " + fWart);
        expect("вскопай грядки", GregCommandParser.Action.FARM);
        expect("удобри огород костной мукой", GregCommandParser.Action.FARM);
        expect("засей поле", GregCommandParser.Action.FARM);
        expect("пожарь картошку", GregCommandParser.Action.SMELT);
        expect("собери ягоды", GregCommandParser.Action.HUNT_FOOD);
        GregCommandParser.ParsedCommand negFarm1 = GregCommandParser.parse("не сажай");
        check("negate farm 1", negFarm1.action() == GregCommandParser.Action.CHAT_NEGATION && "farm".equals(negFarm1.textA()), "got " + negFarm1);
        GregCommandParser.ParsedCommand negFarm2 = GregCommandParser.parse("хватит фермы");
        check("negate farm 2", negFarm2.action() == GregCommandParser.Action.CHAT_NEGATION && "farm".equals(negFarm2.textA()), "got " + negFarm2);

        System.out.println("TestAuditParser: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
