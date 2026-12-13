package net.sabafly.slotmachine.slot;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class SlotStats {
    public record SlumpPoint(long gameCount, long netMedals) {}

    public static final int MAX_SLUMP_POINTS = 96;
    private static final Gson GSON = new Gson();

    public long totalPayIn = 0L;
    public long totalPayOut = 0L;
    public long totalGameCount = 0L;
    public int totalBonusCount = 0;
    public int totalBonusPayOut = 0;
    public int totalBigBonusCount = 0;
    public long baselineMedals = 0L;
    public final List<SlumpPoint> slumpHistory = new ArrayList<>();

    public synchronized void recordSlumpPoint(long gameCount, long netMedals, boolean force) {
        if (slumpHistory.isEmpty()) {
            slumpHistory.add(new SlumpPoint(gameCount, netMedals));
            return;
        }
        SlumpPoint last = slumpHistory.getLast();
        if (last.gameCount() == gameCount) {
            if (last.netMedals() != netMedals) {
                slumpHistory.set(slumpHistory.size() - 1, new SlumpPoint(gameCount, netMedals));
            }
            return;
        }
        if (!force && (gameCount - last.gameCount()) < 5 && slumpHistory.size() >= 20) {
            return;
        }
        slumpHistory.add(new SlumpPoint(gameCount, netMedals));
        compactIfNeeded();
    }

    private void compactIfNeeded() {
        while (slumpHistory.size() > MAX_SLUMP_POINTS) {
            List<SlumpPoint> compacted = new ArrayList<>(MAX_SLUMP_POINTS);
            int lastIdx = slumpHistory.size() - 1;
            compacted.add(slumpHistory.getFirst());
            for (int i = 2; i < lastIdx; i += 2) {
                compacted.add(slumpHistory.get(i));
            }
            compacted.add(slumpHistory.get(lastIdx));
            slumpHistory.clear();
            slumpHistory.addAll(compacted);
        }
    }

    public synchronized void reset() {
        reset(0L);
    }

    public synchronized void reset(long initialHeldMedals) {
        totalPayIn = 0L;
        totalPayOut = 0L;
        totalGameCount = 0L;
        totalBonusCount = 0;
        totalBonusPayOut = 0;
        totalBigBonusCount = 0;
        baselineMedals = Math.max(0L, initialHeldMedals);
        slumpHistory.clear();
    }

    public synchronized String serializeHistoryJson() {
        JsonObject root = new JsonObject();
        root.addProperty("baseline", baselineMedals);
        JsonArray arr = new JsonArray();
        for (SlumpPoint p : slumpHistory) {
            JsonObject obj = new JsonObject();
            obj.addProperty("g", p.gameCount());
            obj.addProperty("n", p.netMedals());
            arr.add(obj);
        }
        root.add("points", arr);
        return GSON.toJson(root);
    }

    public synchronized void loadHistoryJson(@Nullable String json) {
        slumpHistory.clear();
        baselineMedals = 0L;
        if (json == null || json.isBlank()) {
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            JsonArray arr = null;
            if (parsed.isJsonArray()) {
                arr = parsed.getAsJsonArray();
            } else if (parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                if (root.has("baseline")) {
                    baselineMedals = Math.max(0L, root.get("baseline").getAsLong());
                }
                if (root.has("points") && root.get("points").isJsonArray()) {
                    arr = root.getAsJsonArray("points");
                }
            }
            if (arr != null) {
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    if (obj.has("g") && obj.has("n")) {
                        slumpHistory.add(new SlumpPoint(obj.get("g").getAsLong(), obj.get("n").getAsLong()));
                    }
                }
            }
            compactIfNeeded();
        } catch (Exception ignored) {
            slumpHistory.clear();
            baselineMedals = 0L;
        }
    }

    public synchronized SlotStats copy() {
        SlotStats copy = new SlotStats();
        copy.totalPayIn = this.totalPayIn;
        copy.totalPayOut = this.totalPayOut;
        copy.totalGameCount = this.totalGameCount;
        copy.totalBonusCount = this.totalBonusCount;
        copy.totalBonusPayOut = this.totalBonusPayOut;
        copy.totalBigBonusCount = this.totalBigBonusCount;
        copy.baselineMedals = this.baselineMedals;
        copy.slumpHistory.addAll(this.slumpHistory);
        return copy;
    }
}
