package com.aritxonly.myhypermodifier;

/** Text-based Mi Home selection state that survives obfuscated IDs across releases. */
final class MiHomeNavigationPolicy {
    static final String FLOATING_SELECTION_KEY = "mi_home_floating_selection_enabled";
    static final String HIDDEN_TABS_KEY = "mi_home_hidden_tabs";

    private MiHomeNavigationPolicy() {}

    static boolean isSelectionHeader(CharSequence value) {
        if (value == null) return false;
        String text = value.toString();
        if (text.isEmpty()) return false;
        if (text.startsWith("已选")) {
            int i = skipSpaces(text, text.startsWith("已选择") ? 3 : 2);
            int first = i;
            while (i < text.length() && Character.isDigit(text.charAt(i))) i++;
            if (i == first) return false;
            i = skipSpaces(text, i);
            if (i < text.length() && text.charAt(i) == '项') i = skipSpaces(text, i + 1);
            return i == text.length();
        }
        if (!containsIgnoreCase(text, "selected")) return false;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) return true;
        }
        return false;
    }

    private static int skipSpaces(String text, int index) {
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) index++;
        return index;
    }

    private static boolean containsIgnoreCase(String text, String expected) {
        int max = text.length() - expected.length();
        for (int start = 0; start <= max; start++) {
            if (text.regionMatches(true, start, expected, 0, expected.length())) return true;
        }
        return false;
    }
}
