package de.ventlukas.liqmc;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Beträge lesen ("5000", "5.000", "5k", "2,5m", "1b") und schön ausgeben. */
public final class Amount {
    private Amount() {}

    public static long parse(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) throw new NumberFormatException("leer");
        long mult = 1;
        char last = s.charAt(s.length() - 1);
        switch (last) {
            case 'k' -> mult = 1_000L;
            case 'm' -> mult = 1_000_000L;
            case 'b' -> mult = 1_000_000_000L;
            default -> { }
        }
        if (mult > 1) {
            s = s.substring(0, s.length() - 1).replace(',', '.');
            BigDecimal v = new BigDecimal(s).multiply(BigDecimal.valueOf(mult));
            if (v.signum() < 0) throw new NumberFormatException("negativ");
            return v.longValueExact();
        }
        s = s.replace(".", "").replace(",", "");
        long v = Long.parseLong(s);
        if (v < 0) throw new NumberFormatException("negativ");
        return v;
    }

    public static String format(long v) {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.GERMANY);
        return new DecimalFormat("#,##0", sym).format(v);
    }

    public static String signed(long v) {
        return (v > 0 ? "+" : "") + format(v);
    }
}
