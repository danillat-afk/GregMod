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

        // 7. Give item (GIVE_ITEM) parsing & non-conflicts
        GregCommandParser.ParsedCommand gFood = GregCommandParser.parse("дай еду");
        check("give food", gFood.action() == GregCommandParser.Action.GIVE_ITEM && "FOOD".equals(gFood.textA()) && gFood.amount() == 0, "got " + gFood);
        GregCommandParser.ParsedCommand gTorch10 = GregCommandParser.parse("дай 10 факелов");
        check("give 10 torches", gTorch10.action() == GregCommandParser.Action.GIVE_ITEM && "TORCH".equals(gTorch10.textA()) && gTorch10.amount() == 10, "got " + gTorch10);
        GregCommandParser.ParsedCommand gTorchBare = GregCommandParser.parse("дай факелы");
        check("give torches bare", gTorchBare.action() == GregCommandParser.Action.GIVE_ITEM && "TORCH".equals(gTorchBare.textA()), "got " + gTorchBare);
        GregCommandParser.ParsedCommand gBread = GregCommandParser.parse("дай хлеба");
        check("give bread", gBread.action() == GregCommandParser.Action.GIVE_ITEM && "BREAD".equals(gBread.textA()), "got " + gBread);
        GregCommandParser.ParsedCommand gIron = GregCommandParser.parse("дай железа");
        check("give iron", gIron.action() == GregCommandParser.Action.GIVE_ITEM && "IRON".equals(gIron.textA()), "got " + gIron);
        GregCommandParser.ParsedCommand gSeeds = GregCommandParser.parse("дай семена");
        check("give seeds", gSeeds.action() == GregCommandParser.Action.GIVE_ITEM && "SEEDS".equals(gSeeds.textA()), "got " + gSeeds);
        GregCommandParser.ParsedCommand gPick = GregCommandParser.parse("дай кирку");
        check("give pickaxe", gPick.action() == GregCommandParser.Action.GIVE_ITEM && "PICKAXE".equals(gPick.textA()), "got " + gPick);
        GregCommandParser.ParsedCommand gArrow = GregCommandParser.parse("скинь 5 стрел");
        check("give 5 arrows", gArrow.action() == GregCommandParser.Action.GIVE_ITEM && "ARROW".equals(gArrow.textA()) && gArrow.amount() == 5, "got " + gArrow);
        expect("дай жезл", GregCommandParser.Action.GIVE_WAND);
        expect("дай свет", GregCommandParser.Action.TORCHES_ON);
        expect("отдай все", GregCommandParser.Action.DELIVERY_OWNER);
        expect("отдай лут", GregCommandParser.Action.DELIVERY_OWNER);
        expectNot("есть ли у тебя факелы?", GregCommandParser.Action.GIVE_ITEM);

        // 8. Boats (BOARD_BOAT / LEAVE_BOAT) & non-conflicts
        expect("садись в лодку", GregCommandParser.Action.BOARD_BOAT);
        expect("залезай в лодку", GregCommandParser.Action.BOARD_BOAT);
        expect("слезай с лодки", GregCommandParser.Action.LEAVE_BOAT);
        expect("вылезай", GregCommandParser.Action.LEAVE_BOAT);
        expect("слезай", GregCommandParser.Action.LEAVE_BOAT);
        GregCommandParser.ParsedCommand leaveMine = GregCommandParser.parse("вылезай из шахты");
        check("leave mine stays negation", leaveMine.action() == GregCommandParser.Action.CHAT_NEGATION && "mine".equals(leaveMine.textA()), "got " + leaveMine);

        // 9. Bread crafting (CRAFT_BREAD) & non-conflicts
        expect("скрафти хлеб", GregCommandParser.Action.CRAFT_BREAD);
        expect("сделай хлеб", GregCommandParser.Action.CRAFT_BREAD);
        expect("напеки хлеба", GregCommandParser.Action.CRAFT_BREAD);
        expect("собери пшеницу", GregCommandParser.Action.FARM);
        GregCommandParser.ParsedCommand breadQueue = GregCommandParser.parse("скрафти хлеб а потом домой");
        check("queue craft bread then home",
                breadQueue.action() == GregCommandParser.Action.CRAFT_BREAD
                        && breadQueue.queuedCommand() != null
                        && breadQueue.queuedCommand().action() == GregCommandParser.Action.GO_HOME,
                "got " + breadQueue);

        // 10. Multi-chest category binding (BIND_CHEST_CATEGORY) & non-conflicts
        GregCommandParser.ParsedCommand cOre = GregCommandParser.parse("сюда складывай руду");
        check("bind chest ore", cOre.action() == GregCommandParser.Action.BIND_CHEST_CATEGORY && "ORE_STONE".equals(cOre.textA()), "got " + cOre);
        GregCommandParser.ParsedCommand cFood = GregCommandParser.parse("этот сундук для еды");
        check("bind chest food", cFood.action() == GregCommandParser.Action.BIND_CHEST_CATEGORY && "FOOD_CROPS".equals(cFood.textA()), "got " + cFood);
        GregCommandParser.ParsedCommand cWood = GregCommandParser.parse("сюда дерево");
        check("bind chest wood", cWood.action() == GregCommandParser.Action.BIND_CHEST_CATEGORY && "WOOD_PLANTS".equals(cWood.textA()), "got " + cWood);
        GregCommandParser.ParsedCommand cGen = GregCommandParser.parse("это общий сундук");
        check("bind chest general", cGen.action() == GregCommandParser.Action.BIND_CHEST_CATEGORY && "GENERAL".equals(cGen.textA()), "got " + cGen);
        expect("складывай сюда", GregCommandParser.Action.DELIVERY_CHEST);
        expect("сложи все", GregCommandParser.Action.DELIVERY_CHEST);
        expectNot("что в сундуке для еды?", GregCommandParser.Action.BIND_CHEST_CATEGORY);
        expect("что в сундуке для еды?", GregCommandParser.Action.CHAT_QUESTION);

        // 11. Hand inspection (INSPECT_HAND) & non-conflicts
        expect("смотри че есть", GregCommandParser.Action.INSPECT_HAND);
        expect("глянь что у меня в руках", GregCommandParser.Action.INSPECT_HAND);
        expect("что я держу", GregCommandParser.Action.INSPECT_HAND);
        expect("посмотри на это", GregCommandParser.Action.INSPECT_HAND);
        expect("как тебе это", GregCommandParser.Action.INSPECT_HAND);
        expect("глянь у себя в рюкзаке", GregCommandParser.Action.UNKNOWN);
        expect("покажи что есть?", GregCommandParser.Action.CHAT_QUESTION);

        // 12. Command-only dropped item pickup (PRONOUN_PICKUP) & universal lexicon
        GregCommandParser.ParsedCommand pDia = GregCommandParser.parse("на возьми алмаз");
        check("pickup diamond", pDia.action() == GregCommandParser.Action.PRONOUN_PICKUP && "алмаз".equals(pDia.textA()), "got " + pDia);
        GregCommandParser.ParsedCommand pBread = GregCommandParser.parse("на держи хлеб");
        check("pickup bread", pBread.action() == GregCommandParser.Action.PRONOUN_PICKUP && "хлеб".equals(pBread.textA()), "got " + pBread);
        GregCommandParser.ParsedCommand pPick = GregCommandParser.parse("подбери железную кирку");
        check("pickup iron pickaxe", pPick.action() == GregCommandParser.Action.PRONOUN_PICKUP && "железную кирку".equals(pPick.textA()), "got " + pPick);
        GregCommandParser.ParsedCommand pTorch = GregCommandParser.parse("возьми факелы");
        check("pickup torches", pTorch.action() == GregCommandParser.Action.PRONOUN_PICKUP && "факелы".equals(pTorch.textA()), "got " + pTorch);
        GregCommandParser.ParsedCommand pGround = GregCommandParser.parse("подбери с земли");
        check("pickup ground generic", pGround.action() == GregCommandParser.Action.PRONOUN_PICKUP && pGround.textA() == null, "got " + pGround);
        GregCommandParser.ParsedCommand pTake = GregCommandParser.parse("на возьми");
        check("pickup bare generic", pTake.action() == GregCommandParser.Action.PRONOUN_PICKUP && pTake.textA() == null, "got " + pTake);
        GregCommandParser.ParsedCommand pThis = GregCommandParser.parse("возьми это");
        check("pickup this generic", pThis.action() == GregCommandParser.Action.PRONOUN_PICKUP && pThis.textA() == null, "got " + pThis);
        expectNot("на возьми дерево", GregCommandParser.Action.CHOP_WOOD);
        expectNot("на возьми рыбу", GregCommandParser.Action.FISH);
        expectNot("на возьми железо", GregCommandParser.Action.MINE_ORE);
        expect("держи себе", GregCommandParser.Action.DELIVERY_KEEP);

        // Universal GIVE_ITEM via GregItemLexicon
        GregCommandParser.ParsedCommand gObs = GregCommandParser.parse("дай обсидиан");
        check("give obsidian custom", gObs.action() == GregCommandParser.Action.GIVE_ITEM && "CUSTOM".equals(gObs.textA()), "got " + gObs);
        GregCommandParser.ParsedCommand gPearl = GregCommandParser.parse("дай эндер жемчуг");
        check("give ender pearl custom", gPearl.action() == GregCommandParser.Action.GIVE_ITEM && "CUSTOM".equals(gPearl.textA()), "got " + gPearl);
        GregCommandParser.ParsedCommand gTnt = GregCommandParser.parse("дай 3 динамита");
        check("give 3 tnt custom", gTnt.action() == GregCommandParser.Action.GIVE_ITEM && "CUSTOM".equals(gTnt.textA()) && gTnt.amount() == 3, "got " + gTnt);

        // Direct GregItemLexicon tests across diverse Minecraft items
        check("lexicon diamond_pickaxe", GregItemLexicon.matchesRegistryOrName("diamond_pickaxe", "Алмазная кирка", "алмазную кирку"), "diamond_pickaxe");
        check("lexicon ender_pearl", GregItemLexicon.matchesRegistryOrName("ender_pearl", "Эндер-жемчуг", "эндер жемчуг"), "ender_pearl");
        check("lexicon totem_of_undying", GregItemLexicon.matchesRegistryOrName("totem_of_undying", "Тотем бессмертия", "тотем"), "totem_of_undying");
        check("lexicon cooked_beef", GregItemLexicon.matchesRegistryOrName("cooked_beef", "Стейк", "стейк"), "cooked_beef");
        check("lexicon oak_planks", GregItemLexicon.matchesRegistryOrName("oak_planks", "Дубовые доски", "дубовые доски"), "oak_planks");
        check("lexicon redstone_torch", GregItemLexicon.matchesRegistryOrName("redstone_torch", "Редстоуновый факел", "редстоун факел"), "redstone_torch");
        check("lexicon music_disc_cat", GregItemLexicon.matchesRegistryOrName("music_disc_cat", "Пластинка", "пластинку"), "music_disc_cat");
        check("lexicon wind_charge", GregItemLexicon.matchesRegistryOrName("wind_charge", "Заряд ветра", "заряд ветра"), "wind_charge");
        check("lexicon netherite_sword", GregItemLexicon.matchesRegistryOrName("netherite_sword", "Незеритовый меч", "незеритовый меч"), "netherite_sword");
        check("lexicon golden_apple", GregItemLexicon.matchesRegistryOrName("golden_apple", "Золотое яблоко", "золотое яблоко"), "golden_apple");
        check("lexicon water_bucket", GregItemLexicon.matchesRegistryOrName("water_bucket", "Ведро воды", "ведро воды"), "water_bucket");
        check("lexicon negative mismatch", !GregItemLexicon.matchesRegistryOrName("dirt", "Земля", "алмазная кирка"), "should not match");

        // 13. World sense: INSPECT_LOOKED, READ_TEXT, WAYPOINTS, CHECK_INVENTORY, PLAYER_DOSSIER
        expect("че это за хрень", GregCommandParser.Action.INSPECT_LOOKED);
        expect("что это за моб", GregCommandParser.Action.INSPECT_LOOKED);
        expect("кто это", GregCommandParser.Action.INSPECT_LOOKED);
        expect("сколько у него хп", GregCommandParser.Action.INSPECT_LOOKED);
        expect("из какого это мода", GregCommandParser.Action.INSPECT_LOOKED);
        expect("что за биом", GregCommandParser.Action.CHAT_WHERE_ARE_WE);
        expect("ты кто", GregCommandParser.Action.CHAT_WHO_ARE_YOU);
        expect("убери этот блок", GregCommandParser.Action.BREAK_LOOKED);

        expect("прочитай", GregCommandParser.Action.READ_TEXT);
        expect("что там написано", GregCommandParser.Action.READ_TEXT);
        expect("что на табличке", GregCommandParser.Action.READ_TEXT);
        expect("что в книге", GregCommandParser.Action.READ_TEXT);

        GregCommandParser.ParsedCommand wpSave = GregCommandParser.parse("запомни это место как шахта");
        check("save waypoint mine", wpSave.action() == GregCommandParser.Action.SAVE_WAYPOINT && "шахта".equals(wpSave.textA()), "got " + wpSave);
        GregCommandParser.ParsedCommand wpSave2 = GregCommandParser.parse("поставь метку портал");
        check("save waypoint portal", wpSave2.action() == GregCommandParser.Action.SAVE_WAYPOINT && "портал".equals(wpSave2.textA()), "got " + wpSave2);
        GregCommandParser.ParsedCommand wpSaveHome = GregCommandParser.parse("запомни это место как дом");
        check("save waypoint home -> SET_HOME", wpSaveHome.action() == GregCommandParser.Action.SET_HOME, "got " + wpSaveHome);
        GregCommandParser.ParsedCommand wpGo = GregCommandParser.parse("пошли к шахте");
        check("go waypoint mine", wpGo.action() == GregCommandParser.Action.GO_WAYPOINT && "шахте".equals(wpGo.textA()), "got " + wpGo);
        GregCommandParser.ParsedCommand wpGo2 = GregCommandParser.parse("веди к спавнеру");
        check("go waypoint spawner", wpGo2.action() == GregCommandParser.Action.GO_WAYPOINT && "спавнеру".equals(wpGo2.textA()), "got " + wpGo2);
        expect("какие метки", GregCommandParser.Action.LIST_WAYPOINTS);
        GregCommandParser.ParsedCommand wpWhere = GregCommandParser.parse("где метка шахта");
        check("where waypoint mine", wpWhere.action() == GregCommandParser.Action.LIST_WAYPOINTS && "шахта".equals(wpWhere.textA()), "got " + wpWhere);
        expect("спускайся к алмазам", GregCommandParser.Action.MINE_ORE);
        expect("иди домой", GregCommandParser.Action.GO_HOME);

        GregCommandParser.ParsedCommand invBp = GregCommandParser.parse("что у тебя в рюкзаке");
        check("check backpack", invBp.action() == GregCommandParser.Action.CHECK_INVENTORY && invBp.textA() == null && "BACKPACK".equals(invBp.textB()), "got " + invBp);
        GregCommandParser.ParsedCommand invChest = GregCommandParser.parse("что в сундуке?");
        check("check chests", invChest.action() == GregCommandParser.Action.CHECK_INVENTORY && invChest.textA() == null && "CHEST".equals(invChest.textB()), "got " + invChest);
        GregCommandParser.ParsedCommand invIron = GregCommandParser.parse("сколько у нас железа?");
        check("check iron count", invIron.action() == GregCommandParser.Action.CHECK_INVENTORY && "железа".equals(invIron.textA()), "got " + invIron);
        GregCommandParser.ParsedCommand invArrows = GregCommandParser.parse("есть в сундуках стрелы?");
        check("check chest arrows", invArrows.action() == GregCommandParser.Action.CHECK_INVENTORY && "стрелы".equals(invArrows.textA()) && "CHEST".equals(invArrows.textB()), "got " + invArrows);
        GregCommandParser.ParsedCommand invTorches = GregCommandParser.parse("есть ли у тебя факелы?");
        check("check torches", invTorches.action() == GregCommandParser.Action.CHECK_INVENTORY && "факелы".equals(invTorches.textA()), "got " + invTorches);
        expect("глянь у себя в рюкзаке", GregCommandParser.Action.UNKNOWN);
        expect("что у себя есть?", GregCommandParser.Action.CHAT_QUESTION);

        expect("что ты обо мне знаешь?", GregCommandParser.Action.PLAYER_DOSSIER);
        expect("мое досье", GregCommandParser.Action.PLAYER_DOSSIER);
        expect("прожарь меня", GregCommandParser.Action.PLAYER_DOSSIER);
        expect("моя статистика", GregCommandParser.Action.PLAYER_DOSSIER);
        expect("статистика", GregCommandParser.Action.CHAT_STATS);

        // 14. Trades (INSPECT_TRADES), Reminders (SET_REMINDER), Collect Drops (COLLECT_DROPS), Guide mode
        expect("что он продает?", GregCommandParser.Action.INSPECT_TRADES);
        expect("норм торги?", GregCommandParser.Action.INSPECT_TRADES);
        expect("глянь торги", GregCommandParser.Action.INSPECT_TRADES);
        expect("что житель продает", GregCommandParser.Action.INSPECT_TRADES);

        GregCommandParser.ParsedCommand rem1 = GregCommandParser.parse("напомни через 5 минут проверить печку");
        check("reminder 5 min", rem1.action() == GregCommandParser.Action.SET_REMINDER && rem1.amount() == 300 && "проверить печку".equals(rem1.textA()), "got " + rem1);
        GregCommandParser.ParsedCommand rem2 = GregCommandParser.parse("через 30 секунд скажи выйти из шахты");
        check("reminder 30 sec", rem2.action() == GregCommandParser.Action.SET_REMINDER && rem2.amount() == 30 && "выйти из шахты".equals(rem2.textA()), "got " + rem2);
        GregCommandParser.ParsedCommand rem3 = GregCommandParser.parse("поставь таймер на 2 минуты");
        check("reminder 2 min bare", rem3.action() == GregCommandParser.Action.SET_REMINDER && rem3.amount() == 120, "got " + rem3);

        expect("собери все с земли", GregCommandParser.Action.COLLECT_DROPS);
        expect("подбери весь лут", GregCommandParser.Action.COLLECT_DROPS);
        expect("собери лут вокруг", GregCommandParser.Action.COLLECT_DROPS);
        expect("собери дроп", GregCommandParser.Action.COLLECT_DROPS);
        expect("на возьми алмаз", GregCommandParser.Action.PRONOUN_PICKUP);

        GregCommandParser.ParsedCommand goHomeGuide = GregCommandParser.parse("пошли домой");
        check("go home guide", goHomeGuide.action() == GregCommandParser.Action.GO_HOME && "GUIDE".equals(goHomeGuide.textA()), "got " + goHomeGuide);
        GregCommandParser.ParsedCommand goHomeSolo = GregCommandParser.parse("домой");
        check("go home solo", goHomeSolo.action() == GregCommandParser.Action.GO_HOME && goHomeSolo.textA() == null, "got " + goHomeSolo);

        // 15. Explicit EQUIP_ITEM command + non-conflicts
        GregCommandParser.ParsedCommand eqSword = GregCommandParser.parse("возьми меч в руки");
        check("equip sword in hands", eqSword.action() == GregCommandParser.Action.EQUIP_ITEM
                && eqSword.textA() != null && eqSword.textA().contains("меч")
                && "MAINHAND".equals(eqSword.textB()), "got " + eqSword);
        GregCommandParser.ParsedCommand eqDiamondSword = GregCommandParser.parse("возьми в руки алмазный меч");
        check("equip diamond sword", eqDiamondSword.action() == GregCommandParser.Action.EQUIP_ITEM
                && "алмазный меч".equals(eqDiamondSword.textA()), "got " + eqDiamondSword);
        GregCommandParser.ParsedCommand eqShieldOff = GregCommandParser.parse("возьми щит в левую руку");
        check("equip shield offhand", eqShieldOff.action() == GregCommandParser.Action.EQUIP_ITEM
                && eqShieldOff.textA() != null && eqShieldOff.textA().contains("щит")
                && "OFFHAND".equals(eqShieldOff.textB()), "got " + eqShieldOff);
        GregCommandParser.ParsedCommand eqAxe = GregCommandParser.parse("достань топор");
        check("equip axe", eqAxe.action() == GregCommandParser.Action.EQUIP_ITEM
                && "топор".equals(eqAxe.textA()), "got " + eqAxe);
        GregCommandParser.ParsedCommand eqHelm = GregCommandParser.parse("надень алмазный шлем");
        check("equip diamond helmet", eqHelm.action() == GregCommandParser.Action.EQUIP_ITEM
                && "алмазный шлем".equals(eqHelm.textA())
                && "ARMOR".equals(eqHelm.textB()), "got " + eqHelm);
        GregCommandParser.ParsedCommand eqUnequip = GregCommandParser.parse("убери удочку из рук");
        check("unequip rod", eqUnequip.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && eqUnequip.textA() != null && eqUnequip.textA().contains("удоч"), "got " + eqUnequip);
        GregCommandParser.ParsedCommand unBoots1 = GregCommandParser.parse("сними кожаные ботинки");
        check("unequip leather boots", unBoots1.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "кожаные ботинки".equals(unBoots1.textA()) && "FEET".equals(unBoots1.textB()), "got " + unBoots1);
        GregCommandParser.ParsedCommand unBoots2 = GregCommandParser.parse("убери кожаные ботинки в инвентарь");
        check("unequip leather boots to inv", unBoots2.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "кожаные ботинки".equals(unBoots2.textA()) && "FEET".equals(unBoots2.textB()), "got " + unBoots2);
        GregCommandParser.ParsedCommand unBoots3 = GregCommandParser.parse("сними ботинки");
        check("unequip boots", unBoots3.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "FEET".equals(unBoots3.textB()), "got " + unBoots3);
        GregCommandParser.ParsedCommand unShoes = GregCommandParser.parse("разуйся");
        check("unequip take off shoes", unShoes.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "FEET".equals(unShoes.textB()), "got " + unShoes);
        GregCommandParser.ParsedCommand unHelm = GregCommandParser.parse("сними шлем");
        check("unequip helmet", unHelm.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "HEAD".equals(unHelm.textB()), "got " + unHelm);
        GregCommandParser.ParsedCommand unArmor = GregCommandParser.parse("сними броню");
        check("unequip all armor", unArmor.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "ARMOR_ALL".equals(unArmor.textB()), "got " + unArmor);
        GregCommandParser.ParsedCommand unShield = GregCommandParser.parse("убери щит в рюкзак");
        check("unequip shield to backpack", unShield.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "OFFHAND".equals(unShield.textB()), "got " + unShield);
        GregCommandParser.ParsedCommand unHand = GregCommandParser.parse("убери из рук");
        check("unequip hand bare", unHand.action() == GregCommandParser.Action.UNEQUIP_ITEM
                && "MAINHAND".equals(unHand.textB()), "got " + unHand);
        expect("убери этот блок", GregCommandParser.Action.BREAK_LOOKED);
        expect("сложи вещи", GregCommandParser.Action.DELIVERY_CHEST);
        expect("сложи в сундук", GregCommandParser.Action.DELIVERY_CHEST);
        expect("надень кожаные ботинки", GregCommandParser.Action.EQUIP_ITEM);
        expect("на возьми меч", GregCommandParser.Action.PRONOUN_PICKUP);

        // 16. DELIVERY_CHEST with specific item + DROP_ITEM + non-conflicts
        GregCommandParser.ParsedCommand chestBoots1 = GregCommandParser.parse("убери кожаные ботинки в сундук");
        check("chest store leather boots", chestBoots1.action() == GregCommandParser.Action.DELIVERY_CHEST
                && "кожаные ботинки".equals(chestBoots1.textA()), "got " + chestBoots1);
        GregCommandParser.ParsedCommand chestBoots2 = GregCommandParser.parse("положи кожаные ботинки в сундук");
        check("chest put leather boots", chestBoots2.action() == GregCommandParser.Action.DELIVERY_CHEST
                && "кожаные ботинки".equals(chestBoots2.textA()), "got " + chestBoots2);
        GregCommandParser.ParsedCommand chestRod = GregCommandParser.parse("сложи удочку в сундук");
        check("chest store rod", chestRod.action() == GregCommandParser.Action.DELIVERY_CHEST
                && chestRod.textA() != null && chestRod.textA().contains("удоч"), "got " + chestRod);
        GregCommandParser.ParsedCommand chestAll1 = GregCommandParser.parse("сложи вещи в сундук");
        check("chest store all generic", chestAll1.action() == GregCommandParser.Action.DELIVERY_CHEST
                && chestAll1.textA() == null, "got " + chestAll1);
        GregCommandParser.ParsedCommand chestAll2 = GregCommandParser.parse("сложи все");
        check("chest store everything generic", chestAll2.action() == GregCommandParser.Action.DELIVERY_CHEST
                && chestAll2.textA() == null, "got " + chestAll2);

        GregCommandParser.ParsedCommand dropBoots1 = GregCommandParser.parse("выкинь кожаные ботинки");
        check("drop leather boots", dropBoots1.action() == GregCommandParser.Action.DROP_ITEM
                && "кожаные ботинки".equals(dropBoots1.textA()) && dropBoots1.amount() == 0, "got " + dropBoots1);
        GregCommandParser.ParsedCommand dropBoots2 = GregCommandParser.parse("выбрось ботинки");
        check("drop boots", dropBoots2.action() == GregCommandParser.Action.DROP_ITEM
                && "ботинки".equals(dropBoots2.textA()), "got " + dropBoots2);
        GregCommandParser.ParsedCommand dropCobble = GregCommandParser.parse("выкинь 5 булыжника");
        check("drop 5 cobble", dropCobble.action() == GregCommandParser.Action.DROP_ITEM
                && dropCobble.amount() == 5 && dropCobble.textA() != null && dropCobble.textA().contains("булыж"), "got " + dropCobble);
        expect("выкинь мне факелы", GregCommandParser.Action.GIVE_ITEM);
        expect("дай кожаные ботинки", GregCommandParser.Action.GIVE_ITEM);
        expect("убери кожаные ботинки в инвентарь", GregCommandParser.Action.UNEQUIP_ITEM);
        expect("возьми меч с земли", GregCommandParser.Action.PRONOUN_PICKUP);
        expect("принеси в руки", GregCommandParser.Action.DELIVERY_OWNER);
        expect("отдай все", GregCommandParser.Action.DELIVERY_OWNER);
        expect("дай меч", GregCommandParser.Action.GIVE_ITEM);

        // 17. Multi-step chains (#5), long-term memory (#3), base steward (#7), vision (#2)
        GregCommandParser.ParsedCommand chain4 = GregCommandParser.parse(
                "наруби 10 дуба а потом скрафти хлеб потом сложи вещи в сундук затем иди домой");
        check("chain step 1 CHOP_WOOD", chain4.action() == GregCommandParser.Action.CHOP_WOOD && chain4.amount() == 10, "got " + chain4);
        check("chain step 2 CRAFT_BREAD", chain4.queuedCommand() != null && chain4.queuedCommand().action() == GregCommandParser.Action.CRAFT_BREAD, "got " + chain4.queuedCommand());
        check("chain step 3 DELIVERY_CHEST", chain4.queuedCommand() != null && chain4.queuedCommand().queuedCommand() != null
                && chain4.queuedCommand().queuedCommand().action() == GregCommandParser.Action.DELIVERY_CHEST, "got step3");
        check("chain step 4 GO_HOME", chain4.queuedCommand() != null && chain4.queuedCommand().queuedCommand() != null
                && chain4.queuedCommand().queuedCommand().queuedCommand() != null
                && chain4.queuedCommand().queuedCommand().queuedCommand().action() == GregCommandParser.Action.GO_HOME, "got step4");

        GregCommandParser.ParsedCommand memSave = GregCommandParser.parse("запомни что базу называем крепость");
        check("memory save fact", memSave.action() == GregCommandParser.Action.REMEMBER_FACT
                && "базу называем крепость".equals(memSave.textA()), "got " + memSave);
        expect("что ты помнишь обо мне?", GregCommandParser.Action.LIST_MEMORY);
        GregCommandParser.ParsedCommand memForget = GregCommandParser.parse("забудь про крепость");
        check("memory forget fact", memForget.action() == GregCommandParser.Action.FORGET_FACT
                && "крепость".equals(memForget.textA()), "got " + memForget);
        GregCommandParser.ParsedCommand memClear = GregCommandParser.parse("очисти память");
        check("memory clear all", memClear.action() == GregCommandParser.Action.FORGET_FACT
                && "ALL".equals(memClear.textA()), "got " + memClear);
        expect("запомни это место как шахта", GregCommandParser.Action.SAVE_WAYPOINT);

        GregCommandParser.ParsedCommand whereDia = GregCommandParser.parse("где мои алмазы?");
        check("where my diamonds", whereDia.action() == GregCommandParser.Action.CHECK_INVENTORY
                && "алмазы".equals(whereDia.textA()) && "CHEST".equals(whereDia.textB()), "got " + whereDia);
        GregCommandParser.ParsedCommand whereIron = GregCommandParser.parse("в каком сундуке железо?");
        check("in which chest iron", whereIron.action() == GregCommandParser.Action.CHECK_INVENTORY
                && "железо".equals(whereIron.textA()) && "CHEST".equals(whereIron.textB()), "got " + whereIron);
        expect("проверь базу", GregCommandParser.Action.CHECK_BASE);
        expect("как там печки?", GregCommandParser.Action.CHECK_BASE);
        expect("созрели грядки?", GregCommandParser.Action.CHECK_BASE);
        expect("где метка шахта", GregCommandParser.Action.LIST_WAYPOINTS);
        expect("где мы", GregCommandParser.Action.CHAT_WHERE_ARE_WE);

        expect("зацени мой дом", GregCommandParser.Action.LOOK_SCREEN);
        expect("как тебе постройка", GregCommandParser.Action.LOOK_SCREEN);
        expect("посмотри на экран", GregCommandParser.Action.LOOK_SCREEN);
        expect("смотри что у меня в руках", GregCommandParser.Action.INSPECT_HAND);
        expect("че это за блок", GregCommandParser.Action.INSPECT_LOOKED);

        // 18. Material vs gear/golden-food disambiguation in GregItemLexicon
        check("lexicon diamond != diamond_pickaxe", !GregItemLexicon.matchesRegistryOrName("diamond_pickaxe", "Алмазная кирка", "алмазы"), "must not match pickaxe");
        check("lexicon diamond == diamond", GregItemLexicon.matchesRegistryOrName("diamond", "Алмаз", "алмазы"), "must match diamond");
        check("lexicon diamond == diamond_ore", GregItemLexicon.matchesRegistryOrName("diamond_ore", "Алмазная руда", "алмазы"), "must match diamond_ore");
        check("lexicon diamond_pickaxe query still matches", GregItemLexicon.matchesRegistryOrName("diamond_pickaxe", "Алмазная кирка", "алмазная кирка"), "must match pickaxe");
        check("lexicon iron != iron_hoe", !GregItemLexicon.matchesRegistryOrName("iron_hoe", "Железная мотыга", "железо"), "must not match hoe");
        check("lexicon iron == iron_ingot", GregItemLexicon.matchesRegistryOrName("iron_ingot", "Железный слиток", "железо"), "must match ingot");
        check("lexicon leather != leather_boots", !GregItemLexicon.matchesRegistryOrName("leather_boots", "Кожаные ботинки", "кожа"), "must not match boots");
        check("lexicon leather_boots query still matches", GregItemLexicon.matchesRegistryOrName("leather_boots", "Кожаные ботинки", "кожаные ботинки"), "must match boots");
        check("lexicon gold != golden_apple", !GregItemLexicon.matchesRegistryOrName("golden_apple", "Золотое яблоко", "золото"), "must not match golden_apple");
        check("lexicon gold == gold_ingot", GregItemLexicon.matchesRegistryOrName("gold_ingot", "Золотой слиток", "золото"), "must match gold_ingot");

        System.out.println("TestAuditParser: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
