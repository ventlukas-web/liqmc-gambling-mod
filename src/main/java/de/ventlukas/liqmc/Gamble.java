package de.ventlukas.liqmc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gamble wie früher im Toasty Client: Zahlungen an dich werden erkannt und warten in der Liste,
 * /win zahlt (automatisch) Einsatz × Multiplikator aus, /lose behält den Einsatz, /payback zahlt den Einsatz zurück.
 */
public final class Gamble {
    private Gamble() {}

    static boolean debugChat;

    // ---------- Chat ----------
    public static void chat(String text) {
        if (text == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        if (Config.get().notify && text.length() <= 70) { Notify.push("LiqMC", text, Theme.PURPLE); return; }
        chatLong(text);
    }

    public static void chatLong(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || text == null) return;
        mc.player.sendMessage(Text.literal("[LiqMC] ").formatted(Formatting.LIGHT_PURPLE)
            .append(Text.literal(text).formatted(Formatting.AQUA)), false);
    }

    public static void playId(String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        SoundEvent ev = Registries.SOUND_EVENT.get(Identifier.of("minecraft", id));
        if (ev != null) mc.player.playSound(ev, 1.0f, 1.0f);
    }

    // ---------- Zahlungen ----------
    private static Pattern cached; private static String cachedSrc;

    private static Pattern pattern() {
        String src = Config.get().pattern;
        if (!src.equals(cachedSrc)) {
            cachedSrc = src;
            try { cached = Pattern.compile(src); } catch (Exception e) { cached = Pattern.compile(Config.DEFAULT_PATTERN); }
        }
        return cached;
    }

    /** Liest eine Systemnachricht. @return true, wenn es eine Zahlung war. */
    public static boolean onChat(String text) {
        Matcher m = pattern().matcher(text);
        if (!m.find()) {
            if (debugChat && text.contains("$")) chatLong("Nicht erkannt: " + text);
            return false;
        }
        long amount;
        try {
            String suf;
            try { suf = m.group("suffix"); } catch (Exception e) { suf = ""; }
            amount = Auction.parseAmount(m.group("amount"), suf);
        } catch (Exception e) { return false; }
        payment(m.group("player"), amount);
        return true;
    }

    /** Erkannte Zahlung: zuerst Auktions-Gebot, sonst Gamble-Einsatz. */
    public static void payment(String player, long amount) {
        Config cfg = Config.get();
        if (Auction.onPayment(player, amount)) return;
        if (amount < cfg.minBet || amount > cfg.maxBet) {
            chat(player + " hat " + Stats.fmt(amount) + " gezahlt – außerhalb Min/Max, ignoriert.");
            return;
        }
        if (Stats.pending.containsKey(player)) {
            Stats.queued.computeIfAbsent(player, k -> new java.util.ArrayDeque<>()).add(amount);
            chat(player + " hat " + Stats.fmt(amount) + " gezahlt – in der Warteschlange (" + Stats.queued.get(player).size() + ").");
        } else {
            Stats.pending.put(player, amount);
            Stats.pendingAt.put(player, System.currentTimeMillis());
            chat(player + " zahlt " + Stats.fmt(amount));
        }
        Stats.income += amount;
        Stats.lastPayer = player;
        Hud.flash(Theme.PURPLE);
        if (cfg.sound) playId("entity.experience_orb.pickup");
    }

    private static final Pattern PAY_CMD = Pattern.compile(
        "^pay\\s+(\\.?[A-Za-z0-9_]{1,16})\\s+\\$?([0-9][0-9.,]*\\s*[KkMmBbTt]?)\\s*$", Pattern.CASE_INSENSITIVE);

    /** Eigenes "/pay <name> <betrag>": zählt als Auszahlung und beendet den offenen Einsatz als Gewinn. */
    public static void onOwnCommand(String cmd) {
        Matcher m = PAY_CMD.matcher(cmd.trim());
        if (!m.matches()) return;
        long amount;
        try {
            String raw = m.group(2).replaceAll("\\s", "");
            amount = Auction.parseAmount(raw.replaceAll("[KkMmBbTt]", ""), raw.replaceAll("[^KkMmBbTt]", ""));
        } catch (Exception e) { return; }
        if (autoPaying) return;
        if (Auction.isRefund(m.group(1), amount)) return;
        String p = m.group(1);
        for (String k : Stats.pending.keySet())
            if (k.replaceFirst("^\\.", "").equalsIgnoreCase(p.replaceFirst("^\\.", ""))) { p = k; break; }
        Long bet = Stats.pending.remove(p);
        if (bet != null) {
            Stats.payouts += amount;
            Stats.rounds++; Stats.wins++;
            Stats.recordRound(p, bet, true, amount);
            Stats.finish(p, amount, true);
            promote(p);
            fixLast(p);
            effect(true, p, amount);
        } else {
            Stats.recordPayout(p, amount);
            Hud.flash(Theme.GOOD);
        }
    }

    private static boolean autoPaying;

    private static void promote(String p) {
        var q = Stats.queued.get(p);
        if (q != null) {
            Long nx = q.poll();
            if (q.isEmpty()) Stats.queued.remove(p);
            if (nx != null) {
                Stats.pending.put(p, nx);
                Stats.pendingAt.put(p, System.currentTimeMillis());
                chat("Nächste Zahlung von " + p + ": " + Stats.fmt(nx));
            }
        }
    }

    private static void fixLast(String p) {
        if (p.equals(Stats.lastPayer))
            Stats.lastPayer = Stats.pending.keySet().stream().reduce((a, b) -> b).orElse(null);
    }

    // ---------- Auszahlung ----------
    private static final java.util.ArrayDeque<Object[]> PAYQ = new java.util.ArrayDeque<>();
    private static long nextPay;

    private static void sendPay(String player, long amount) {
        PAYQ.add(new Object[]{player, amount});
        payTick();
    }

    /** Sendet wartende Auszahlungen mit der eingestellten Pause (Anti-Spam). */
    public static void payTick() {
        if (PAYQ.isEmpty()) return;
        long now = System.currentTimeMillis();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.player.networkHandler == null) { PAYQ.clear(); return; }
        int delay = Math.max(0, Config.get().payDelayMs);
        while (!PAYQ.isEmpty() && now >= nextPay) {
            Object[] e = PAYQ.poll();
            String pl = (String) e[0]; long amount = (Long) e[1];
            autoPaying = true;
            try { mc.player.networkHandler.sendChatCommand("pay " + pl + " " + amount); } finally { autoPaying = false; }
            chat("Auszahlung: /pay " + pl + " " + Stats.fmt(amount));
            nextPay = now + delay;
            if (delay > 0) break;
        }
    }

    private static String findPending(String player) {
        String p = player != null ? player : Stats.pending.keySet().stream().findFirst().orElse(null);
        if (p != null) for (String k : Stats.pending.keySet())
            if (k.equalsIgnoreCase(p) || k.equalsIgnoreCase("." + p) || ("." + k).equalsIgnoreCase(p)) { p = k; break; }
        return p;
    }

    /** @return Fehlermeldung oder null bei Erfolg */
    public static String settle(String player, boolean win) {
        if (player != null && (player.equalsIgnoreCase("all") || player.equalsIgnoreCase("alle"))) {
            int n = Stats.pending.size() + Stats.queuedCount();
            if (n == 0) return "Keine offene Zahlung.";
            for (int guard = 0; guard < 10000 && !Stats.pending.isEmpty(); guard++)
                settle(Stats.pending.keySet().iterator().next(), win);
            return n + " Zahlungen abgeschlossen.";
        }
        String p = findPending(player);
        Long bet = p == null ? null : Stats.pending.remove(p);
        if (bet == null) return "Keine offene Zahlung" + (p != null ? " von " + p : "") + ".";
        Config cfg = Config.get();
        Stats.rounds++;
        if (win) {
            long payout = Math.round(bet * cfg.winMultiplier);
            Stats.payouts += payout;
            Stats.wins++;
            Stats.recordRound(p, bet, true, payout);
            Stats.finish(p, payout, true);
            effect(true, p, payout);
            if (cfg.autoPay && payout > 0) sendPay(p, payout);
        } else {
            Stats.losses++;
            Stats.recordRound(p, bet, false, 0);
            Stats.finish(p, bet, false);
            effect(false, p, bet);
        }
        promote(p);
        fixLast(p);
        return null;
    }

    /** /payback [Spieler|all]: Einsatz sofort per /pay zurück (kein Gewinn/Verlust, keine Runde). */
    public static String payback(String player) {
        if (player != null && (player.equalsIgnoreCase("all") || player.equalsIgnoreCase("alle"))) {
            int n = Stats.pending.size() + Stats.queuedCount();
            if (n == 0) return "Keine offene Zahlung.";
            for (int guard = 0; guard < 10000 && !Stats.pending.isEmpty(); guard++)
                payback(Stats.pending.keySet().iterator().next());
            chat(n + " Zahlungen werden zurückgezahlt.");
            return null;
        }
        String p = findPending(player);
        Long bet = p == null ? null : Stats.pending.remove(p);
        if (bet == null) return "Keine offene Zahlung" + (p != null ? " von " + p : "") + ".";
        Stats.recordPayout(p, bet);
        sendPay(p, bet);
        promote(p);
        fixLast(p);
        chat("Zurückgezahlt: " + Stats.fmt(bet) + " an " + p);
        return null;
    }

    private static void effect(boolean win, String player, long amount) {
        Config cfg = Config.get();
        Hud.flash(win ? Theme.GOOD : Theme.BAD);
        if (cfg.effects) Hud.overlay(win, win ? "GEWONNEN" : "VERLOREN", player + "  ·  " + Stats.fmt(amount));
        if (cfg.sound) playId(win ? "entity.player.levelup" : "entity.villager.no");
    }

    /** Zufallszahl 1..max (nur für dich sichtbar). */
    public static void roll(int max) {
        int v = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, max + 1);
        int col = v == max ? 0xFF4ADE80 : v == 1 ? 0xFFFB7185 : 0xFF7DD3FC;
        Notify.push("Roll 1–" + max, String.valueOf(v), col);
        chatLong("Roll (1–" + max + "): " + v);
    }

    public static void coinflip() {
        boolean heads = java.util.concurrent.ThreadLocalRandom.current().nextBoolean();
        Notify.push("Münzwurf", heads ? "KOPF" : "ZAHL", heads ? 0xFF7DD3FC : 0xFFFBBF24);
        chatLong("Münzwurf: " + (heads ? "Kopf" : "Zahl"));
    }
}
