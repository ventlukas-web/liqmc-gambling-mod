package de.ventlukas.liqmc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.regex.Pattern;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** LiqMC Mod: Auktion (wie jetzt im Toasty Client) + Gamble (wie früher im Toasty Client), Auto-Update von GitHub. */
public class LiqMod implements ClientModInitializer {
    public static final String ID = "liqmc_mod";
    public static KeyMapping aucKey;

    @Override
    public void onInitializeClient() {
        Config.get();
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(ID, "auction"), AuctionHud::render);
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(ID, "hud"), Hud::render);
        ChatDrag.register();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        aucKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.liqmc_mod.auction", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));

        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> Auction.pause());
        ClientPlayConnectionEvents.JOIN.register((h, sn, mc) -> mc.execute(() -> {
            Auction.resumeAfterJoin();
            if (Updater.pendingNotice != null) { Gamble.chatLong(Updater.pendingNotice); Updater.pendingNotice = null; }
        }));
        ClientLifecycleEvents.CLIENT_STARTED.register(c -> Updater.start());

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (aucKey.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new AuctionScreen());
            }
            Auction.tick();
            Stats.checkWait();
            Stats.checkLimit();
            Gamble.payTick();
        });

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) Gamble.onChat(msg.getString()); });
        ClientSendMessageEvents.COMMAND.register(Gamble::onOwnCommand);

        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> register(d));
    }

    private static int run(String err) {
        if (err != null) { Gamble.chat(err); return 0; }
        return 1;
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> d) {
        AuctionCmd.register(d);
        for (String n : new String[]{"win", "lose"}) {
            boolean win = n.equals("win");
            d.register(literal(n)
                .executes(c -> run(Gamble.settle(null, win)))
                .then(argument("spieler", StringArgumentType.word())
                    .executes(c -> run(Gamble.settle(StringArgumentType.getString(c, "spieler"), win)))));
        }
        d.register(literal("payback")
            .executes(c -> run(Gamble.payback(null)))
            .then(argument("spieler", StringArgumentType.word())
                .executes(c -> run(Gamble.payback(StringArgumentType.getString(c, "spieler"))))));
        d.register(literal("roll")
            .executes(c -> { Gamble.roll(100); return 1; })
            .then(argument("max", IntegerArgumentType.integer(2, 1000000))
                .executes(c -> { Gamble.roll(IntegerArgumentType.getInteger(c, "max")); return 1; })));
        d.register(literal("coinflip").executes(c -> { Gamble.coinflip(); return 1; }));
        d.register(literal("gamble")
            .executes(c -> { stats(); return 1; })
            .then(literal("stats").executes(c -> { stats(); return 1; }))
            .then(literal("reset").executes(c -> { Stats.reset(); Gamble.chat("Statistik und offene Zahlungen zurückgesetzt."); return 1; }))
            .then(literal("min").then(argument("betrag", StringArgumentType.word()).executes(c -> {
                long v = Auction.parseInput(StringArgumentType.getString(c, "betrag"));
                if (v < 0) return run("Betrag ungültig (z. B. 10k, 1.5m).");
                Config cf = Config.get(); cf.minBet = v; cf.save(); Gamble.chat("Mindesteinsatz " + Stats.fmt(v)); return 1;
            })))
            .then(literal("max").then(argument("betrag", StringArgumentType.word()).executes(c -> {
                String raw = StringArgumentType.getString(c, "betrag");
                long v = raw.equalsIgnoreCase("aus") || raw.equalsIgnoreCase("off") ? Long.MAX_VALUE : Auction.parseInput(raw);
                if (v < 0) return run("Betrag ungültig (z. B. 10m oder aus).");
                Config cf = Config.get(); cf.maxBet = v; cf.save();
                Gamble.chat("Höchsteinsatz " + (v == Long.MAX_VALUE ? "aus" : Stats.fmt(v))); return 1;
            })))
            .then(literal("multiplier").then(argument("wert", DoubleArgumentType.doubleArg(0)).executes(c -> {
                Config cf = Config.get(); cf.winMultiplier = DoubleArgumentType.getDouble(c, "wert"); cf.save();
                Gamble.chat("Gewinn-Multiplikator " + cf.winMultiplier); return 1;
            })))
            .then(literal("autopay").executes(c -> {
                Config cf = Config.get(); cf.autoPay = !cf.autoPay; cf.save();
                Gamble.chat("Auto-Auszahlung bei /win " + (cf.autoPay ? "an" : "aus")); return 1;
            }))
            .then(literal("test").then(argument("spieler", StringArgumentType.word())
                .then(argument("betrag", StringArgumentType.word()).executes(c -> {
                    long v = Auction.parseInput(StringArgumentType.getString(c, "betrag"));
                    if (v <= 0) return run("Betrag ungültig.");
                    Gamble.payment(StringArgumentType.getString(c, "spieler"), v); return 1;
                })))));
        d.register(literal("liqmc")
            .executes(c -> { help(); return 1; })
            .then(AuctionCmd.auctionCommand("auction"))
            .then(literal("hud").executes(c -> { Config cf = Config.get(); cf.hud = !cf.hud; cf.save(); Gamble.chat("Gamble-HUD " + (cf.hud ? "an" : "aus")); return 1; }))
            .then(literal("payhud").executes(c -> { Config cf = Config.get(); cf.payHud = !cf.payHud; cf.save(); Gamble.chat("Zahlungs-HUD " + (cf.payHud ? "an" : "aus")); return 1; }))
            .then(literal("scale").then(argument("wert", FloatArgumentType.floatArg(0.5f, 3f)).executes(c -> {
                Config cf = Config.get(); cf.hudScale = FloatArgumentType.getFloat(c, "wert"); cf.save(); Gamble.chat("HUD-Größe " + cf.hudScale); return 1;
            })))
            .then(literal("debug").executes(c -> {
                Gamble.debugChat = !Gamble.debugChat;
                Gamble.chat("Debug " + (Gamble.debugChat ? "an: nicht erkannte $-Nachrichten werden angezeigt" : "aus")); return 1;
            }))
            .then(literal("pattern")
                .then(literal("reset").executes(c -> { Config cf = Config.get(); cf.pattern = Config.DEFAULT_PATTERN; cf.save(); Gamble.chat("Zahlungs-Muster zurückgesetzt."); return 1; }))
                .then(argument("regex", StringArgumentType.greedyString()).executes(c -> {
                    String r = StringArgumentType.getString(c, "regex");
                    try { Pattern.compile(r); } catch (Exception e) { return run("Ungültige Regex."); }
                    Config cf = Config.get(); cf.pattern = r; cf.save(); Gamble.chat("Muster gesetzt."); return 1;
                })))
            .then(literal("set").then(argument("einstellung", StringArgumentType.word())
                .suggests((c, b) -> { for (Field f : Config.class.getFields()) if (settable(f)) b.suggest(f.getName()); return b.buildFuture(); })
                .then(argument("wert", StringArgumentType.greedyString()).executes(c ->
                    run(set(StringArgumentType.getString(c, "einstellung"), StringArgumentType.getString(c, "wert")))))))
            .then(literal("update")
                .executes(c -> { Updater.checkNow(); Gamble.chat("Update: prüfe GitHub …"); return 1; })
                .then(literal("status").executes(c -> { Gamble.chatLong("Update: " + Updater.status + "  (Log: config/liqmc-update.log)"); return 1; }))));
    }

    private static boolean settable(Field f) {
        if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) return false;
        Class<?> t = f.getType();
        return t == boolean.class || t == int.class || t == long.class || t == double.class || t == float.class || (t == String.class && !f.getName().equals("pattern"));
    }

    /** /liqmc set <feld> <wert>: z. B. aucAntiSnipe false, aucMinRaise 100k, payDelayMs 500. */
    private static String set(String name, String raw) {
        try {
            Field f = Config.class.getField(name);
            if (!settable(f)) return "Unbekannte Einstellung: " + name;
            Config cf = Config.get();
            Class<?> t = f.getType();
            String v = raw.trim();
            if (t == boolean.class) {
                boolean b = v.equalsIgnoreCase("true") || v.equalsIgnoreCase("an") || v.equalsIgnoreCase("on") || v.equals("1");
                if (!b && !(v.equalsIgnoreCase("false") || v.equalsIgnoreCase("aus") || v.equalsIgnoreCase("off") || v.equals("0"))) return "Wert: an oder aus";
                f.setBoolean(cf, b);
            } else if (t == long.class) {
                long l = Auction.parseInput(v); if (l < 0) return "Zahl ungültig."; f.setLong(cf, l);
            } else if (t == int.class) f.setInt(cf, Integer.parseInt(v));
            else if (t == double.class) f.setDouble(cf, Double.parseDouble(v));
            else if (t == float.class) f.setFloat(cf, Float.parseFloat(v));
            else f.set(cf, v);
            cf.save();
            Gamble.chat(name + " = " + f.get(cf));
            return null;
        } catch (NoSuchFieldException e) {
            return "Unbekannte Einstellung: " + name;
        } catch (Exception e) {
            return "Wert ungültig.";
        }
    }

    private static void stats() {
        Gamble.chatLong("Profit " + Stats.fmt(Stats.profit()) + " | Einnahmen " + Stats.fmt(Stats.income) + " | Auszahlung " + Stats.fmt(Stats.payouts)
            + " | Runden " + Stats.rounds + String.format(java.util.Locale.ROOT, " | Winrate %.1f%%", Stats.winrate())
            + " | Offen " + (Stats.pending.size() + Stats.queuedCount()));
    }

    private static void help() {
        Gamble.chatLong("Gamble: /win [spieler|all]  /lose [spieler|all]  /payback [spieler|all]  /roll [max]  /coinflip");
        Gamble.chatLong("/gamble [stats|reset|min <betrag>|max <betrag|aus>|multiplier <x>|autopay|test <spieler> <betrag>]");
        Gamble.chatLong("Auktion: /action (Hilfe)  ·  /action start 500k 2m Elytra  ·  /action hand 500k 2m");
        Gamble.chatLong("/liqmc hud | payhud | scale <x> | debug | pattern reset | set <einstellung> <wert> | update [status]");
        Gamble.chatLong("K = Auktions-Menü mit allen Einstellungen (Taste in den Steuerungs-Einstellungen änderbar). HUDs im offenen Chat mit der Maus verschieben.");
    }
}
