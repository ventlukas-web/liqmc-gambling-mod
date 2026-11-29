package de.ventlukas.liqmc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Einstellungen der LiqMC Mod (config/liqmc-mod.json). */
public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("liqmc-mod.json");
    private static Config instance;

    /** Erkennt alte und neue WindSMP-Zahlungen:
     *  "You received $1.5k from Name" und "PAY » You received $1 from [Rang-Icon]Name." */
    public static final String DEFAULT_PATTERN =
        "^\\s*(?:\\[?PAY\\]?\\s*[\\u00BB>:|\\-]*\\s*)?You received \\$(?<amount>[0-9][0-9.,]*)\\s*(?<suffix>[KkMmBbTt]?) from [^A-Za-z0-9_.]*(?<player>\\.?[A-Za-z0-9_]{1,16})\\.?\\s*$";
    public int patternVersion = 2;
    public String pattern = DEFAULT_PATTERN;

    // ---------- Gamble (wie früher im Toasty Client) ----------
    public long minBet = 0;
    public long maxBet = Long.MAX_VALUE;
    public double winMultiplier = 2.0;
    public boolean autoPay = true;
    public int payDelayMs = 0;
    public int waitWarnSec = 30;
    public long lossLimit = 0;
    public boolean hud = true, payHud = true;

    // ---------- Allgemein ----------
    public float hudScale = 1.0f;
    public boolean sound = true, effects = true, confetti = true, notify = true, chatDrag = true;
    public boolean autoUpdate = true;
    public Map<String, float[]> hudPos = new HashMap<>();

    // ---------- Auktion (wie jetzt im Toasty Client) ----------
    public boolean auctionAnnounce = true;
    public boolean aucCountdown = true, aucHud = true, aucBigCountdown = true, aucFeed = true, aucAutoQueue = true;
    public long aucMinRaise = 1;
    public boolean aucAntiSnipe = true;
    public int aucSnipeWindow = 10, aucSnipeTo = 15, aucQueueGap = 10;
    public String aucCorner = "mid_left";
    public int layoutVersion = 0;

    public static Config get() {
        if (instance == null) {
            try {
                if (Files.exists(FILE)) instance = GSON.fromJson(Files.readString(FILE), Config.class);
            } catch (Exception ignored) {}
            if (instance == null) instance = new Config();
            if (instance.hudPos == null) instance.hudPos = new HashMap<>();
            if (instance.pattern == null || instance.patternVersion < 2) { instance.pattern = DEFAULT_PATTERN; instance.patternVersion = 2; }
            if (instance.layoutVersion < 1) { if ("mid_right".equals(instance.aucCorner)) instance.aucCorner = "mid_left"; instance.layoutVersion = 1; }
            instance.save();
        }
        return instance;
    }

    public void save() {
        try { Files.writeString(FILE, GSON.toJson(this)); } catch (Exception ignored) {}
    }
}
