package de.ventlukas.liqmc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auktions-HUD: Karte mit Logo, Item, Zeitbalken, Höchstgebot, Mindestgebot, Sofortkauf/Mindestpreis,
 * Top 3, Live-Gebotsverlauf und Warteschlange. Verschiebbar im HUD-Editor. Dazu großer Countdown in der Mitte.
 */
public final class AuctionHud {
    private AuctionHud() {}

    private record Row(String l, String r, int color) {}

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        Config c = Config.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || !c.aucHud) return;
                TextRenderer tr = mc.textRenderer;
        boolean editing = mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen;
        if (!Auction.active && Auction.queue.isEmpty() && editing) {
            preview(ctx, tr, mc, c);
            return;
        }
        if (Auction.active) {
            card(ctx, tr, mc, c);
            if (c.aucBigCountdown) bigCountdown(ctx, tr, mc);
        } else if (!Auction.queue.isEmpty()) {
            queueCard(ctx, tr, mc, c);
        } else idleCard(ctx, tr, mc, c);
    }

    private static float[] defaultPos(MinecraftClient mc, Config c, float fw, float fh) {
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        return switch (c.aucCorner) {
            case "top_left" -> new float[]{6, 6};
            case "top_right" -> new float[]{sw - fw - 6, 6};
            case "bottom_right" -> new float[]{sw - fw - 6, sh - fh - 40};
            case "mid_left" -> new float[]{6, (sh - fh) / 2};
            default -> new float[]{sw - fw - 6, (sh - fh) / 2};
        };
    }

    private static void card(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config c) {
        long now = System.currentTimeMillis();
        long left = Auction.left();
        boolean urgent = left < 10_000 && !Auction.paused;
        boolean hasBid = Auction.bestName != null;
        long need = hasBid ? Auction.best + Math.max(1, c.aucMinRaise) : Auction.startBid;

        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Höchstgebot", hasBid ? Auction.fmt(Auction.best) : Auction.fmt(Auction.startBid) + " (Start)", Theme.GOOD));
        rows.add(new Row("Meistbietender", hasBid ? Auction.bestName : "–", hasBid ? Theme.GOOD : Theme.MUTED));
        rows.add(new Row("Insgesamt geboten", Auction.fmt(Auction.total()) + "  ·  " + Auction.bids.size() + " Bieter", Theme.BLUE));
        rows.add(new Row("Nächstes Gebot ab", Auction.fmt(need), Theme.TEXT));
        if (Auction.buyNow > 0) rows.add(new Row("Sofortkauf", Auction.fmt(Auction.buyNow), Theme.BLUE));
        if (Auction.reserve > 0) {
            boolean met = hasBid && Auction.best >= Auction.reserve;
            rows.add(new Row("Mindestpreis", met ? "erreicht" : "noch nicht", met ? Theme.GOOD : Theme.BAD));
        }
        if (c.aucAntiSnipe) {
            boolean hit = now < Auction.snipeFlashUntil;
            rows.add(new Row("Anti-Snipe", hit ? "+ Zeit! wieder " + c.aucSnipeTo + "s" : "letzte " + c.aucSnipeWindow + "s → " + c.aucSnipeTo + "s",
                hit ? Theme.BAD : Theme.MUTED));
        }
        List<Map.Entry<String, Long>> top = Auction.top();
        int n = Math.min(3, top.size());
        for (int i = 0; i < n; i++)
            rows.add(new Row((i + 1) + ". " + top.get(i).getKey(), Auction.fmt(top.get(i).getValue()), i == 0 ? Theme.GOOD : Theme.TEXT));

        List<Row> feed = new ArrayList<>();
        if (c.aucFeed) {
            for (int i = 0; i < Math.min(4, Auction.feed.size()); i++) {
                Auction.Bid b = Auction.feed.get(i);
                long ago = (now - b.at()) / 1000;
                String r = "+" + Auction.fmt(b.amount()) + (b.total() != b.amount() ? " = " + Auction.fmt(b.total()) : "") + "  ·  " + ago + "s";
                feed.add(new Row(b.name(), r, b.top() ? Theme.GOOD : Theme.MUTED));
            }
        }
        String next = !Auction.queue.isEmpty() ? "Danach: " + Auction.queue.get(0).item() + (Auction.queue.size() > 1 ? " (+" + (Auction.queue.size() - 1) + ")" : "") : null;

        String title = Auction.item;
        String time = Auction.paused ? "PAUSE" : Auction.mmss(left);
        int pad = 7;
        int w = Math.max(150, Math.min(240, tr.getWidth(title) + 12 + tr.getWidth(time) * 2 + 16));
        for (Row r : rows) w = Math.max(w, Math.min(260, tr.getWidth(r.l()) + 14 + tr.getWidth(r.r())));
        for (Row r : feed) w = Math.max(w, Math.min(260, tr.getWidth(r.l()) + 14 + tr.getWidth(r.r())));
        int h = pad + 12 + 4 + 16 + 6 + rows.size() * 11 + (feed.isEmpty() ? 0 : 14 + feed.size() * 10) + (next == null ? 0 : 13) + pad - 2;
        int bw = w + pad * 2;

        float s = c.hudScale;
        float[] d = defaultPos(mc, c, bw * s, h * s);
        float[] pos = Hud.place("auction", d[0], d[1], bw * s, h * s, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(s, s);

        Theme.panel(ctx, 0, 0, bw, h);
        boolean flash = now < Auction.flashUntil;
        int edge = flash ? Theme.GOOD : urgent ? Theme.BAD : Theme.alpha(Theme.PURPLE, 0x90);
        Theme.roundOutline(ctx, 0, 0, bw, h, 6, edge);

        // Kopfzeile: Logo + "AUKTION" + Zeit gross rechts
        Logo.draw(ctx, pad, pad, 10);
        Theme.gradientText(ctx, tr, "AUKTION", pad + 14, pad + 1);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pad + w, pad - 1);
        ctx.getMatrices().scale(1.5f, 1.5f);
        ctx.drawTextWithShadow(tr, time, -tr.getWidth(time), 0, urgent ? Theme.BAD : Auction.paused ? Theme.MUTED : Theme.TEXT);
        ctx.getMatrices().popMatrix();

        // Item-Name
        int y = pad + 16;
        String t = tr.getWidth(title) > w ? tr.trimToWidth(title, w - 6) + "…" : title;
        ctx.drawTextWithShadow(tr, t, pad, y, Theme.BLUE);
        y += 12;

        // Zeitbalken
        float frac = Auction.durationMs <= 0 ? 0 : Math.min(1f, left / (float) Auction.durationMs);
        Theme.roundRectExact(ctx, pad, y, w, 4, 2, Theme.alpha(0xFFFFFFFF, 0x30));
        int fill = Math.max(4, Math.round(w * frac));
        int barCol = urgent ? Theme.BAD : Theme.lerp(Theme.BLUE, Theme.PURPLE, 1f - frac);
        if (frac > 0) Theme.roundRectExact(ctx, pad, y, fill, 4, 2, barCol);
        y += 10;

        for (Row r : rows) {
            ctx.drawTextWithShadow(tr, r.l(), pad, y, Theme.MUTED);
            ctx.drawTextWithShadow(tr, r.r(), pad + w - tr.getWidth(r.r()), y, r.color());
            y += 11;
        }
        if (!feed.isEmpty()) {
            y += 3;
            ctx.fill(pad, y, pad + w, y + 1, Theme.alpha(0xFFFFFFFF, 0x30));
            y += 4;
            ctx.drawTextWithShadow(tr, "Letzte Gebote", pad, y, Theme.MUTED);
            y += 10;
            for (Row r : feed) {
                ctx.drawTextWithShadow(tr, r.l(), pad, y, r.color());
                ctx.drawTextWithShadow(tr, r.r(), pad + w - tr.getWidth(r.r()), y, Theme.TEXT);
                y += 10;
            }
        }
        if (next != null) {
            y += 3;
            ctx.drawTextWithShadow(tr, tr.trimToWidth(next, w), pad, y, Theme.MUTED);
        }
        ctx.getMatrices().popMatrix();
    }

    /** Platzhalter im HUD-Editor, damit man das Auktions-HUD auch ohne laufende Auktion verschieben kann. */
    private static void preview(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config c) {
        int pad = 7, w = 160, h = 76, bw = w + pad * 2;
        float s = c.hudScale;
        float[] d = defaultPos(mc, c, bw * s, h * s);
        float[] pos = Hud.place("auction", d[0], d[1], bw * s, h * s, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(s, s);
        Theme.panel(ctx, 0, 0, bw, h);
        Logo.draw(ctx, pad, pad, 10);
        Theme.gradientText(ctx, tr, "AUKTION", pad + 14, pad + 1);
        ctx.drawTextWithShadow(tr, "Vorschau", pad + w - tr.getWidth("Vorschau"), pad + 1, Theme.MUTED);
        ctx.drawTextWithShadow(tr, "Hier erscheint das", pad, pad + 20, Theme.TEXT);
        ctx.drawTextWithShadow(tr, "Auktions-HUD.", pad, pad + 31, Theme.TEXT);
        ctx.drawTextWithShadow(tr, "Ziehen zum Verschieben", pad, pad + 50, Theme.MUTED);
        ctx.getMatrices().popMatrix();
    }

    /** Keine Auktion: kleine Karte mit letzter Auktion, Erlös und Start-Hinweis (an/aus mit K). */
    private static void idleCard(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config c) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Status", "keine Auktion", Theme.MUTED));
        List<Auction.Entry> h = Auction.history();
        if (!h.isEmpty()) {
            Auction.Entry e = h.get(0);
            rows.add(new Row("Zuletzt", e.item, Theme.BLUE));
            rows.add(new Row("Ergebnis", e.winner == null ? "nicht verkauft" : e.winner + "  ·  " + Auction.fmt(e.amount),
                e.winner == null ? Theme.BAD : Theme.GOOD));
            long sum = 0; int sold = 0;
            for (Auction.Entry x : h) if (x.winner != null) { sum += x.amount; sold++; }
            rows.add(new Row("Erlös gesamt", Auction.fmt(sum) + "  ·  " + sold + " verkauft", Theme.TEXT));
        }
        String hint1 = "/action start <start> <dauer> <item>", hint2 = "K = Auktions-Menü";
        int pad = 7, w = Math.max(150, tr.getWidth(hint1));
        for (Row r : rows) w = Math.max(w, Math.min(260, tr.getWidth(r.l()) + 14 + tr.getWidth(r.r())));
        int h2 = pad + 16 + rows.size() * 11 + 4 + 20 + pad - 2, bw = w + pad * 2;
        float s = c.hudScale;
        float[] d = defaultPos(mc, c, bw * s, h2 * s);
        float[] pos = Hud.place("auction", d[0], d[1], bw * s, h2 * s, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(s, s);
        Theme.panel(ctx, 0, 0, bw, h2);
        Logo.draw(ctx, pad, pad, 10);
        Theme.gradientText(ctx, tr, "AUKTION", pad + 14, pad + 1);
        int y = pad + 16;
        for (Row r : rows) {
            ctx.drawTextWithShadow(tr, r.l(), pad, y, Theme.MUTED);
            String rv = tr.getWidth(r.r()) > w - tr.getWidth(r.l()) - 14 ? tr.trimToWidth(r.r(), w - tr.getWidth(r.l()) - 20) + "…" : r.r();
            ctx.drawTextWithShadow(tr, rv, pad + w - tr.getWidth(rv), y, r.color());
            y += 11;
        }
        y += 3;
        ctx.fill(pad, y, pad + w, y + 1, Theme.alpha(0xFFFFFFFF, 0x30));
        y += 4;
        ctx.drawTextWithShadow(tr, tr.trimToWidth(hint1, w), pad, y, Theme.MUTED);
        ctx.drawTextWithShadow(tr, hint2, pad, y + 10, Theme.MUTED);
        ctx.getMatrices().popMatrix();
    }

    private static void queueCard(DrawContext ctx, TextRenderer tr, MinecraftClient mc, Config c) {
        long in = Auction.queueStartsIn();
        String l1 = "Nächste Auktion: " + Auction.queue.get(0).item();
        String l2 = (in >= 0 ? "startet in " + Auction.mmss(in) : "/action queue next zum Starten") + "  ·  " + Auction.queue.size() + " in der Warteschlange";
        int pad = 6, w = Math.min(240, Math.max(tr.getWidth(l1) + 14, tr.getWidth(l2))), h = pad * 2 + 20, bw = w + pad * 2;
        float s = c.hudScale;
        float[] d = defaultPos(mc, c, bw * s, h * s);
        float[] pos = Hud.place("auction", d[0], d[1], bw * s, h * s, mc);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pos[0], pos[1]);
        ctx.getMatrices().scale(s, s);
        Theme.panel(ctx, 0, 0, bw, h);
        Logo.draw(ctx, pad, pad, 9);
        ctx.drawTextWithShadow(tr, tr.trimToWidth(l1, w - 12), pad + 12, pad, Theme.BLUE);
        ctx.drawTextWithShadow(tr, tr.trimToWidth(l2, w), pad, pad + 11, Theme.MUTED);
        ctx.getMatrices().popMatrix();
    }

    /** Letzte 5 Sekunden: große Zahl in der Bildschirmmitte, oben. */
    private static void bigCountdown(DrawContext ctx, TextRenderer tr, MinecraftClient mc) {
        if (Auction.paused) return;
        long left = Auction.left();
        if (left > 5000 || left <= 0) return;
        int sec = (int) ((left + 999) / 1000);
        float part = (left % 1000) / 1000f;              // 1 -> 0 innerhalb jeder Sekunde
        float scale = 3.0f + 1.5f * part;
        int alpha = (int) (110 + 145 * part);
        String s = String.valueOf(sec);
        int sw = mc.getWindow().getScaledWidth();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(sw / 2f, 38);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTextWithShadow(tr, s, -tr.getWidth(s) / 2, 0, Theme.alpha(sec <= 3 ? Theme.BAD : Theme.BLUE, alpha));
        ctx.getMatrices().popMatrix();
    }
}
