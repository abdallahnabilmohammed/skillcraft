package com.skillcraft.common;

import java.util.Locale;

/**
 * Escapes SQL/SQL Server LIKE wildcard characters (%, _, [, \) so user-provided
 * substring search terms are matched literally with {@code ESCAPE '\'}.
 */
public final class LikePatternUtil {

    private LikePatternUtil() {
    }

    /**
     * Converts a raw user search term into a lowercased, wildcard-escaped contains pattern
     * ({@code %escaped%}) suitable for {@code LOWER(col) LIKE :pattern ESCAPE '\'}.
     * Returns {@code null} when the input is {@code null} or blank.
     */
    public static String toLowerContainsPattern(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length() + 4);
        sb.append('%');
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '\\' || c == '%' || c == '_' || c == '[') {
                sb.append('\\');
            }
            sb.append(c);
        }
        sb.append('%');
        return sb.toString();
    }
}
