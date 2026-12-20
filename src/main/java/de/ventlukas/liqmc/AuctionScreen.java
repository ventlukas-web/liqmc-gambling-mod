package de.ventlukas.liqmc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Auktions-Menü (Taste K): Auktion starten und steuern, alle Auktions-Einstellungen. */
public class AuctionScreen extends Screen {
    private static final int W = 420, H = 290;
    private static final String[] CORNERS = {"mid_left", "mid_right", "top_right", "bottom_right", "top_left"};
    private static final String[] CORNER_NAMES = {"links Mitte", "rechts Mitte", "rechts oben", "rechts unten", "links oben"};

    // Eingaben bleiben beim Schließen erhalten
    private static String kItem = "", kStart = "100k", kDur = "2m", kBuy = "", kRes = "";

    private record Btn(Button w, Supplier<String> label, Supplier<Integer> color) {}
    private final List<Btn> btns = new ArrayList<>();
    private final List<Object[]> labels = new ArrayList<>(); // {String, x, y}
    private EditBox fItem, fStart, fDur, fBuy, fRes;
    private int left, top, scaleY;
    private String msg = ""; private int msgColor = Theme.MUTED; private long msgAt;

    public AuctionScreen() { super(Component.literal("Auktion")); }

    @Override
    protected void init() {
        btns.clear(); labels.clear();
        left = width / 2 - W / 2;
        top = height / 2 - H / 2;
        Config c = Config.get();

        // ---------- linke Spalte: Auktion ----------
        int lx = left + 12, y = top + 46, fw = 190;
        fItem = field("Item", lx, y, fw, kItem, s -> kItem = s); y += 26;
        fStart = field("Startgebot", lx, y, 92, kStart, s -> kStart = s);
        fDur = field("Dauer", lx + 98, y, 92, kDur, s -> kDur = s); y += 26;
        fBuy = field("Sofortkauf", lx, y, 92, kBuy, s -> kBuy = s);
        fRes = field("Mindestpreis", lx + 98, y, 92, kRes, s -> kRes = s); y += 22;

        button(() -> "Aus Hand", () -> {
            var p = Minecraft.getInstance().player;
            if (p == null || p.getMainHandItem().isEmpty()) { say("Kein Item in der Hand.", Theme.BAD); return; }
            fItem.setValue(AuctionCmd.describe(p.getMainHandItem()));
        }, lx, y, 60, 16, () -> Theme.BLUE);
        button(() -> Auction.active ? "Läuft …" : "Starten", this::start, lx + 64, y, 62, 16, () -> Auction.active ? Theme.MUTED : Theme.GOOD);
        button(() -> "+ Warteschl.", this::enqueue, lx + 130, y, 60, 16, () -> Theme.PURPLE);
        y += 22;
        button(() -> "Beenden", () -> res(Auction.end(false)), lx, y, 60, 16, () -> Theme.GOOD);
        button(() -> "Abbrechen", () -> res(Auction.end(true)), lx + 64, y, 62, 16, () -> Theme.BAD);
        button(() -> Auction.paused ? "Weiter" : "Pause", () -> res(Auction.paused ? Auction.resumeManual() : Auction.pauseManual()), lx + 130, y, 60, 16, () -> Theme.BLUE);
        y += 20;
        button(() -> "+30 s", () -> res(Auction.extend(30)), lx, y, 60, 16, () -> Theme.BLUE);
        button(() -> "Rückzahlen", () -> { Auction.refundList(); say("Rückzahlungsliste im Chat.", Theme.GOOD); }, lx + 64, y, 62, 16, () -> Theme.BLUE);
        button(() -> "TPA Gewinner", () -> res(Auction.tpaWinner(false)), lx + 130, y, 60, 16, () -> Theme.BLUE);
        y += 20;
        button(() -> "Nächste starten", () -> res(Auction.startNext()), lx, y, 92, 16, () -> Theme.PURPLE);
        button(() -> "Gebote zurücksetzen", () -> res(Auction.resetBids()), lx + 98, y, 92, 16, () -> Theme.BAD);

        // ---------- rechte Spalte: Einstellungen ----------
        int rx = left + 216, ry = top + 34, tw = 192;
        toggle("Ansagen im öffentlichen Chat", () -> c.auctionAnnounce, v -> c.auctionAnnounce = v, rx, ry, tw); ry += 17;
        toggle("Countdown-Ansagen (60/30/10/5)", () -> c.aucCountdown, v -> c.aucCountdown = v, rx, ry, tw); ry += 17;
        toggle("Auktions-HUD", () -> c.aucHud, v -> c.aucHud = v, rx, ry, tw); ry += 17;
        toggle("Großer Countdown (letzte 5 s)", () -> c.aucBigCountdown, v -> c.aucBigCountdown = v, rx, ry, tw); ry += 17;
        toggle("Letzte Gebote im HUD", () -> c.aucFeed, v -> c.aucFeed = v, rx, ry, tw); ry += 17;
        toggle("Warteschlange automatisch", () -> c.aucAutoQueue, v -> c.aucAutoQueue = v, rx, ry, tw); ry += 17;
        toggle("Anti-Snipe", () -> c.aucAntiSnipe, v -> c.aucAntiSnipe = v, rx, ry, tw); ry += 17;
        toggle("Ton bei Höchstgebot", () -> c.sound, v -> c.sound = v, rx, ry, tw); ry += 29;

        numField("Mindest-Erhöhung", rx, ry, Auction.fmt(c.aucMinRaise), s -> { long v = Auction.parseInput(s); if (v >= 1) { c.aucMinRaise = v; c.save(); } });
        numField("Snipe: letzte s", rx + 98, ry, String.valueOf(c.aucSnipeWindow), s -> { int v = parseInt(s); if (v >= 1) { c.aucSnipeWindow = v; c.save(); } });
        ry += 26;
        numField("Snipe: wieder auf s", rx, ry, String.valueOf(c.aucSnipeTo), s -> { int v = parseInt(s); if (v >= 2) { c.aucSnipeTo = v; c.save(); } });
        numField("Pause Warteschl. s", rx + 98, ry, String.valueOf(c.aucQueueGap), s -> { int v = parseInt(s); if (v >= 3) { c.aucQueueGap = v; c.save(); } });
        ry += 22;
        scaleY = ry;
        button(() -> "HUD: " + CORNER_NAMES[cornerIdx()], () -> { c.aucCorner = CORNERS[(cornerIdx() + 1) % CORNERS.length]; c.hudPos.remove("auction"); c.save(); },
            rx, ry, 120, 16, () -> Theme.BLUE);
        button(() -> "−", () -> { c.hudScale = Math.max(0.5f, Math.round((c.hudScale - 0.1f) * 10) / 10f); c.save(); }, rx + 124, ry, 16, 16, () -> Theme.PURPLE);
        button(() -> "+", () -> { c.hudScale = Math.min(3f, Math.round((c.hudScale + 0.1f) * 10) / 10f); c.save(); }, rx + 176, ry, 16, 16, () -> Theme.PURPLE);

        button(() -> "Fertig", this::onClose, left + W / 2 - 40, top + H - 24, 80, 16, () -> Theme.GOOD);
    }

    private int cornerIdx() {
        String cc = Config.get().aucCorner;
        for (int i = 0; i < CORNERS.length; i++) if (CORNERS[i].equals(cc)) return i;
        return 0;
    }

    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }

    private EditBox field(String label, int x, int y, int w, String val, Consumer<String> onChange) {
        labels.add(new Object[]{label, x, y - 10});
        EditBox f = new EditBox(font, x, y, w, 16, Component.literal(label));
        f.setMaxLength(80);
        f.setValue(val);
        f.setResponder(onChange);
        addRenderableWidget(f);
        return f;
    }

    private void numField(String label, int x, int y, String val, Consumer<String> onChange) { field(label, x, y, 94, val, onChange); }

    private void button(Supplier<String> label, Runnable action, int x, int y, int w, int h, Supplier<Integer> color) {
        Button b = Button.builder(Component.literal(label.get()), bt -> action.run()).bounds(x, y, w, h).build();
        addRenderableWidget(b);
        btns.add(new Btn(b, label, color));
    }

    private void toggle(String label, Supplier<Boolean> get, Consumer<Boolean> set, int x, int y, int w) {
        button(() -> label + ": " + (get.get() ? "§aAN" : "§cAUS"), () -> { set.accept(!get.get()); Config.get().save(); }, x, y, w, 15, () -> 0);
    }

    // ---------- Aktionen ----------
    private void start() {
        if (Auction.active) { say("Es läuft schon eine Auktion.", Theme.BAD); return; }
        long st = Auction.parseInput(fStart.getValue());
        int sec = Auction.parseDuration(fDur.getValue());
        String it = fItem.getValue().trim();
        if (it.isEmpty()) { say("Item fehlt (Name eintragen oder „Aus Hand“).", Theme.BAD); return; }
        if (st < 0) { say("Startgebot ungültig (z. B. 500k, 1.5m).", Theme.BAD); return; }
        if (sec < 5) { say("Dauer ungültig (z. B. 90s, 2m, 1m30s).", Theme.BAD); return; }
        long buy = fBuy.getValue().isBlank() ? 0 : Auction.parseInput(fBuy.getValue());
        long res = fRes.getValue().isBlank() ? 0 : Auction.parseInput(fRes.getValue());
        if (buy < 0 || res < 0) { say("Sofortkauf/Mindestpreis ungültig.", Theme.BAD); return; }
        Auction.nextBuyNow = buy; Auction.nextReserve = res;
        res(Auction.start(it, st, sec));
        if (Auction.active) say("Auktion gestartet: " + it, Theme.GOOD);
    }

    private void enqueue() {
        long st = Auction.parseInput(fStart.getValue());
        int sec = Auction.parseDuration(fDur.getValue());
        String it = fItem.getValue().trim();
        long buy = fBuy.getValue().isBlank() ? 0 : Auction.parseInput(fBuy.getValue());
        long res = fRes.getValue().isBlank() ? 0 : Auction.parseInput(fRes.getValue());
        if (it.isEmpty() || st < 0 || sec < 5 || buy < 0 || res < 0) { say("Erst Item, Startgebot und Dauer richtig eintragen.", Theme.BAD); return; }
        Auction.queue.add(new Auction.Queued(it, st, sec, buy, res));
        say("In der Warteschlange (" + Auction.queue.size() + "): " + it, Theme.GOOD);
    }

    private void res(String err) { if (err != null) say(err, Theme.BAD); else say("Erledigt.", Theme.GOOD); }

    private void say(String s, int col) { msg = s; msgColor = col; msgAt = System.currentTimeMillis(); }

    // ---------- Zeichnen ----------
    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractBackground(ctx, mouseX, mouseY, delta);
        Theme.panel(ctx, left, top, W, H);
        Theme.roundOutline(ctx, left, top, W, H, 0, 0xFF000000);
        Logo.draw(ctx, left + 10, top + 8, 18);
        Theme.gradientText(ctx, font, "LiqMC Auktion", left + 33, top + 10);
        ctx.text(font, status(), left + 33, top + 20, Auction.active ? Theme.GOOD : Theme.MUTED, true);
        ctx.fill(left + 206, top + 34, left + 207, top + H - 32, Theme.alpha(0xFFFFFFFF, 0x30));
        ctx.text(font, "Einstellungen", left + 216, top + 22, Theme.BLUE, true);
    }

    private String status() {
        if (Auction.active)
            return Auction.item + "  ·  " + (Auction.paused ? "PAUSE" : Auction.mmss(Auction.left())) + "  ·  "
                + (Auction.bestName == null ? "kein Gebot" : Auction.fmt(Auction.best) + " von " + Auction.bestName);
        return Auction.queue.isEmpty() ? "Keine Auktion aktiv" : "Keine Auktion · " + Auction.queue.size() + " in der Warteschlange";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        for (Btn b : btns) b.w().setMessage(Component.literal(b.label().get()));
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        for (Object[] l : labels) ctx.text(font, (String) l[0], (int) l[1] + 1, (int) l[2], Theme.MUTED, true);
        // HUD-Größe zwischen − und +
        String sc = String.format(java.util.Locale.ROOT, "%.1fx", Config.get().hudScale);
        ctx.text(font, sc, left + 216 + 158 - font.width(sc) / 2, scaleY + 4, Theme.TEXT, true);
        if (!msg.isEmpty() && System.currentTimeMillis() - msgAt < 4000)
            ctx.text(font, font.plainSubstrByWidth(msg, W - 120), left + 12, top + H - 20, msgColor, true);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
