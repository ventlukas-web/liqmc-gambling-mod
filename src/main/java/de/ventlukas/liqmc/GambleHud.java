package de.ventlukas.liqmc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/** Eckiges HUD oben links: keine Rundungen, deckender dunkler Kasten mit Akzentleiste. */
public final class GambleHud {
    private static final int BG = 0xD0101418;
    private static final int BORDER = 0xFF2A3440;
    private static final int ACCENT = 0xFF00C8FF;
    private static final int LABEL = 0xFF8A97A6;
    private static final int VALUE = 0xFFFFFFFF;
    private static final int GREEN = 0xFF4CE08A;
    private static final int RED = 0xFFFF5A5A;

    private GambleHud() {}

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!GambleState.hud || mc.options.hudHidden || mc.player == null) return;
        TextRenderer tr = mc.textRenderer;

        String[][] rows = {
                {"Einsatz", Amount.format(GambleState.einsatz)},
                {"Min / Max", Amount.format(GambleState.min) + " / " + (GambleState.max > 0 ? Amount.format(GambleState.max) : "-")},
                {"W / L", GambleState.wins + " / " + GambleState.losses + "  (" + GambleState.winrate() + ")"},
        };
        String profit = Amount.signed(GambleState.profit);

        int pad = 5, line = 11, x = 4, y = 4;
        int width = tr.getWidth("LIQMC GAMBLING") + 20;
        for (String[] r : rows) width = Math.max(width, tr.getWidth(r[0]) + tr.getWidth(r[1]) + 24);
        width = Math.max(width, tr.getWidth("Profit") + tr.getWidth(profit) + 24);
        int height = pad + 12 + rows.length * line + 4 + line + pad - 2;

        ctx.fill(x - 1, y - 1, x + width + 1, y + height + 1, BORDER);
        ctx.fill(x, y, x + width, y + height, BG);
        ctx.fill(x, y, x + width, y + 2, ACCENT);

        int cy = y + pad;
        ctx.drawTextWithShadow(tr, "LIQMC GAMBLING", x + pad, cy, ACCENT);
        cy += 12;
        for (String[] r : rows) {
            ctx.drawTextWithShadow(tr, r[0], x + pad, cy, LABEL);
            ctx.drawTextWithShadow(tr, r[1], x + width - pad - tr.getWidth(r[1]), cy, VALUE);
            cy += line;
        }
        ctx.fill(x + pad, cy, x + width - pad, cy + 1, BORDER);
        cy += 4;
        int col = GambleState.profit > 0 ? GREEN : GambleState.profit < 0 ? RED : VALUE;
        ctx.drawTextWithShadow(tr, "Profit", x + pad, cy, LABEL);
        ctx.drawTextWithShadow(tr, profit, x + width - pad - tr.getWidth(profit), cy, col);
    }
}
