package com.danil.gregmod;
import static com.danil.gregmod.GregCommandParser.*;
public class TestPolicy {
    static int checks;
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("case " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        var cmd = parse("Грег, наруби 12 берёзовых брёвен а потом домой");
        check(cmd.action()==Action.CHOP_WOOD && cmd.amount()==12);
        check("birch".equals(cmd.textA()));
        check(cmd.queuedCommand()!=null && cmd.queuedCommand().action()==Action.GO_HOME);
        check("birch".equals(parse("сруби березу").textA()));
        check(parse("наруби 16").textA()==null);
        check(parse("не руби берёзу").action()!=Action.CHOP_WOOD);
        check(parse("почему у нас так мало деревьев?").action()==Action.CHAT_QUESTION);
        check(GregPolicy.repeatTask("Грег, повтори задачу!"));
        check(!GregPolicy.repeatTask("повтори шутку"));
        check(!GregPolicy.needsCloud("грег ты тут?"));
        check(GregPolicy.needsCloud("как лучше защитить деревню?"));
        check(GregPolicy.needsCloud("Почему?"));
        var q = new ParsedCommand(Action.CHAT_QUESTION,0);
        check(!GregPolicy.repeatKey(q,"как?").equals(GregPolicy.repeatKey(q,"почему?")));
        check(GregPolicy.repeatKey(q,"Ещё?").equals(GregPolicy.repeatKey(q,"еще")));
        var b = new GregPolicy.Budget();
        check(b.take("Что дальше?",0,2));
        check(!b.take("что дальше",14999,2));
        check(b.take("что дальше",15000,2));
        check(!b.take("что теперь",59999,2));
        check(b.take("что теперь",60000,2));
        check(!b.take("что дальше",80000,0));
        check(GregPolicy.rest(true,false,false,true,1));
        check(!GregPolicy.rest(true,true,false,true,1));
        check(!GregPolicy.rest(true,false,true,true,1));
        check(!GregPolicy.rest(true,false,false,true,0));
        check(extractAmount("67108864 стака",1)==512);
        check(parse("составь план как добыть дерево").action()==Action.CHAT_QUESTION);
        check(GregPolicy.advice("Грег, как лучше добыть железо?"));
        System.out.println("TestPolicy: "+checks+" passed");
    }
}
