package de.ventlukas.liqmc;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Vanilla-Design: eckige, dunkle, halbdurchsichtige Kästen und die normalen Minecraft-Textfarben. Keine runden Ecken. */
public final class Theme {
    public static int PURPLE = 0xFFFFFF55;   // Überschriften (Vanilla-Gelb)
    public static int BLUE = 0xFF55FFFF;     // Werte (Vanilla-Aqua)
    public static final int TEXT = 0xFFFFFFFF;
    public static final int MUTED = 0xFFAAAAAA;
    public static final int GOOD = 0xFF55FF55;
    public static final int BAD = 0xFFFF5555;

    private Theme() {}

    public static int lerp(int a, int b, float t) {
        int r = 0;
        for (int s = 24; s >= 0; s -= 8) {
            int ca = (a >> s) & 0xFF, cb = (b >> s) & 0xFF;
            r |= ((int) (ca + (cb - ca) * t) & 0xFF) << s;
        }
        return r;
    }

    public static int alpha(int color, int a) {
        return (color & 0xFFFFFF) | ((Math.max(0, Math.min(255, a))) << 24);
    }

    /** Eckiger Kasten wie der Vanilla-Chat-Hintergrund. */
    public static void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int bgAlpha) {
        ctx.fill(x, y, x + w, y + h, alpha(0xFF000000, 0x90 * Math.max(0, Math.min(255, bgAlpha)) / 255));
    }

    public static void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h) { panel(ctx, x, y, w, h, 255); }

    /** Eckig gefülltes Rechteck (Radius wird ignoriert). */
    public static void roundRectExact(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r, int color) {
        ctx.fill(x, y, x + w, y + h, color);
    }

    /** 1-Pixel-Rahmen, eckig (Radius wird ignoriert). */
    public static void roundOutline(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r, int c) {
        ctx.fill(x, y, x + w, y + 1, c);
        ctx.fill(x, y + h - 1, x + w, y + h, c);
        ctx.fill(x, y + 1, x + 1, y + h - 1, c);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    /** Textfeld-Hintergrund wie in Vanilla: schwarz mit grauem (fokussiert weißem) Rahmen. */
    public static void fieldBg(GuiGraphicsExtractor ctx, int x, int y, int w, int h, boolean focused) {
        ctx.fill(x, y, x + w, y + h, 0xFF000000);
        roundOutline(ctx, x, y, w, h, 0, focused ? 0xFFFFFFFF : 0xFFA0A0A0);
    }

    /** Eckiger Schalter. */
    public static void toggleSwitch(GuiGraphicsExtractor ctx, int x, int y, boolean on) {
        int w = 24, h = 12;
        ctx.fill(x, y, x + w, y + h, on ? 0xFF2E7D32 : 0xFF3A3A3A);
        roundOutline(ctx, x, y, w, h, 0, 0xFF000000);
        int kx = on ? x + w - h : x;
        ctx.fill(kx + 1, y + 1, kx + h - 1, y + h - 1, 0xFFC6C6C6);
        ctx.fill(kx + 1, y + h - 2, kx + h - 1, y + h - 1, 0xFF555555);
    }

    /** Überschrift (einfarbig, Vanilla-Gelb). Rückgabe = Breite. */
    public static int gradientText(GuiGraphicsExtractor ctx, Font tr, String s, int x, int y) {
        ctx.text(tr, s, x, y, PURPLE, true);
        return tr.width(s);
    }
}
