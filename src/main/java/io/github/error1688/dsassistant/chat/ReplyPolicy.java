package io.github.error1688.dsassistant.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReplyPolicy {
    private ReplyPolicy() {}

    public record Parsed(String name, String text) {}

    /** 仅匹配字面量和两个占位符，避免在渲染线程运行用户提供的正则。 */
    public static Parsed parse(String line, String template) {
        if (template.isBlank() || template.length() > 256 || line.length() > 4096) return null;
        int player = template.indexOf("{player}");
        int message = template.indexOf("{message}");
        if (player < 0 || message <= player + 8 || player != template.lastIndexOf("{player}")
                || message != template.lastIndexOf("{message}")) return null;
        Pattern pattern = Pattern.compile(Pattern.quote(template.substring(0, player)) + "([a-zA-Z0-9_]{1,16})"
                + Pattern.quote(template.substring(player + 8, message)) + "(.+)"
                + Pattern.quote(template.substring(message + 9)));
        Matcher match = pattern.matcher(line.replaceAll("(?i)§[0-9a-fk-or]", ""));
        return match.matches() ? new Parsed(match.group(1), match.group(2)) : null;
    }

    public static String clean(String value, int limit) {
        String text = value.replaceAll("[\\r\\n\\t]+", " ").replaceAll("[\\p{Cc}\\p{Cf}§]", "").strip();
        if (text.length() <= limit) return text;
        int cut = limit - 1;
        for (int i = cut - 1; i > Math.max(0, cut - 56); i--) {
            if ("。！？.?!".indexOf(text.charAt(i)) >= 0) {
                cut = i + 1;
                break;
            }
        }
        if (Character.isHighSurrogate(text.charAt(cut - 1))) cut--;
        return text.substring(0, cut) + "…";
    }
}
