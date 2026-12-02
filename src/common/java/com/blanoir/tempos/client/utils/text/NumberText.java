package com.blanoir.tempos.client.utils.text;

import java.util.Locale;

/** Numeric display primitives; callers retain their integral-value conversion rules. */
public final class NumberText {
    private NumberText() {}

    public static String trimmedDecimal(double value, int fractionDigits) {
        String formatted = String.format(Locale.ROOT, "%." + fractionDigits + "f", value);
        if (fractionDigits == 0) return formatted;
        int end = formatted.length();
        while (end > 0 && formatted.charAt(end - 1) == '0') end--;
        if (end > 0 && formatted.charAt(end - 1) == '.') end--;
        return end == formatted.length() ? formatted : formatted.substring(0, end);
    }

    /** Preserves the original long-cast check used by native nametag labels. */
    public static String compactDouble(double value) {
        return value == (long) value ? Long.toString((long) value) : Double.toString(value);
    }
}
