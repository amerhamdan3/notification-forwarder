import com.notificationforwarder.Core;

import java.util.List;

public class CoreTest {
    public static void main(String[] args) {
        check(Core.split("hello", 4096).size() == 1, "short text is one part");
        String big = new String(new char[10000]).replace('\0', 'a');
        List<String> parts = Core.split(big, 4096);
        check(parts.size() == 3 && String.join("", parts).equals(big), "long text is kept whole");
        check(Core.split("ab\ncd", 3).equals(java.util.Arrays.asList("ab", "cd")), "splits at lines");
        check(Core.split("abc\uD83D\uDCF6", 4).get(0).equals("abc"), "emoji not cut in half");

        String sms = "Your verification code is 123456. Do not share it with anyone.";
        check(Core.sameSms(sms, sms), "same text");
        check(Core.sameSms("Your verification code is 123456\u2026", sms), "truncated notification");
        check(Core.sameSms("Bank: " + sms, sms), "prefixed notification");
        check(!Core.sameSms("Your verification code is 999999.", sms), "different code");
        check(!Core.sameSms("ok", "ok, see you at nine then"), "short reply is not a match");
        check(!Core.sameSms("", sms), "empty");

        check(Core.backoffMs(1) == 15_000 && Core.backoffMs(100) == 900_000, "backoff bounds");
        System.out.println("All tests passed");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
