package de.ventlukas.liqmc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Gamble-HUD wie früher im Toasty Client: Stats-Karte, Zahlungs-Liste, GEWONNEN/VERLOREN-Banner, Gewinner-Popup, Konfetti, Toasts. */
public class Hud {
    public static long flashUntil;
    public static int flashColor = Theme.BLUE;

    /** Zuletzt gezeichnete Position/Größe je HUD-Element {x, y, w, h} (für das Verschieben im Chat). */
    public static final java.util.Map<String, float[]> BOUNDS = new java.util.LinkedHashMap<>();

    static float[] place(String id, float defX, float defY, float bw, float bh, MinecraftClient mc) {
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        float[] f = Config.get().hudPos.get(id);
        float x = (f != null && f.length >= 2) ? f[0] * sw : defX;
        float y = (f != null && f.length >= 2) ? f[1] * sh : defY;
        x = Math.max(0, Math.min(sw - bw, x));
        y = Math.max(0, Math.min(sh - bh, y));
        BOUNDS.put(id, new float[]{x, y, bw, bh});
        return new float[]{x, y};
    }

    private static String ovTitle = "", ovSub = "";
    private static int ovColor;
    private static long ovStart = -100000;
    private static final long OV_MS = 2800;

    private static final class P { float x, y, vx, vy, size; int color; }
    private static final List<P> parts = new ArrayList<>();
    private static final Random RND = new Random();
    private static long lastNano = System.nanoTime();

    public static void flash(int argb) {
        flashColor = argb;
        flashUntil = System.currentTimeMillis() + 1500;
    }

    private static String wLabel = "", wName = "", wSub = "";
    private static long wStart = -100000;
    private static final long W_MS = 6500;

    /** Großes Gewinner-Popup in der Mitte (Auktion). */
    public static void winner(String label, String name, String sub) {
        wLabel = label; wName = name; wSub = sub; wStart = System.currentTimeMillis();
        ovStart = -100000;
        if (Config.get().confetti) burst(220, 120, 60, 50, 110, true);
    }

    public static void overlay(boolean win, String title, String sub) {
        ovTitle = title; ovSub = sub;
        ovColor = win ? Theme.GOOD : Theme.BAD;
        ovStart = System.currentTimeMillis();
        if (win && Config.get().confetti) burst(110, 60, 40, 60, 90, false);
    }

    private static void burst(int n, float spreadY, float vx, float vy0, float vyR, boolean gold) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getScaledWidth();
        for (int i = 0; i < n; i++) {
            P p = new P();
            p.x = RND.nextFloat() * w; p.y = -10 - RND.nextFloat() * spreadY;
            p.vx = (RND.nextFloat() - 0.5f) * vx; p.vy = vy0 + RND.nextFloat() * vyR;
            p.size = 2 + RND.nextInt(gold ? 4 : 3);
            p.color = gold && RND.nextInt(5) == 0 ? 0xFFFFD54A : Theme.lerp(Theme.PURPLE, Theme.BLUE, RND.nextFloat());
            parts.add(p);
        }
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float[] auc = BOUNDS.get("auction");
        BOUNDS.clear();
        if (auc != null) BOUNDS.put("auction", auc);
        long nowN = System.nanoTime();
        float dt = Math.min(0.1f, (nowN - lastNano) / 1e9f);
        lastNano = nowN;
        if (mc.options.hudHidden) return;
        Config cfg = Config.get();
        TextRenderer tr = mc.textRenderer;
        if (cfg.hud) renderStats(ctx, tr, mc, cfg);
        if (cfg.payHud) renderPay(ctx, tr, mc, cfg);
        renderConfetti(ctx, mc, dt);
        renderOverlay(ctx, tr, mc);
        renderWinner(ctx, tr, mc);
        Notify.render(ctx, tr, mc);
    }

    private static void renderStats(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config cfg) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Einnahmen", Stats.fmt(Stats.income)});
        rows.add(new String[]{"Auszahlung", Stats.fmt(Stats.payouts)});
        rows.add(new String[]{"Profit", Stats.fmt(Stats.profit())});
        rows.add(new String[]{"Runden", Stats.rounds + "  (W" + Stats.wins + "/L" + Stats.losses + ")"});
        rows.add(new String[]{"Winrate", String.format(java.util.Locale.ROOT, "%.1f%%", Stats.winrate())});
        rows.add(new String[]{"Offen", String.valueOf(Stats.pending.size() + Stats.queuedCount())});

        String title = "LiqMC Gamble";
        int w = tr.getWidth(title) + 14;
        for (String[] r : rows) w = Math.max(w, tr.getWidth(r[0]) + 14 + tr.getWidth(r[1]));
        int pad = 6, h = 18 + rows.size() * 11 + pad - 2;

        float[] pos = place("stats", 6, 6, (w + pad * 2) * cfg.hudScale, h * cfg.hudScale, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(cfg.hudScale, cfg.hudScale);
        Theme.panel(ctx, 0, 0, w + pad * 2, h);
        Logo.draw(ctx, pad, 5, 10);
        Theme.gradientText(ctx, tr, title, pad + 14, 6);
        int y = 18;
        for (String[] r : rows) {
            int vc = Theme.TEXT;
            if (r[0].equals("Profit")) vc = Stats.profit() >= 0 ? Theme.GOOD : Theme.BAD;
            ctx.drawTextWithShadow(tr, r[0], pad, y, Theme.MUTED);
            ctx.drawTextWithShadow(tr, r[1], w + pad - tr.getWidth(r[1]), y, vc);
            y += 11;
        }
        if (System.currentTimeMillis() < flashUntil)
            Theme.roundOutline(ctx, 0, 0, w + pad * 2, h, 6, Theme.alpha(flashColor, 0xFF));
        ctx.getMatrices().popMatrix();
    }

    private record Row(String name, String amount, String state, int color) {}

    /** Zahlungs-Liste: fertige Zahlungen kurz oben, darunter alle wartenden (jede Zahlung einzeln). */
    private static void renderPay(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config cfg) {
        long now = System.currentTimeMillis();
        List<Row> rows = new ArrayList<>();
        List<Stats.Done> d = Stats.done;
        for (int i = d.size() - 1; i >= 0 && rows.size() < 4; i--) {
            Stats.Done e = d.get(i);
            if (now - e.at() > 6000) break;
            boolean win = e.result() == 1;
            rows.add(new Row(e.name(), Stats.fmt(e.amount()), win ? "bezahlt" : "verloren", win ? Theme.GOOD : Theme.BAD));
        }
        int shown = 0, total = Stats.pending.size() + Stats.queuedCount();
        outer:
        for (var e : Stats.pending.entrySet()) {
            if (shown >= 24) break;
            shown++;
            rows.add(new Row(e.getKey(), Stats.fmt(e.getValue()), "wartend " + Stats.clock(Stats.waitedSec(e.getKey())), 0xFFFBBF24));
            var q = Stats.queued.get(e.getKey());
            if (q != null) for (long amt : q) {
                if (shown >= 24) break outer;
                shown++;
                rows.add(new Row(e.getKey(), Stats.fmt(amt), "in Reihe", 0xFFFBBF24));
            }
        }
        if (total > shown) rows.add(new Row("+" + (total - shown) + " weitere wartend", "", "", Theme.MUTED));
        if (rows.isEmpty()) rows.add(new Row("keine offenen Zahlungen", "", "", Theme.MUTED));

        String title = "Zahlungen";
        int pad = 6, w = Math.max(110, tr.getWidth(title));
        for (Row r : rows) w = Math.max(w, tr.getWidth(r.name()) + 10 + tr.getWidth(r.amount()) + 10 + tr.getWidth(r.state()));
        int h = 18 + rows.size() * 11 + pad - 2, bw = w + pad * 2;
        int sw = mc.getWindow().getScaledWidth();
        float[] pos = place("pay", sw - bw * cfg.hudScale - 6, 6, bw * cfg.hudScale, h * cfg.hudScale, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(cfg.hudScale, cfg.hudScale);
        Theme.panel(ctx, 0, 0, bw, h);
        Theme.gradientText(ctx, tr, title, pad, 6);
        int y = 18;
        for (Row r : rows) {
            ctx.drawTextWithShadow(tr, r.name(), pad, y, r.amount().isEmpty() ? r.color() : Theme.TEXT);
            if (!r.amount().isEmpty()) {
                int sx = pad + w - tr.getWidth(r.state());
                ctx.drawTextWithShadow(tr, r.state(), sx, y, r.color());
                ctx.drawTextWithShadow(tr, r.amount(), sx - 10 - tr.getWidth(r.amount()), y, Theme.BLUE);
            }
            y += 11;
        }
        ctx.getMatrices().popMatrix();
    }

    private static void renderWinner(DrawContext ctx, TextRenderer tr, MinecraftClient mc) {
        long el = System.currentTimeMillis() - wStart;
        if (el < 0 || el > W_MS) return;
        float t = el / (float) W_MS;
        float a = t < 0.06f ? t / 0.06f : (t > 0.85f ? (1f - t) / 0.15f : 1f);
        int alpha = (int) (255 * Math.max(0, Math.min(1, a)));
        if (alpha < 8) return;
        float in = Math.min(1f, el / 380f);
        float pop = in < 1f ? (float) (1 + 0.18 * Math.sin(in * Math.PI)) * (0.55f + 0.45f * in) : 1f;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        float nameScale = 4f;
        int nameW = (int) (tr.getWidth(wName) * nameScale);
        int head = 40;
        int pw = Math.min(sw - 16, Math.max(Math.max(nameW + head + 50, (int) (tr.getWidth(wSub) * 1.5f) + 60), 260));
        int ph = 104;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(sw / 2f, sh * 0.36f);
        ctx.getMatrices().scale(pop, pop);
        int x0 = -pw / 2, y0 = -ph / 2;
        Theme.panel(ctx, x0, y0, pw, ph, Math.max(1, alpha * 19 / 20));
        float pulse = (float) (0.5 + 0.5 * Math.sin(el / 160.0));
        Theme.roundOutline(ctx, x0, y0, pw, ph, 14, Theme.alpha(Theme.lerp(0xFFFFD54A, Theme.PURPLE, pulse), alpha));
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, y0 + 9);
        ctx.getMatrices().scale(1.4f, 1.4f);
        ctx.drawTextWithShadow(tr, wLabel, -tr.getWidth(wLabel) / 2, 0, Theme.alpha(0xFFFFD54A, alpha));
        ctx.getMatrices().popMatrix();
        int rowW = head + 10 + nameW;
        int hx = -rowW / 2, hy = y0 + 28;
        boolean drewHead = false;
        try {
            var ne = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(wName);
            if (ne != null) { net.minecraft.client.gui.PlayerSkinDrawer.draw(ctx, ne.getSkinTextures(), hx, hy, head); drewHead = true; }
        } catch (Throwable ignored) {}
        if (!drewHead) { rowW = nameW; hx = -rowW / 2 - head - 10; }
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(hx + head + 10, hy + 2);
        ctx.getMatrices().scale(nameScale, nameScale);
        Theme.gradientText(ctx, tr, wName, 0, 0);
        ctx.getMatrices().popMatrix();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, y0 + ph - 22);
        ctx.getMatrices().scale(1.5f, 1.5f);
        ctx.drawTextWithShadow(tr, wSub, -tr.getWidth(wSub) / 2, 0, Theme.alpha(Theme.TEXT, alpha));
        ctx.getMatrices().popMatrix();
        ctx.getMatrices().popMatrix();
    }

    private static void renderConfetti(DrawContext ctx, MinecraftClient mc, float dt) {
        if (parts.isEmpty()) return;
        int h = mc.getWindow().getScaledHeight();
        parts.removeIf(p -> p.y > h + 10);
        for (P p : parts) {
            p.x += p.vx * dt; p.y += p.vy * dt;
            int s = (int) p.size;
            Theme.roundRectExact(ctx, (int) p.x, (int) p.y, s, s, s / 2, p.color);
        }
    }

    private static void renderOverlay(DrawContext ctx, TextRenderer tr, MinecraftClient mc) {
        long el = System.currentTimeMillis() - ovStart;
        if (el < 0 || el > OV_MS) return;
        float t = el / (float) OV_MS;
        float a = t < 0.1f ? t / 0.1f : (t > 0.7f ? (1f - t) / 0.3f : 1f);
        float pop = t < 0.15f ? 0.6f + 0.4f * (t / 0.15f) : 1f;
        int alpha = (int) (255 * Math.max(0, Math.min(1, a)));
        if (alpha < 8) return;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        int cy = sh / 4, bandH = 58;
        int pw = Math.min(sw - 20, Math.max(tr.getWidth(ovTitle) * 3 + 70, tr.getWidth(ovSub) + 60));
        int px = (sw - pw) / 2, py = cy - bandH / 2;
        Theme.panel(ctx, px, py, pw, bandH, Math.max(1, alpha * 9 / 10));
        Theme.roundOutline(ctx, px, py, pw, bandH, 12, Theme.alpha(ovColor, alpha));
        float scale = 3f * pop;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(sw / 2f, cy - 14);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTextWithShadow(tr, ovTitle, -tr.getWidth(ovTitle) / 2, 0, Theme.alpha(ovColor, alpha));
        ctx.getMatrices().popMatrix();
        ctx.drawTextWithShadow(tr, ovSub, (sw - tr.getWidth(ovSub)) / 2, cy + 12, Theme.alpha(Theme.TEXT, alpha));
    }
}
