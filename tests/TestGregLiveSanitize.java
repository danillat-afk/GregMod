import com.danil.gregmod.voice.GregLiveClient;

public class TestGregLiveSanitize {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, String input, String expected) {
        String actual = GregLiveClient.sanitizeOutputTranscript(input);
        if (expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name + " | expected='" + expected + "' actual='" + actual + "'");
        }
    }

    public static void main(String[] args) {
        check("exact leaked call",
                "call:greg_action{action:CANCEL_TASK}",
                "");
        check("nested call with prefix",
                "call:default_api:greg_action{action:BUILD, next_steps:[{action:FOLLOW}]}",
                "");
        check("mixed normal speech and leaked call",
                "Ладно, стою. call:greg_action{action:CANCEL_TASK}",
                "Ладно, стою.");
        check("leaked control tokens around call",
                "<ctrl46>call:greg_action{action:CANCEL_TASK}<ctrl42>",
                "");
        check("leaked ACT tag",
                "[ACT:FOLLOW]",
                "");
        check("unclosed truncated leaked call",
                "Привет! call:greg_action{action:CANCEL_TASK",
                "Привет!");
        check("normal Russian speech with colons and braces",
                "Нормальный текст: вот {пример} и всё ок.",
                "Нормальный текст: вот {пример} и всё ок.");
        check("quoted braces inside leaked call",
                "call:greg_action{action:SAY, text:\"a}b\"} Погнали!",
                "Погнали!");

        System.out.println("TestGregLiveSanitize: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
