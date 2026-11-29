package de.ventlukas.liqmc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Auktions-Menü (Taste K): Auktion starten und steuern, alle Auktions-Einstellungen. */
public class AuctionScreen extends Screen {
    private static final int W = 420, H = 262;
    private static final String[] CORNERS = {"mid_right", "top_right", "bottom_right", "top_left", "mid_left"};
    private static final String[] CORNER_NAMES = {"rechts Mitte", "rechts oben", "rechts unten", "links oben", "links Mitte"};

    // Eingaben bleiben beim Schließen erhalten
    private static String kItem = "", kStart = "100k", kDur = "2m", kBuy = "", kRes = "";

    private record Btn(ButtonWidget w, Supplier<String> label, Supplier<Integer> color) {}
    private final List<Btn> btns = new ArrayList<>();
    private final List<Object[]> labels = new ArrayList<>(); // {String, x, y}
    private TextFieldWidget fItem, fStart, fDur, fBuy, fRes;
    private int left, top, scaleY;
    private String msg = ""; private int msgColor = Theme.MUTED; private long msgAt;

    public AuctionScreen() { super(Text.literal("Auktion")); }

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
        fBuy = field("Sofortkauf (leer = aus)", lx, y, 92, kBuy, s -> kBuy = s);
        fRes = field("Mindestpreis", lx + 98, y, 92, kRes, s -> kRes = s); y += 22;

        button(() -> "Aus Hand", () -> {
            var p = MinecraftClient.getInstance().player;
            if (p == null || p.getMainHandStack().isEmpty()) { say("Kein Item in der Hand.", Theme.BAD); return; }
            fItem.setText(AuctionCmd.describe(p.getMainHandStack()));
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
        toggle("Ton bei Höchstgebot", () -> c.sound, v -> c.sound = v, rx, ry, tw); ry += 21;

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

        button(() -> "Fertig", this::close, left + W / 2 - 40, top + H - 24, 80, 16, () -> Theme.GOOD);
    }

    private int cornerIdx() {
        String cc = Config.get().aucCorner;
        for (int i = 0; i < CORNERS.length; i++) if (CORNERS[i].equals(cc)) return i;
        return 0;
    }

    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }

    private TextFieldWidget field(String label, int x, int y, int w, String val, Consumer<String> onChange) {
        labels.add(new Object[]{label, x, y - 10});
        TextFieldWidget f = new TextFieldWidget(textRenderer, x + 4, y + 4, w - 8, 12, Text.literal(label));
        f.setDrawsBackground(false);
        f.setMaxLength(80);
        f.setText(val);
        f.setChangedListener(onChange);
        final int fx = x, fy = y, fww = w;
        addDrawable((dc, mx, my, dl) -> Theme.fieldBg(dc, fx, fy, fww, 16, f.isFocused()));
        addDrawableChild(f);
        return f;
    }

    private void numField(String label, int x, int y, String val, Consumer<String> onChange) { field(label, x, y, 94, val, onChange); }

    private void button(Supplier<String> label, Runnable action, int x, int y, int w, int h, Supplier<Integer> color) {
        ButtonWidget b = ButtonWidget.builder(Text.empty(), bt -> action.run()).dimensions(x, y, w, h).build();
        b.setAlpha(0f);
        addDrawableChild(b);
        btns.add(new Btn(b, label, color));
    }

    private void toggle(String label, Supplier<Boolean> get, Consumer<Boolean> set, int x, int y, int w) {
        button(() -> label, () -> { set.accept(!get.get()); Config.get().save(); }, x, y, w, 15, () -> get.get() ? -1 : -2);
    }

    // ---------- Aktionen ----------
    private void start() {
        if (Auction.active) { say("Es läuft schon eine Auktion.", Theme.BAD); return; }
        long st = Auction.parseInput(fStart.getText());
        int sec = Auction.parseDuration(fDur.getText());
        String it = fItem.getText().trim();
        if (it.isEmpty()) { say("Item fehlt (Name eintragen oder „Aus Hand“).", Theme.BAD); return; }
        if (st < 0) { say("Startgebot ungültig (z. B. 500k, 1.5m).", Theme.BAD); return; }
        if (sec < 5) { say("Dauer ungültig (z. B. 90s, 2m, 1m30s).", Theme.BAD); return; }
        long buy = fBuy.getText().isBlank() ? 0 : Auction.parseInput(fBuy.getText());
        long res = fRes.getText().isBlank() ? 0 : Auction.parseInput(fRes.getText());
        if (buy < 0 || res < 0) { say("Sofortkauf/Mindestpreis ungültig.", Theme.BAD); return; }
        Auction.nextBuyNow = buy; Auction.nextReserve = res;
        res(Auction.start(it, st, sec));
        if (Auction.active) say("Auktion gestartet: " + it, Theme.GOOD);
    }

    private void enqueue() {
        long st = Auction.parseInput(fStart.getText());
        int sec = Auction.parseDuration(fDur.getText());
        String it = fItem.getText().trim();
        long buy = fBuy.getText().isBlank() ? 0 : Auction.parseInput(fBuy.getText());
        long res = fRes.getText().isBlank() ? 0 : Auction.parseInput(fRes.getText());
        if (it.isEmpty() || st < 0 || sec < 5 || buy < 0 || res < 0) { say("Erst Item, Startgebot und Dauer richtig eintragen.", Theme.BAD); return; }
        Auction.queue.add(new Auction.Queued(it, st, sec, buy, res));
        say("In der Warteschlange (" + Auction.queue.size() + "): " + it, Theme.GOOD);
    }

    private void res(String err) { if (err != null) say(err, Theme.BAD); else say("Erledigt.", Theme.GOOD); }

    private void say(String s, int col) { msg = s; msgColor = col; msgAt = System.currentTimeMillis(); }

    // ---------- Zeichnen ----------
    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height,
            Theme.alpha(Theme.lerp(0xFF05030C, Theme.PURPLE, 0.15f), 0xC8),
            Theme.alpha(Theme.lerp(0xFF05030C, Theme.BLUE, 0.18f), 0xC8));
        Theme.panel(ctx, left, top, W, H);
        Logo.draw(ctx, left + 10, top + 8, 18);
        Theme.gradientText(ctx, textRenderer, "LiqMC Auktion", left + 33, top + 10);
        ctx.drawTextWithShadow(textRenderer, status(), left + 33, top + 20, Auction.active ? Theme.GOOD : Theme.MUTED);
        ctx.fill(left + 206, top + 34, left + 207, top + H - 32, Theme.alpha(0xFFFFFFFF, 0x30));
        ctx.drawTextWithShadow(textRenderer, "Einstellungen", left + 216, top + 22, Theme.BLUE);
    }

    private String status() {
        if (Auction.active)
            return Auction.item + "  ·  " + (Auction.paused ? "PAUSE" : Auction.mmss(Auction.left())) + "  ·  "
                + (Auction.bestName == null ? "kein Gebot" : Auction.fmt(Auction.best) + " von " + Auction.bestName);
        return Auction.queue.isEmpty() ? "Keine Auktion aktiv" : "Keine Auktion · " + Auction.queue.size() + " in der Warteschlange";
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        for (Object[] l : labels) ctx.drawTextWithShadow(textRenderer, (String) l[0], (int) l[1] + 1, (int) l[2], Theme.MUTED);
        for (Btn b : btns) {
            ButtonWidget w = b.w();
            boolean hov = w.isHovered();
            int col = b.color().get();
            if (col == -1 || col == -2) { // Schalter-Zeile
                boolean on = col == -1;
                if (hov) Theme.roundRectExact(ctx, w.getX() - 2, w.getY() - 1, w.getWidth() + 4, w.getHeight() + 2, 6, Theme.alpha(0xFFFFFFFF, 0x18));
                ctx.drawTextWithShadow(textRenderer, b.label().get(), w.getX(), w.getY() + 4, Theme.TEXT);
                Theme.toggleSwitch(ctx, w.getX() + w.getWidth() - 24, w.getY() + 1, on);
                continue;
            }
            Theme.roundRectExact(ctx, w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.getHeight() / 2,
                Theme.alpha(Theme.lerp(0xFF06140C, col, hov ? 0.55f : 0.32f), 0xF0));
            Theme.roundOutline(ctx, w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.getHeight() / 2, Theme.alpha(col, hov ? 0xFF : 0xA0));
            String t = textRenderer.trimToWidth(b.label().get(), w.getWidth() - 6);
            ctx.drawTextWithShadow(textRenderer, t, w.getX() + (w.getWidth() - textRenderer.getWidth(t)) / 2, w.getY() + (w.getHeight() - 8) / 2 + 1, Theme.TEXT);
        }
        // HUD-Größe zwischen − und +
        String sc = String.format(java.util.Locale.ROOT, "%.1fx", Config.get().hudScale);
        ctx.drawTextWithShadow(textRenderer, sc, left + 216 + 158 - textRenderer.getWidth(sc) / 2, scaleY + 4, Theme.TEXT);
        if (!msg.isEmpty() && System.currentTimeMillis() - msgAt < 4000)
            ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(msg, W - 120), left + 12, top + H - 20, msgColor);
    }

    @Override
    public boolean shouldPause() { return false; }
}
