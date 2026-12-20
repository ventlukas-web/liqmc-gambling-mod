package de.ventlukas.liqmc;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Logo der LiqMC Mod: dein Profilbild (abgerundet). */
public final class Logo {
    private static final Identifier TEX = Identifier.fromNamespaceAndPath(LiqMod.ID, "textures/gui/logo.png");

    private Logo() {}

    public static void draw(GuiGraphicsExtractor ctx, int x, int y, int s) {
        if (s < 4) return;
        ctx.blit(RenderPipelines.GUI_TEXTURED, TEX, x, y, 0f, 0f, s, s, s, s);
    }
}
