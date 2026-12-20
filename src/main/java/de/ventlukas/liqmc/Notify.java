package de.ventlukas.liqmc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Kleine Benachrichtigungen (Toasts) unten rechts im Spiel. */
public final class Notify {
    private record T(String title, String msg, long at, int color) {}
    private static final List<T> LIST = new ArrayList<>();
    private static final long LIFE = 3800;

    private Notify() {}

    /** Toasts unten rechts sind aus (gewünscht): push macht nichts mehr. */
    public static synchronized void push(String title, String msg, int color) {
        if (true) return;
        LIST.add(new T(title, msg, System.currentTimeMillis(), color));
        while (LIST.size() > 5) LIST.remove(0);
    }

    public static synchronized void render(GuiGraphicsExtractor ctx, Font tr, Minecraft mc) {
        long now = System.currentTimeMillis();
        LIST.removeIf(t -> now - t.at() > LIFE);
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        int y = sh - 40;
        for (int i = LIST.size() - 1; i >= 0; i--) {
            T t = LIST.get(i);
            long el = now - t.at();
            String m = tr.plainSubstrByWidth(t.msg(), 200);
            int w = Math.max(tr.width(m), tr.width(t.title())) + 16, h = 26;
            float in = Math.min(1f, el / 250f), out = el > LIFE - 300 ? (LIFE - el) / 300f : 1f;
            int x = (int) (sw - 6 - w * in * Math.max(0f, out));
            Theme.panel(ctx, x, y - h, w, h);
            Theme.roundOutline(ctx, x, y - h, w, h, 6, Theme.alpha(t.color(), 0xC0));
            ctx.text(tr, t.title(), x + 8, y - h + 4, t.color(), true);
            ctx.text(tr, m, x + 8, y - h + 14, Theme.TEXT, true);
            y -= h + 4;
        }
    }
}
