// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.sabafly.slotmachine.slot.pachinko.PachinkoStaging;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Runtime cache of official Minecraft block/ore/crack textures extracted from Mojang's official client.jar.
 * Never redistributes official Mojang textures inside the plugin JAR: downloads asynchronously on startup
 * into {@code plugins/SlotMachine/cache/mc-assets/<version>/}, caches only the needed PNGs, deletes the
 * temporary client.jar immediately, and falls back seamlessly to bundled sprites when offline or loading.
 */
public final class MinecraftAssetCache {
    private static final String VERSION_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final int SCENE_W = 80;
    private static final int SCENE_H = 70;

    private static volatile @Nullable BufferedImage blockStone;
    private static volatile @Nullable BufferedImage blockDeepslate;
    private static volatile @Nullable BufferedImage blockNetherrack;
    private static volatile Map<MiningPachinkoSpec.OreResult, BufferedImage> oreTextures = Map.of();
    private static volatile Map<MiningPachinkoSpec.OreResult, BufferedImage> deepslateOreTextures = Map.of();
    private static volatile @Nullable BufferedImage oreNetherGold;
    private static volatile BufferedImage[] crackTextures = new BufferedImage[5];
    private static volatile Map<MiningPachinkoSpec.CaveBiome, BufferedImage> biomeScenes = Map.of();
    private static volatile Map<MiningPachinkoSpec.StructureReach, BufferedImage> structureScenes = Map.of();
    private static volatile @Nullable BufferedImage witherBossNormal;
    private static volatile @Nullable BufferedImage witherBossArmor;
    private static volatile @Nullable BufferedImage witherSkeleton;
    private static volatile Map<PachinkoStaging.AllyType, BufferedImage> cutInPortraits = Map.of();
    private static final AtomicBoolean LOADED = new AtomicBoolean(false);
    private static final AtomicBoolean INIT_STARTED = new AtomicBoolean(false);

    private MinecraftAssetCache() {
    }

    public static boolean isLoaded() {
        return LOADED.get();
    }

    public static @Nullable BufferedImage getBlock(MiningPachinkoSpec.Mode mode) {
        return switch (mode) {
            case NETHER_LT -> blockNetherrack;
            case DEEPSLATE_RUSH -> blockDeepslate;
            case OVERWORLD_NORMAL -> blockStone;
        };
    }

    public static @Nullable BufferedImage getOre(MiningPachinkoSpec.OreResult ore) {
        return oreTextures.get(ore);
    }

    public static @Nullable BufferedImage getOre(MiningPachinkoSpec.Mode mode, MiningPachinkoSpec.OreResult ore) {
        if (mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            if (ore == MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS) {
                return oreTextures.get(MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS);
            }
            return oreNetherGold != null ? oreNetherGold : oreTextures.get(MiningPachinkoSpec.OreResult.GOLD);
        }
        if (mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            BufferedImage dsOre = deepslateOreTextures.get(ore);
            if (dsOre != null) {
                return dsOre;
            }
        }
        return oreTextures.get(ore);
    }

    public static @Nullable BufferedImage getCrack(int stage) {
        if (stage < 0 || stage >= crackTextures.length) return null;
        return crackTextures[stage];
    }

    public static @Nullable BufferedImage getBiome(MiningPachinkoSpec.CaveBiome biome) {
        return biomeScenes.get(biome);
    }

    public static @Nullable BufferedImage getStructure(MiningPachinkoSpec.StructureReach structure) {
        return structureScenes.get(structure);
    }

    public static @Nullable BufferedImage getWitherBoss(boolean armor) {
        return armor && witherBossArmor != null ? witherBossArmor : witherBossNormal;
    }

    public static @Nullable BufferedImage getWitherSkeleton() {
        return witherSkeleton;
    }

    public static @Nullable BufferedImage getCutInPortrait(PachinkoStaging.AllyType ally) {
        if (ally == null) {
            return cutInPortraits.get(PachinkoStaging.AllyType.NONE);
        }
        BufferedImage img = cutInPortraits.get(ally);
        return img != null ? img : cutInPortraits.get(PachinkoStaging.AllyType.NONE);
    }

    public static boolean hasWitherAssets() {
        return witherBossNormal != null
                && witherBossArmor != null
                && witherSkeleton != null
                && cutInPortraits.containsKey(PachinkoStaging.AllyType.NONE)
                && cutInPortraits.containsKey(PachinkoStaging.AllyType.AXOLOTL)
                && cutInPortraits.containsKey(PachinkoStaging.AllyType.BEES)
                && cutInPortraits.containsKey(PachinkoStaging.AllyType.WOLF)
                && cutInPortraits.containsKey(PachinkoStaging.AllyType.IRON_GOLEM);
    }

    /**
     * Asynchronously loads cached official Minecraft textures, or downloads client.jar from Mojang once
     * to extract & synthesize the textures into {@code dataFolder/cache/mc-assets/<mcVersion>/}.
     */
    public static void initializeAsync(Path dataFolder, String minecraftVersion, Logger logger) {
        if (!INIT_STARTED.compareAndSet(false, true)) {
            return;
        }
        String safeVersion = sanitizeVersion(minecraftVersion);
        Path cacheDir = dataFolder.resolve("cache").resolve("mc-assets").resolve(safeVersion);
        CompletableFuture.runAsync(() -> {
            try {
                if (loadFromCacheDir(cacheDir) && hasWitherAssets()) {
                    logger.info("Loaded cached official Minecraft textures (" + safeVersion + ").");
                    return;
                }
                logger.info("Downloading official Minecraft client assets (" + safeVersion + ") for machine texture cache...");
                Path tempJar = Files.createTempFile("slotmachine-mc-client-", ".jar");
                try {
                    if (downloadOfficialClientJar(safeVersion, tempJar)) {
                        if (populateFromClientJar(tempJar, cacheDir)) {
                            logger.info("Cached official Minecraft textures for P MINING RUSH (" + safeVersion + ").");
                        }
                    } else {
                        logger.warning("Could not fetch official Minecraft client assets; using bundled fallback sprites.");
                    }
                } finally {
                    Files.deleteIfExists(tempJar);
                }
            } catch (Exception e) {
                logger.warning("Failed to prepare official Minecraft asset cache (using fallback sprites): " + e.getMessage());
            }
        });
    }

    /**
     * Extracts required textures from a client.jar (ZIP) into {@code cacheDir}, synthesizes cave/structure
     * scenes from official block textures, and loads them into memory.
     */
    public static boolean populateFromClientJar(Path clientJarPath, Path cacheDir) throws IOException {
        Files.createDirectories(cacheDir);
        Map<String, BufferedImage> raw = new HashMap<>();
        String[] paths = {
                "stone", "deepslate", "netherrack",
                "coal_ore", "iron_ore", "lapis_ore", "redstone_ore", "gold_ore", "diamond_ore", "ancient_debris_side",
                "deepslate_coal_ore", "deepslate_iron_ore", "deepslate_lapis_ore",
                "deepslate_redstone_ore", "deepslate_gold_ore", "deepslate_diamond_ore", "nether_gold_ore",
                "destroy_stage_1", "destroy_stage_3", "destroy_stage_5", "destroy_stage_7", "destroy_stage_9",
                "dripstone_block", "pointed_dripstone_down_tip", "pointed_dripstone_down_frustum",
                "moss_block", "cave_vines_lit", "glow_lichen",
                "amethyst_block", "amethyst_cluster",
                "oak_planks", "oak_fence", "rail", "cobweb",
                "obsidian", "crying_obsidian", "gold_block", "nether_portal",
                "deepslate_bricks", "sculk", "sculk_vein", "soul_lantern"
        };

        Map<String, BufferedImage> rawEntities = new HashMap<>();
        String[] entityPaths = {
                "wither/wither",
                "wither/wither_invulnerable",
                "skeleton/wither_skeleton",
                "player/wide/steve",
                "axolotl/axolotl_lucy",
                "bee/bee",
                "wolf/wolf",
                "iron_golem/iron_golem"
        };
        BufferedImage stoneSword = null;

        try (ZipFile zip = new ZipFile(clientJarPath.toFile())) {
            for (String name : paths) {
                ZipEntry entry = zip.getEntry("assets/minecraft/textures/block/" + name + ".png");
                if (entry == null) {
                    continue;
                }
                try (InputStream is = zip.getInputStream(entry)) {
                    BufferedImage img = ImageIO.read(is);
                    if (img != null) {
                        raw.put(name, img);
                    }
                }
            }
            for (String entityPath : entityPaths) {
                ZipEntry entry = zip.getEntry("assets/minecraft/textures/entity/" + entityPath + ".png");
                if (entry == null) {
                    continue;
                }
                try (InputStream is = zip.getInputStream(entry)) {
                    BufferedImage img = ImageIO.read(is);
                    if (img != null) {
                        rawEntities.put(entityPath, img);
                    }
                }
            }
            ZipEntry swordEntry = zip.getEntry("assets/minecraft/textures/item/stone_sword.png");
            if (swordEntry != null) {
                try (InputStream is = zip.getInputStream(swordEntry)) {
                    stoneSword = ImageIO.read(is);
                }
            }
        }

        if (!raw.containsKey("stone") || !raw.containsKey("deepslate") || !raw.containsKey("netherrack")) {
            return false;
        }

        // Save directly extracted core textures
        saveIfPresent(cacheDir, "block_stone.png", raw.get("stone"));
        saveIfPresent(cacheDir, "block_deepslate.png", raw.get("deepslate"));
        saveIfPresent(cacheDir, "block_netherrack.png", raw.get("netherrack"));

        saveIfPresent(cacheDir, "ore_coal.png", raw.get("coal_ore"));
        saveIfPresent(cacheDir, "ore_iron.png", raw.get("iron_ore"));
        saveIfPresent(cacheDir, "ore_lapis.png", raw.get("lapis_ore"));
        saveIfPresent(cacheDir, "ore_redstone.png", raw.get("redstone_ore"));
        saveIfPresent(cacheDir, "ore_gold.png", raw.get("gold_ore"));
        saveIfPresent(cacheDir, "ore_diamond.png", raw.get("diamond_ore"));
        saveIfPresent(cacheDir, "ore_ancient_debris.png", raw.get("ancient_debris_side"));
        saveIfPresent(cacheDir, "ore_deepslate_coal.png", raw.get("deepslate_coal_ore"));
        saveIfPresent(cacheDir, "ore_deepslate_iron.png", raw.get("deepslate_iron_ore"));
        saveIfPresent(cacheDir, "ore_deepslate_lapis.png", raw.get("deepslate_lapis_ore"));
        saveIfPresent(cacheDir, "ore_deepslate_redstone.png", raw.get("deepslate_redstone_ore"));
        saveIfPresent(cacheDir, "ore_deepslate_gold.png", raw.get("deepslate_gold_ore"));
        saveIfPresent(cacheDir, "ore_deepslate_diamond.png", raw.get("deepslate_diamond_ore"));
        saveIfPresent(cacheDir, "ore_nether_gold.png", raw.get("nether_gold_ore"));

        saveIfPresent(cacheDir, "crack_0.png", raw.get("destroy_stage_1"));
        saveIfPresent(cacheDir, "crack_1.png", raw.get("destroy_stage_3"));
        saveIfPresent(cacheDir, "crack_2.png", raw.get("destroy_stage_5"));
        saveIfPresent(cacheDir, "crack_3.png", raw.get("destroy_stage_7"));
        saveIfPresent(cacheDir, "crack_4.png", raw.get("destroy_stage_9"));

        // Synthesize 80x70 cave biome scenes from official block textures
        saveIfPresent(cacheDir, "biome_dripstone.png", synthesizeDripstoneScene(raw));
        saveIfPresent(cacheDir, "biome_lush_cave.png", synthesizeLushCaveScene(raw));
        saveIfPresent(cacheDir, "biome_amethyst.png", synthesizeAmethystScene(raw));

        // Synthesize 80x70 structure SP scenes from official block textures
        saveIfPresent(cacheDir, "struct_mineshaft.png", synthesizeMineshaftScene(raw));
        saveIfPresent(cacheDir, "struct_ruined_portal.png", synthesizeRuinedPortalScene(raw));
        saveIfPresent(cacheDir, "struct_ancient_city.png", synthesizeAncientCityScene(raw));

        // Synthesize Wither & Cut-in portrait sprites from official entity textures
        saveIfPresent(cacheDir, "wither_normal.png", synthesizeWitherSprite(rawEntities.get("wither/wither")));
        saveIfPresent(cacheDir, "wither_armor.png", synthesizeWitherSprite(rawEntities.get("wither/wither_invulnerable")));
        saveIfPresent(cacheDir, "wither_skeleton.png", synthesizeWitherSkeletonSprite(rawEntities.get("skeleton/wither_skeleton"), stoneSword));
        saveIfPresent(cacheDir, "cutin_player.png", synthesizeStevePortrait(rawEntities.get("player/wide/steve")));
        saveIfPresent(cacheDir, "cutin_axolotl.png", synthesizeAxolotlPortrait(rawEntities.get("axolotl/axolotl_lucy")));
        saveIfPresent(cacheDir, "cutin_bee.png", synthesizeBeePortrait(rawEntities.get("bee/bee")));
        saveIfPresent(cacheDir, "cutin_wolf.png", synthesizeWolfPortrait(rawEntities.get("wolf/wolf")));
        saveIfPresent(cacheDir, "cutin_iron_golem.png", synthesizeIronGolemPortrait(rawEntities.get("iron_golem/iron_golem")));

        return loadFromCacheDir(cacheDir);
    }

    public static boolean loadFromCacheDir(Path cacheDir) {
        if (!Files.isDirectory(cacheDir)) {
            return false;
        }
        BufferedImage st = readCached(cacheDir, "block_stone.png");
        BufferedImage ds = readCached(cacheDir, "block_deepslate.png");
        BufferedImage nr = readCached(cacheDir, "block_netherrack.png");
        if (st == null || ds == null || nr == null) {
            return false;
        }

        Map<MiningPachinkoSpec.OreResult, BufferedImage> ores = new EnumMap<>(MiningPachinkoSpec.OreResult.class);
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.COAL, readCached(cacheDir, "ore_coal.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.IRON, readCached(cacheDir, "ore_iron.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.LAPIS, readCached(cacheDir, "ore_lapis.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.REDSTONE, readCached(cacheDir, "ore_redstone.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.GOLD, readCached(cacheDir, "ore_gold.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.DIAMOND, readCached(cacheDir, "ore_diamond.png"));
        putIfNotNull(ores, MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS, readCached(cacheDir, "ore_ancient_debris.png"));

        Map<MiningPachinkoSpec.OreResult, BufferedImage> dsOres = new EnumMap<>(MiningPachinkoSpec.OreResult.class);
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.COAL, readCached(cacheDir, "ore_deepslate_coal.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.IRON, readCached(cacheDir, "ore_deepslate_iron.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.LAPIS, readCached(cacheDir, "ore_deepslate_lapis.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.REDSTONE, readCached(cacheDir, "ore_deepslate_redstone.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.GOLD, readCached(cacheDir, "ore_deepslate_gold.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.DIAMOND, readCached(cacheDir, "ore_deepslate_diamond.png"));
        putIfNotNull(dsOres, MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS, readCached(cacheDir, "ore_ancient_debris.png"));
        BufferedImage netherGold = readCached(cacheDir, "ore_nether_gold.png");
        if (dsOres.isEmpty() || netherGold == null) {
            return false;
        }

        BufferedImage[] cracks = new BufferedImage[5];
        for (int i = 0; i < 5; i++) {
            cracks[i] = readCached(cacheDir, "crack_" + i + ".png");
        }

        Map<MiningPachinkoSpec.CaveBiome, BufferedImage> biomes = new EnumMap<>(MiningPachinkoSpec.CaveBiome.class);
        putIfNotNull(biomes, MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE, readCached(cacheDir, "biome_dripstone.png"));
        putIfNotNull(biomes, MiningPachinkoSpec.CaveBiome.LUSH_CAVE, readCached(cacheDir, "biome_lush_cave.png"));
        putIfNotNull(biomes, MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE, readCached(cacheDir, "biome_amethyst.png"));

        Map<MiningPachinkoSpec.StructureReach, BufferedImage> structs = new EnumMap<>(MiningPachinkoSpec.StructureReach.class);
        putIfNotNull(structs, MiningPachinkoSpec.StructureReach.MINESHAFT, readCached(cacheDir, "struct_mineshaft.png"));
        putIfNotNull(structs, MiningPachinkoSpec.StructureReach.RUINED_PORTAL, readCached(cacheDir, "struct_ruined_portal.png"));
        putIfNotNull(structs, MiningPachinkoSpec.StructureReach.ANCIENT_CITY, readCached(cacheDir, "struct_ancient_city.png"));

        blockStone = st;
        blockDeepslate = ds;
        blockNetherrack = nr;
        oreTextures = ores;
        deepslateOreTextures = dsOres;
        oreNetherGold = netherGold;
        crackTextures = cracks;
        biomeScenes = biomes;
        BufferedImage wNorm = readCached(cacheDir, "wither_normal.png");
        BufferedImage wArmor = readCached(cacheDir, "wither_armor.png");
        BufferedImage wSkel = readCached(cacheDir, "wither_skeleton.png");
        Map<PachinkoStaging.AllyType, BufferedImage> portraits = new EnumMap<>(PachinkoStaging.AllyType.class);
        BufferedImage steve = readCached(cacheDir, "cutin_player.png");
        putIfNotNull(portraits, PachinkoStaging.AllyType.NONE, steve);
        putIfNotNull(portraits, PachinkoStaging.AllyType.PLAYER, steve);
        putIfNotNull(portraits, PachinkoStaging.AllyType.AXOLOTL, readCached(cacheDir, "cutin_axolotl.png"));
        putIfNotNull(portraits, PachinkoStaging.AllyType.BEES, readCached(cacheDir, "cutin_bee.png"));
        putIfNotNull(portraits, PachinkoStaging.AllyType.WOLF, readCached(cacheDir, "cutin_wolf.png"));
        putIfNotNull(portraits, PachinkoStaging.AllyType.IRON_GOLEM, readCached(cacheDir, "cutin_iron_golem.png"));

        structureScenes = structs;
        witherBossNormal = wNorm;
        witherBossArmor = wArmor;
        witherSkeleton = wSkel;
        cutInPortraits = portraits;
        LOADED.set(true);
        return true;
    }

    /**
     * Test-only reset hook.
     */
    static void resetForTest() {
        blockStone = null;
        blockDeepslate = null;
        blockNetherrack = null;
        oreTextures = Map.of();
        deepslateOreTextures = Map.of();
        oreNetherGold = null;
        crackTextures = new BufferedImage[5];
        biomeScenes = Map.of();
        structureScenes = Map.of();
        witherBossNormal = null;
        witherBossArmor = null;
        witherSkeleton = null;
        cutInPortraits = Map.of();
        LOADED.set(false);
        INIT_STARTED.set(false);
    }

    private static boolean downloadOfficialClientJar(String requestedVersion, Path destJar) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        HttpRequest manifestReq = HttpRequest.newBuilder(URI.create(VERSION_MANIFEST_URL))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HttpResponse<String> manifestResp = client.send(manifestReq, HttpResponse.BodyHandlers.ofString());
        if (manifestResp.statusCode() != 200) {
            return false;
        }
        JsonObject manifest = JsonParser.parseString(manifestResp.body()).getAsJsonObject();
        String fallbackId = manifest.getAsJsonObject("latest").get("release").getAsString();
        String versionUrl = findVersionUrl(manifest.getAsJsonArray("versions"), requestedVersion);
        if (versionUrl == null) {
            versionUrl = findVersionUrl(manifest.getAsJsonArray("versions"), fallbackId);
        }
        if (versionUrl == null) {
            return false;
        }

        HttpRequest verReq = HttpRequest.newBuilder(URI.create(versionUrl))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HttpResponse<String> verResp = client.send(verReq, HttpResponse.BodyHandlers.ofString());
        if (verResp.statusCode() != 200) {
            return false;
        }
        JsonObject verJson = JsonParser.parseString(verResp.body()).getAsJsonObject();
        JsonObject downloads = verJson.getAsJsonObject("downloads");
        if (downloads == null || !downloads.has("client")) {
            return false;
        }
        String clientUrl = downloads.getAsJsonObject("client").get("url").getAsString();

        HttpRequest jarReq = HttpRequest.newBuilder(URI.create(clientUrl))
                .timeout(Duration.ofSeconds(45))
                .GET()
                .build();
        HttpResponse<Path> jarResp = client.send(jarReq, HttpResponse.BodyHandlers.ofFile(destJar));
        return jarResp.statusCode() == 200 && Files.size(destJar) > 1024;
    }

    private static @Nullable String findVersionUrl(JsonArray versions, String targetId) {
        if (versions == null || targetId == null) return null;
        for (JsonElement el : versions) {
            JsonObject obj = el.getAsJsonObject();
            if (targetId.equals(obj.get("id").getAsString())) {
                return obj.get("url").getAsString();
            }
        }
        return null;
    }

    private static BufferedImage synthesizeDripstoneScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage block = raw.getOrDefault("dripstone_block", raw.get("stone"));
        BufferedImage tip = raw.get("pointed_dripstone_down_tip");
        if (block != null) {
            for (int x = 0; x < SCENE_W; x += 16) {
                g.drawImage(block, x, 0, 16, 12, null);
                g.drawImage(block, x, SCENE_H - 12, 16, 12, null);
            }
        }
        if (tip != null) {
            for (int x = 2; x < SCENE_W - 10; x += 14) {
                g.drawImage(tip, x, 9, 12, 16, null);
            }
        }
        g.dispose();
        return img;
    }

    private static BufferedImage synthesizeLushCaveScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage moss = raw.get("moss_block");
        BufferedImage vine = raw.get("cave_vines_lit");
        if (moss != null) {
            for (int x = 0; x < SCENE_W; x += 16) {
                g.drawImage(moss, x, 0, 16, 10, null);
                g.drawImage(moss, x, SCENE_H - 10, 16, 10, null);
            }
        }
        if (vine != null) {
            for (int x = 4; x < SCENE_W - 10; x += 16) {
                g.drawImage(vine, x, 8, 12, 18, null);
            }
        }
        g.dispose();
        return img;
    }

    private static BufferedImage synthesizeAmethystScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage block = raw.get("amethyst_block");
        BufferedImage cluster = raw.get("amethyst_cluster");
        if (block != null) {
            for (int y = 0; y < SCENE_H; y += 16) {
                g.drawImage(block, 0, y, 12, 16, null);
                g.drawImage(block, SCENE_W - 12, y, 12, 16, null);
            }
        }
        if (cluster != null) {
            g.drawImage(cluster, 6, 14, 14, 14, null);
            g.drawImage(cluster, SCENE_W - 20, 16, 14, 14, null);
            g.drawImage(cluster, 8, SCENE_H - 26, 14, 14, null);
            g.drawImage(cluster, SCENE_W - 22, SCENE_H - 24, 14, 14, null);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage synthesizeMineshaftScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage planks = raw.get("oak_planks");
        BufferedImage rail = raw.get("rail");
        BufferedImage cobweb = raw.get("cobweb");
        if (planks != null) {
            for (int x = 6; x < SCENE_W - 6; x += 14) {
                g.drawImage(planks, x, 10, 14, 8, null);
            }
            for (int y = 18; y < SCENE_H - 6; y += 14) {
                g.drawImage(planks, 6, y, 8, 14, null);
                g.drawImage(planks, SCENE_W - 14, y, 8, 14, null);
            }
        }
        if (rail != null) {
            g.drawImage(rail, 28, SCENE_H - 16, 24, 14, null);
        }
        if (cobweb != null) {
            g.drawImage(cobweb, 12, 16, 14, 14, null);
            g.drawImage(cobweb, SCENE_W - 26, 16, 14, 14, null);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage synthesizeRuinedPortalScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage obsidian = raw.get("obsidian");
        BufferedImage crying = raw.get("crying_obsidian");
        BufferedImage gold = raw.get("gold_block");
        BufferedImage portal = raw.get("nether_portal");
        if (portal != null) {
            int frameH = Math.min(16, portal.getHeight());
            BufferedImage slice = portal.getSubimage(0, 0, Math.min(16, portal.getWidth()), frameH);
            g.drawImage(slice, 20, 16, 40, 42, null);
        }
        if (obsidian != null) {
            for (int y = 12; y < 58; y += 11) {
                BufferedImage b = (crying != null && (y / 11) % 2 == 1) ? crying : obsidian;
                g.drawImage(b, 12, y, 10, 11, null);
                g.drawImage(b, SCENE_W - 22, y, 10, 11, null);
            }
            for (int x = 12; x < SCENE_W - 12; x += 11) {
                g.drawImage(obsidian, x, 10, 11, 9, null);
            }
        }
        if (gold != null) {
            g.drawImage(gold, 34, 8, 12, 10, null);
        }
        g.dispose();
        return img;
    }

    private static BufferedImage synthesizeAncientCityScene(Map<String, BufferedImage> raw) {
        BufferedImage img = new BufferedImage(SCENE_W, SCENE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        BufferedImage bricks = raw.getOrDefault("deepslate_bricks", raw.get("deepslate"));
        BufferedImage sculk = raw.get("sculk");
        BufferedImage lantern = raw.get("soul_lantern");
        if (bricks != null) {
            for (int y = 10; y < SCENE_H - 8; y += 14) {
                g.drawImage(bricks, 4, y, 11, 14, null);
                g.drawImage(bricks, SCENE_W - 15, y, 11, 14, null);
            }
            for (int x = 14; x < SCENE_W - 14; x += 14) {
                g.drawImage(bricks, x, 8, 14, 9, null);
            }
        }
        if (sculk != null) {
            for (int x = 0; x < SCENE_W; x += 16) {
                g.drawImage(sculk, x, SCENE_H - 12, 16, 12, null);
            }
        }
        if (lantern != null) {
            int lh = Math.min(16, lantern.getHeight());
            BufferedImage lSlice = lantern.getSubimage(0, 0, Math.min(16, lantern.getWidth()), lh);
            g.drawImage(lSlice, 14, 18, 10, 12, null);
            g.drawImage(lSlice, SCENE_W - 24, 18, 10, 12, null);
        }
        g.setColor(new Color(0x06, 0xB6, 0xD4, 70));
        g.drawRect(14, 14, SCENE_W - 28, SCENE_H - 26);
        g.dispose();
        return img;
    }

    private static Graphics2D prepareGraphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        return g;
    }

    private static void saveIfPresent(Path dir, String filename, @Nullable BufferedImage img) throws IOException {
        if (img != null) {
            ImageIO.write(img, "png", dir.resolve(filename).toFile());
        }
    }

    private static @Nullable BufferedImage readCached(Path dir, String filename) {
        Path p = dir.resolve(filename);
        if (!Files.isRegularFile(p)) {
            return null;
        }
        try {
            return ImageIO.read(p.toFile());
        } catch (IOException e) {
            return null;
        }
    }

    private static <K> void putIfNotNull(Map<K, BufferedImage> map, K key, @Nullable BufferedImage img) {
        if (img != null) {
            map.put(key, img);
        }
    }

    private static String sanitizeVersion(String version) {
        if (version == null || version.isBlank()) {
            return "latest";
        }
        return version.replaceAll("[^0-9A-Za-z._-]", "_");
    }

    private static @Nullable BufferedImage cropSafe(@Nullable BufferedImage src, int x, int y, int w, int h) {
        if (src == null || x < 0 || y < 0 || w <= 0 || h <= 0) {
            return null;
        }
        if (x + w > src.getWidth() || y + h > src.getHeight()) {
            return null;
        }
        return src.getSubimage(x, y, w, h);
    }

    private static @Nullable BufferedImage synthesizeWitherSprite(@Nullable BufferedImage sheet) {
        if (sheet == null) {
            return null;
        }
        BufferedImage mainHead = cropSafe(sheet, 8, 8, 8, 8);
        BufferedImage sideHead = cropSafe(sheet, 38, 6, 6, 6);
        BufferedImage shoulders = cropSafe(sheet, 3, 19, 20, 3);
        BufferedImage spine = cropSafe(sheet, 3, 25, 3, 10);
        BufferedImage rib = cropSafe(sheet, 26, 24, 11, 2);
        if (mainHead == null) {
            return null;
        }
        BufferedImage out = new BufferedImage(36, 28, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (shoulders != null) {
            g.drawImage(shoulders, 4, 10, 28, 4, null);
        }
        if (spine != null) {
            g.drawImage(spine, 15, 13, 6, 14, null);
        }
        if (rib != null) {
            g.drawImage(rib, 10, 15, 16, 2, null);
            g.drawImage(rib, 12, 19, 12, 2, null);
            g.drawImage(rib, 14, 23, 8, 2, null);
        }
        if (sideHead != null) {
            g.drawImage(sideHead, 1, 5, 9, 9, null);
            g.drawImage(sideHead, 26, 5, 9, 9, null);
        }
        g.drawImage(mainHead, 12, 1, 12, 12, null);
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeWitherSkeletonSprite(
            @Nullable BufferedImage sheet,
            @Nullable BufferedImage stoneSword
    ) {
        if (sheet == null) {
            return null;
        }
        BufferedImage head = cropSafe(sheet, 8, 8, 8, 8);
        if (head == null) {
            return null;
        }
        BufferedImage torso = cropSafe(sheet, 20, 20, 8, 12);
        BufferedImage arm = cropSafe(sheet, 42, 18, 2, 12);
        BufferedImage leg = cropSafe(sheet, 2, 18, 2, 12);

        BufferedImage out = new BufferedImage(32, 34, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (leg != null) {
            g.drawImage(leg, 8, 23, 3, 10, null);
            g.drawImage(leg, 13, 23, 3, 10, null);
        }
        if (torso != null) {
            g.drawImage(torso, 8, 11, 8, 12, null);
        }
        if (arm != null) {
            g.drawImage(arm, 5, 11, 3, 12, null);
            g.drawImage(arm, 16, 11, 3, 12, null);
        }
        g.drawImage(head, 7, 1, 10, 10, null);
        if (stoneSword != null) {
            g.drawImage(stoneSword, 18, 4, 13, 13, null);
        }
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeStevePortrait(@Nullable BufferedImage sheet) {
        BufferedImage face = cropSafe(sheet, 8, 8, 8, 8);
        if (face == null) {
            return null;
        }
        BufferedImage hat = cropSafe(sheet, 40, 8, 8, 8);
        BufferedImage out = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(face, 0, 0, 20, 20, null);
        if (hat != null) {
            g.drawImage(hat, 0, 0, 20, 20, null);
        }
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeAxolotlPortrait(@Nullable BufferedImage sheet) {
        BufferedImage face = cropSafe(sheet, 5, 6, 8, 5);
        if (face == null) {
            return null;
        }
        BufferedImage topGills = cropSafe(sheet, 3, 37, 3, 3);
        BufferedImage sideGills = cropSafe(sheet, 11, 40, 3, 7);
        BufferedImage out = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (topGills != null) {
            g.drawImage(topGills, 5, 1, 10, 4, null);
        }
        if (sideGills != null) {
            g.drawImage(sideGills, 0, 5, 4, 10, null);
            g.drawImage(sideGills, 20, 5, -4, 10, null);
        }
        g.drawImage(face, 3, 5, 14, 11, null);
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeBeePortrait(@Nullable BufferedImage sheet) {
        BufferedImage face = cropSafe(sheet, 10, 10, 7, 7);
        if (face == null) {
            return null;
        }
        BufferedImage out = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(face, 1, 1, 18, 18, null);
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeWolfPortrait(@Nullable BufferedImage sheet) {
        BufferedImage face = cropSafe(sheet, 4, 4, 6, 6);
        if (face == null) {
            return null;
        }
        BufferedImage snout = cropSafe(sheet, 4, 14, 3, 3);
        BufferedImage ear = cropSafe(sheet, 17, 15, 2, 2);
        BufferedImage out = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (ear != null) {
            g.drawImage(ear, 2, 1, 5, 5, null);
            g.drawImage(ear, 13, 1, 5, 5, null);
        }
        g.drawImage(face, 2, 4, 16, 15, null);
        if (snout != null) {
            g.drawImage(snout, 7, 12, 6, 6, null);
        }
        g.dispose();
        return out;
    }

    private static @Nullable BufferedImage synthesizeIronGolemPortrait(@Nullable BufferedImage sheet) {
        BufferedImage face = cropSafe(sheet, 8, 8, 8, 10);
        if (face == null) {
            return null;
        }
        BufferedImage nose = cropSafe(sheet, 26, 2, 2, 4);
        BufferedImage out = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(face, 2, 0, 16, 20, null);
        if (nose != null) {
            g.drawImage(nose, 8, 10, 4, 8, null);
        }
        g.dispose();
        return out;
    }
}
