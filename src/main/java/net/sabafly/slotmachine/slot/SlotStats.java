// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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

    public record HitRecord(long gamesSinceLastHit, boolean rush, int chainCount) {}

    public static final int MAX_SLUMP_POINTS = 96;
    public static final int MAX_HIT_HISTORY = 12;
    public static final int STATS_VERSION_BALL_UNITS = 1;
    private static final Gson GSON = new Gson();

    public long totalPayIn = 0L;
    public long totalPayOut = 0L;
    public long totalGameCount = 0L;
    public int totalBonusCount = 0;
    public int totalBonusPayOut = 0;
    public int totalBigBonusCount = 0;
    public long baselineMedals = 0L;
    public int currentChainCount = 0;
    public int maxChainCount = 0;
    public long normalGameCount = 0L;
    public long normalBallsSpent = 0L;
    public int statsVersion = 0;
    public final List<SlumpPoint> slumpHistory = new ArrayList<>();
    public final List<HitRecord> hitHistory = new ArrayList<>();

    public synchronized void recordHit(long gamesSinceLastHit, boolean isRush, boolean continuesChain) {
        currentChainCount = continuesChain ? currentChainCount + 1 : 1;
        if (currentChainCount > maxChainCount) {
            maxChainCount = currentChainCount;
        }
        hitHistory.add(new HitRecord(Math.max(0L, gamesSinceLastHit), isRush, currentChainCount));
        while (hitHistory.size() > MAX_HIT_HISTORY) {
            hitHistory.removeFirst();
        }
    }

    public synchronized double getRotationRatePer250Balls() {
        if (normalBallsSpent <= 0L || normalGameCount <= 0L) {
            return 0.0;
        }
        return (normalGameCount * 250.0) / normalBallsSpent;
    }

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

    public synchronized boolean hasLegacyData() {
        return totalPayIn > 0L
                || totalPayOut > 0L
                || totalGameCount > 0L
                || totalBonusCount > 0
                || totalBonusPayOut > 0
                || totalBigBonusCount > 0
                || baselineMedals > 0L
                || !slumpHistory.isEmpty()
                || !hitHistory.isEmpty();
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
        currentChainCount = 0;
        maxChainCount = 0;
        normalGameCount = 0L;
        normalBallsSpent = 0L;
        slumpHistory.clear();
        hitHistory.clear();
    }

    public synchronized String serializeHistoryJson() {
        JsonObject root = new JsonObject();
        root.addProperty("baseline", baselineMedals);
        root.addProperty("curChain", currentChainCount);
        root.addProperty("maxChain", maxChainCount);
        root.addProperty("normGames", normalGameCount);
        root.addProperty("normSpent", normalBallsSpent);
        if (statsVersion > 0) {
            root.addProperty("v", statsVersion);
        }
        JsonArray arr = new JsonArray();
        for (SlumpPoint p : slumpHistory) {
            JsonObject obj = new JsonObject();
            obj.addProperty("g", p.gameCount());
            obj.addProperty("n", p.netMedals());
            arr.add(obj);
        }
        root.add("points", arr);
        if (!hitHistory.isEmpty()) {
            JsonArray hitsArr = new JsonArray();
            for (HitRecord h : hitHistory) {
                JsonObject obj = new JsonObject();
                obj.addProperty("g", h.gamesSinceLastHit());
                obj.addProperty("r", h.rush());
                obj.addProperty("c", h.chainCount());
                hitsArr.add(obj);
            }
            root.add("hits", hitsArr);
        }
        return GSON.toJson(root);
    }

    public synchronized void loadHistoryJson(@Nullable String json) {
        slumpHistory.clear();
        hitHistory.clear();
        baselineMedals = 0L;
        currentChainCount = 0;
        maxChainCount = 0;
        normalGameCount = 0L;
        normalBallsSpent = 0L;
        statsVersion = 0;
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
                if (root.has("curChain")) {
                    currentChainCount = Math.max(0, root.get("curChain").getAsInt());
                }
                if (root.has("maxChain")) {
                    maxChainCount = Math.max(0, root.get("maxChain").getAsInt());
                }
                if (root.has("normGames")) {
                    normalGameCount = Math.max(0L, root.get("normGames").getAsLong());
                }
                if (root.has("normSpent")) {
                    normalBallsSpent = Math.max(0L, root.get("normSpent").getAsLong());
                }
                if (root.has("v")) {
                    statsVersion = Math.max(0, root.get("v").getAsInt());
                }
                if (root.has("points") && root.get("points").isJsonArray()) {
                    arr = root.getAsJsonArray("points");
                }
                if (root.has("hits") && root.get("hits").isJsonArray()) {
                    for (JsonElement el : root.getAsJsonArray("hits")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject obj = el.getAsJsonObject();
                        if (obj.has("g")) {
                            long g = Math.max(0L, obj.get("g").getAsLong());
                            boolean r = obj.has("r") && obj.get("r").getAsBoolean();
                            int c = obj.has("c") ? Math.max(1, obj.get("c").getAsInt()) : 1;
                            hitHistory.add(new HitRecord(g, r, c));
                        }
                    }
                    while (hitHistory.size() > MAX_HIT_HISTORY) {
                        hitHistory.removeFirst();
                    }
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
            hitHistory.clear();
            baselineMedals = 0L;
            currentChainCount = 0;
            maxChainCount = 0;
            normalGameCount = 0L;
            normalBallsSpent = 0L;
            statsVersion = 0;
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
        copy.currentChainCount = this.currentChainCount;
        copy.maxChainCount = this.maxChainCount;
        copy.normalGameCount = this.normalGameCount;
        copy.normalBallsSpent = this.normalBallsSpent;
        copy.statsVersion = this.statsVersion;
        copy.slumpHistory.addAll(this.slumpHistory);
        copy.hitHistory.addAll(this.hitHistory);
        return copy;
    }

    /**
     * Computes a 64-bit fingerprint of all rendered statistics fields without allocating snapshots.
     */
    public synchronized long visualFingerprint() {
        long h = 0x9E3779B97F4A7C15L;
        h = mix(h, totalPayIn);
        h = mix(h, totalPayOut);
        h = mix(h, totalGameCount);
        h = mix(h, totalBonusCount);
        h = mix(h, totalBigBonusCount);
        h = mix(h, baselineMedals);
        h = mix(h, maxChainCount);
        h = mix(h, normalGameCount);
        h = mix(h, normalBallsSpent);
        h = mix(h, slumpHistory.size());
        for (int i = 0; i < slumpHistory.size(); i++) {
            SlumpPoint p = slumpHistory.get(i);
            h = mix(h, p.gameCount());
            h = mix(h, p.netMedals());
        }
        h = mix(h, hitHistory.size());
        for (int i = 0; i < hitHistory.size(); i++) {
            HitRecord r = hitHistory.get(i);
            h = mix(h, r.gamesSinceLastHit());
            h = mix(h, r.rush() ? 1L : 0L);
            h = mix(h, r.chainCount());
        }
        return h;
    }

    private static long mix(long h, long value) {
        h ^= value + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h;
    }
}
