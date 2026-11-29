package de.ventlukas.liqmc;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Speichert Einsatz, Min/Max, Profit und Statistik in config/liqmc-gambling.properties. */
public final class GambleState {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("liqmc-gambling.properties");

    public static long einsatz = 0;
    public static long min = 0;
    public static long max = 0;
    public static long profit = 0;
    public static int wins = 0;
    public static int losses = 0;
    public static boolean hud = true;

    private GambleState() {}

    public static void win(long betrag) {
        profit += betrag;
        wins++;
        einsatz = min;
        save();
    }

    public static void lose(long betrag) {
        profit -= betrag;
        losses++;
        long next = Math.max(betrag, 1) * 2;
        einsatz = max > 0 ? Math.min(next, max) : next;
        save();
    }

    public static void payback(long betrag) {
        profit -= betrag;
        save();
    }

    public static void reset() {
        profit = 0;
        wins = 0;
        losses = 0;
        einsatz = min;
        save();
    }

    public static String winrate() {
        int total = wins + losses;
        if (total == 0) return "-";
        return Math.round(wins * 100.0 / total) + "%";
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
            einsatz = Long.parseLong(p.getProperty("einsatz", "0"));
            min = Long.parseLong(p.getProperty("min", "0"));
            max = Long.parseLong(p.getProperty("max", "0"));
            profit = Long.parseLong(p.getProperty("profit", "0"));
            wins = Integer.parseInt(p.getProperty("wins", "0"));
            losses = Integer.parseInt(p.getProperty("losses", "0"));
            hud = Boolean.parseBoolean(p.getProperty("hud", "true"));
        } catch (IOException | NumberFormatException e) {
            LiqGamble.LOG.warn("Konnte Gamble-Daten nicht laden", e);
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("einsatz", Long.toString(einsatz));
        p.setProperty("min", Long.toString(min));
        p.setProperty("max", Long.toString(max));
        p.setProperty("profit", Long.toString(profit));
        p.setProperty("wins", Integer.toString(wins));
        p.setProperty("losses", Integer.toString(losses));
        p.setProperty("hud", Boolean.toString(hud));
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE)) {
                p.store(w, "LiqMC Gambling");
            }
        } catch (IOException e) {
            LiqGamble.LOG.warn("Konnte Gamble-Daten nicht speichern", e);
        }
    }
}
