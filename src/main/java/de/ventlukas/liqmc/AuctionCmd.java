package de.ventlukas.liqmc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** Auktions-Befehle wie im Floons Client: /action, /auction und /liqmc auction. */
public final class AuctionCmd {
    private AuctionCmd() {}

    public static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(auctionCommand("action"));
        d.register(auctionCommand("auction"));
    }

    private static int ok(String err) {
        if (err != null) { Auction.info(err); return 0; }
        return 1;
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> auctionCommand(String name) {
        return ClientCommandManager.literal(name)
            .executes(c -> { help(); return 1; })
            .then(ClientCommandManager.literal("start")
                .then(ClientCommandManager.argument("startgebot", StringArgumentType.word())
                    .then(ClientCommandManager.argument("dauer", StringArgumentType.word())
                        .then(ClientCommandManager.argument("item", StringArgumentType.greedyString()).executes(c -> {
                            long st = Auction.parseInput(StringArgumentType.getString(c, "startgebot"));
                            int sec = Auction.parseDuration(StringArgumentType.getString(c, "dauer"));
                            if (st < 0) return ok("Startgebot ungültig (z. B. 500k, 1.5m, 2000).");
                            if (sec < 0) return ok("Dauer ungültig (z. B. 90, 90s, 2m, 1m30s).");
                            return ok(Auction.start(StringArgumentType.getString(c, "item"), st, sec));
                        })))))
            .then(ClientCommandManager.literal("hand")
                .then(ClientCommandManager.argument("startgebot", StringArgumentType.word())
                    .then(ClientCommandManager.argument("dauer", StringArgumentType.word()).executes(c -> {
                        var p = net.minecraft.client.Minecraft.getInstance().player;
                        if (p == null || p.getMainHandItem().isEmpty()) return ok("Du hältst kein Item in der Hand.");
                        long st = Auction.parseInput(StringArgumentType.getString(c, "startgebot"));
                        int sec = Auction.parseDuration(StringArgumentType.getString(c, "dauer"));
                        if (st < 0) return ok("Startgebot ungültig (z. B. 500k, 1.5m, 2000).");
                        if (sec < 0) return ok("Dauer ungültig (z. B. 90, 90s, 2m, 1m30s).");
                        return ok(Auction.start(describe(p.getMainHandItem()), st, sec));
                    }))))
            .then(ClientCommandManager.literal("end").executes(c -> ok(Auction.end(false))))
            .then(ClientCommandManager.literal("cancel").executes(c -> ok(Auction.end(true))))
            .then(ClientCommandManager.literal("extend")
                .then(ClientCommandManager.argument("sekunden", IntegerArgumentType.integer(1, 3600))
                    .executes(c -> ok(Auction.extend(IntegerArgumentType.getInteger(c, "sekunden"))))))
            .then(ClientCommandManager.literal("refund").executes(c -> { Auction.refundList(); return 1; }))
            .then(ClientCommandManager.literal("tpa").executes(c -> { String e = Auction.tpaWinner(false); if (e != null) Auction.info(e); return 1; }))
            .then(ClientCommandManager.literal("tpahere").executes(c -> { String e = Auction.tpaWinner(true); if (e != null) Auction.info(e); return 1; }))
            .then(ClientCommandManager.literal("reset")
                .executes(c -> ok(Auction.reset()))
                .then(ClientCommandManager.literal("bids").executes(c -> ok(Auction.resetBids())))
                .then(ClientCommandManager.argument("spieler", StringArgumentType.word()).executes(c -> ok(Auction.resetPlayer(StringArgumentType.getString(c, "spieler"))))))
            .then(ClientCommandManager.literal("pause").executes(c -> ok(Auction.pauseManual())))
            .then(ClientCommandManager.literal("resume").executes(c -> ok(Auction.resumeManual())))
            .then(ClientCommandManager.literal("stats").executes(c -> { Auction.stats(); return 1; }))
            .then(ClientCommandManager.literal("buynow")
                .then(ClientCommandManager.argument("betrag", StringArgumentType.word()).executes(c -> ok(setPrice(StringArgumentType.getString(c, "betrag"), true)))))
            .then(ClientCommandManager.literal("reserve")
                .then(ClientCommandManager.argument("betrag", StringArgumentType.word()).executes(c -> ok(setPrice(StringArgumentType.getString(c, "betrag"), false)))))
            .then(ClientCommandManager.literal("queue")
                .executes(c -> { queueList(); return 1; })
                .then(ClientCommandManager.literal("list").executes(c -> { queueList(); return 1; }))
                .then(ClientCommandManager.literal("clear").executes(c -> { int n = Auction.queue.size(); Auction.queue.clear(); return ok(n + " Auktionen aus der Warteschlange entfernt."); }))
                .then(ClientCommandManager.literal("next").executes(c -> ok(Auction.startNext())))
                .then(ClientCommandManager.literal("remove")
                    .then(ClientCommandManager.argument("nr", IntegerArgumentType.integer(1)).executes(c -> {
                        int i = IntegerArgumentType.getInteger(c, "nr") - 1;
                        if (i >= Auction.queue.size()) return ok("Keine Auktion Nr. " + (i + 1) + ".");
                        Auction.queue.remove(i); return ok("Entfernt.");
                    })))
                .then(ClientCommandManager.literal("add")
                    .then(ClientCommandManager.argument("startgebot", StringArgumentType.word())
                        .then(ClientCommandManager.argument("dauer", StringArgumentType.word())
                            .then(ClientCommandManager.argument("item", StringArgumentType.greedyString()).executes(c -> {
                                long st = Auction.parseInput(StringArgumentType.getString(c, "startgebot"));
                                int sec = Auction.parseDuration(StringArgumentType.getString(c, "dauer"));
                                if (st < 0) return ok("Startgebot ungültig (z. B. 500k, 1.5m, 2000).");
                                if (sec < 5) return ok("Dauer ungültig (mindestens 5 Sekunden, z. B. 90s, 2m).");
                                String it = StringArgumentType.getString(c, "item");
                                Auction.queue.add(new Auction.Queued(it, st, sec, 0, 0));
                                return ok("In der Warteschlange (" + Auction.queue.size() + "): " + it);
                            }))))))
            .then(ClientCommandManager.literal("status").executes(c -> { status(); return 1; }))
            .then(ClientCommandManager.literal("history").executes(c -> { history(); return 1; }))
            .then(ClientCommandManager.literal("test")
                .then(ClientCommandManager.argument("spieler", StringArgumentType.word())
                    .then(ClientCommandManager.argument("betrag", StringArgumentType.word()).executes(c -> {
                        long v = Auction.parseInput(StringArgumentType.getString(c, "betrag"));
                        if (v <= 0) return ok("Betrag ungültig.");
                        if (!Auction.onPayment(StringArgumentType.getString(c, "spieler"), v)) return ok("Keine Auktion aktiv.");
                        return 1;
                    }))));
    }

    /** /action buynow|reserve <betrag|aus>: gilt für die laufende Auktion, sonst für die nächste. */
    private static String setPrice(String raw, boolean buy) {
        long v = raw.equalsIgnoreCase("aus") || raw.equalsIgnoreCase("off") ? 0 : Auction.parseInput(raw);
        if (v < 0) return "Betrag ungültig (z. B. 5m oder aus).";
        String what = buy ? "Sofortkauf" : "Mindestpreis";
        if (Auction.active) {
            if (buy) Auction.buyNow = v; else Auction.reserve = v;
            if (buy && v > 0) Auction.say("[Auktion] Sofortkauf für " + Auction.item + ": " + Auction.fmt(v));
            return what + (v > 0 ? ": " + Auction.fmt(v) : " aus") + " (laufende Auktion).";
        }
        if (buy) Auction.nextBuyNow = v; else Auction.nextReserve = v;
        return what + (v > 0 ? ": " + Auction.fmt(v) : " aus") + " (gilt für die nächste Auktion).";
    }

    private static void queueList() {
        if (Auction.queue.isEmpty()) { Auction.info("Warteschlange ist leer. /action queue add <start> <dauer> <item>"); return; }
        int i = 1;
        for (Auction.Queued q : Auction.queue)
            Auction.info((i++) + ". " + q.item() + "  ·  Start " + Auction.fmt(q.start()) + "  ·  " + Auction.mmss(q.sec() * 1000L));
    }

    private static void help() {
        Auction.info("/action start <startgebot> <dauer> <item>  – z. B. /action start 500k 2m Elytra");
        Auction.info("Gleich: /auction … und /liqmc auction … (z. B. /action hand 500k 2m)");
        Auction.info("/action end | cancel | extend <s> | pause | resume | status | refund | history | stats");
        Auction.info("/action buynow <betrag|aus> | reserve <betrag|aus> | queue add <start> <dauer> <item> | queue list|next|remove <nr>|clear");
        Auction.info("/action test <spieler> <betrag> – Gebot simulieren (kein Geld)");
        Auction.info("/liqmc set <einstellung> <wert> – z. B. aucAntiSnipe false, aucMinRaise 100k");
    }

    private static void status() {
        if (!Auction.active) { Auction.info("Keine Auktion aktiv."); return; }
        Auction.info(Auction.item + " | noch " + Auction.mmss(Auction.left()) + (Auction.paused ? " (Pause)" : "")
            + " | " + (Auction.bestName == null ? "kein Gebot" : Auction.fmt(Auction.best) + " von " + Auction.bestName)
            + " | " + Auction.bids.size() + " Bieter");
    }

    private static void history() {
        List<Auction.Entry> h = Auction.history();
        if (h.isEmpty()) { Auction.info("Noch keine Auktionen."); return; }
        SimpleDateFormat f = new SimpleDateFormat("dd.MM. HH:mm");
        long sum = 0;
        for (Auction.Entry e : h) sum += e.amount;
        Auction.info("Letzte Auktionen (" + h.size() + ", Erlös gesamt " + Auction.fmt(sum) + "):");
        for (int i = 0; i < Math.min(10, h.size()); i++) {
            Auction.Entry e = h.get(i);
            Auction.info(f.format(new Date(e.time)) + "  " + e.item + " → "
                + (e.winner == null ? "keine Gebote" : e.winner + " " + Auction.fmt(e.amount)) + "  (" + e.bidders + " Bieter)");
        }
    }


    /** "Elytra", "64x Diamond" – Item aus der Hand als Auktionsname. */
    static String describe(net.minecraft.world.item.ItemStack st) {
        String n = st.getHoverName().getString();
        return st.getCount() > 1 ? st.getCount() + "x " + n : n;
    }
}
