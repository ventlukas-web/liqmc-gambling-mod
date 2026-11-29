package de.ventlukas.liqmc;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Logo der LiqMC Mod: dein Profilbild (abgerundet). */
public final class Logo {
    private static final Identifier TEX = Identifier.of(LiqMod.ID, "textures/gui/logo.png");

    private Logo() {}

    public static void draw(DrawContext ctx, int x, int y, int s) {
        if (s < 4) return;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX, x, y, 0f, 0f, s, s, s, s);
    }
}
