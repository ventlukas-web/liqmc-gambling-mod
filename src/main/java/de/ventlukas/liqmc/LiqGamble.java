package de.ventlukas.liqmc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class LiqGamble implements ClientModInitializer {
    public static final String MOD_ID = "liqmc_gambling";
    public static final Logger LOG = LoggerFactory.getLogger("LiqMC Gambling");

    @Override
    public void onInitializeClient() {
        GambleState.load();
        HudElementRegistry.addLast(Identifier.of(MOD_ID, "hud"), GambleHud::render);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(literal("win")
                .executes(c -> win(c, GambleState.einsatz))
                .then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> win(c, a)))));

        d.register(literal("lose")
                .executes(c -> lose(c, GambleState.einsatz))
                .then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> lose(c, a)))));

        d.register(literal("payback")
                .then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> {
                            GambleState.payback(a);
                            msg(c, Text.literal("Payback ").formatted(Formatting.GRAY)
                                    .append(Text.literal(Amount.format(a)).formatted(Formatting.AQUA))
                                    .append(profitText()));
                            return 1;
                        }))));

        d.register(literal("gamble")
                .executes(LiqGamble::status)
                .then(literal("reset").executes(c -> {
                    GambleState.reset();
                    msg(c, Text.literal("Zurückgesetzt.").formatted(Formatting.GRAY));
                    return 1;
                }))
                .then(literal("min").then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> {
                            GambleState.min = a;
                            if (GambleState.einsatz < a) GambleState.einsatz = a;
                            GambleState.save();
                            msg(c, Text.literal("Min: ").formatted(Formatting.GRAY)
                                    .append(Text.literal(Amount.format(a)).formatted(Formatting.AQUA)));
                            return 1;
                        }))))
                .then(literal("max").then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> {
                            GambleState.max = a;
                            if (a > 0 && GambleState.einsatz > a) GambleState.einsatz = a;
                            GambleState.save();
                            msg(c, Text.literal("Max: ").formatted(Formatting.GRAY)
                                    .append(Text.literal(Amount.format(a)).formatted(Formatting.AQUA)));
                            return 1;
                        }))))
                .then(literal("set").then(argument("betrag", StringArgumentType.word())
                        .executes(c -> withAmount(c, a -> {
                            GambleState.einsatz = a;
                            GambleState.save();
                            msg(c, Text.literal("Einsatz: ").formatted(Formatting.GRAY)
                                    .append(Text.literal(Amount.format(a)).formatted(Formatting.AQUA)));
                            return 1;
                        }))))
                .then(literal("hud").executes(c -> {
                    GambleState.hud = !GambleState.hud;
                    GambleState.save();
                    msg(c, Text.literal("HUD " + (GambleState.hud ? "an" : "aus")).formatted(Formatting.GRAY));
                    return 1;
                })));
    }

    private interface AmountAction { int run(long amount); }

    private static int withAmount(CommandContext<FabricClientCommandSource> c, AmountAction action) {
        String raw = StringArgumentType.getString(c, "betrag");
        try {
            return action.run(Amount.parse(raw));
        } catch (NumberFormatException | ArithmeticException e) {
            msg(c, Text.literal("Ungültiger Betrag: " + raw + " (z. B. 5000, 5k, 2,5m)").formatted(Formatting.RED));
            return 0;
        }
    }

    private static int win(CommandContext<FabricClientCommandSource> c, long betrag) {
        GambleState.win(betrag);
        msg(c, Text.literal("WIN ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal("+" + Amount.format(betrag)).formatted(Formatting.GREEN))
                .append(profitText()));
        return 1;
    }

    private static int lose(CommandContext<FabricClientCommandSource> c, long betrag) {
        GambleState.lose(betrag);
        msg(c, Text.literal("LOSE ").formatted(Formatting.RED, Formatting.BOLD)
                .append(Text.literal("-" + Amount.format(betrag)).formatted(Formatting.RED))
                .append(Text.literal(" | Nächster Einsatz ").formatted(Formatting.GRAY))
                .append(Text.literal(Amount.format(GambleState.einsatz)).formatted(Formatting.AQUA))
                .append(profitText()));
        return 1;
    }

    private static int status(CommandContext<FabricClientCommandSource> c) {
        msg(c, Text.literal("Einsatz ").formatted(Formatting.GRAY)
                .append(Text.literal(Amount.format(GambleState.einsatz)).formatted(Formatting.AQUA))
                .append(Text.literal(" | Min " + Amount.format(GambleState.min)
                        + " | Max " + (GambleState.max > 0 ? Amount.format(GambleState.max) : "-")
                        + " | W/L " + GambleState.wins + "/" + GambleState.losses).formatted(Formatting.GRAY))
                .append(profitText()));
        return 1;
    }

    private static MutableText profitText() {
        long p = GambleState.profit;
        Formatting col = p > 0 ? Formatting.GREEN : p < 0 ? Formatting.RED : Formatting.WHITE;
        return Text.literal(" | Profit ").formatted(Formatting.GRAY)
                .append(Text.literal(Amount.signed(p)).formatted(col));
    }

    private static void msg(CommandContext<FabricClientCommandSource> c, Text text) {
        c.getSource().sendFeedback(Text.literal("[LiqMC] ").formatted(Formatting.AQUA).append(text));
    }
}
