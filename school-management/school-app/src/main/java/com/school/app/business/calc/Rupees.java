package com.school.app.business.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Amounts as the owner reads them: Indian grouping, paise only when there are some. */
public final class Rupees {

    private Rupees() { }

    public static String format(BigDecimal amount) {
        BigDecimal v = amount.setScale(2, RoundingMode.HALF_UP);
        boolean negative = v.signum() < 0;
        String plain = v.abs().toPlainString();
        String whole = plain.substring(0, plain.indexOf('.'));
        String paise = plain.substring(plain.indexOf('.') + 1);
        StringBuilder out = new StringBuilder(negative ? "-₹" : "₹");
        out.append(group(whole));
        if (!"00".equals(paise)) out.append('.').append(paise);
        return out.toString();
    }

    private static String group(String digits) {
        if (digits.length() <= 3) return digits;
        String last = digits.substring(digits.length() - 3);
        String rest = digits.substring(0, digits.length() - 3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rest.length(); i++) {
            if (i > 0 && (rest.length() - i) % 2 == 0) sb.append(',');
            sb.append(rest.charAt(i));
        }
        return sb + "," + last;
    }
}
