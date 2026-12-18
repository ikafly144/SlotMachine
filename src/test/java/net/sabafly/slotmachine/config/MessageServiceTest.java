// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.config;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.counter.CounterMachineEngine;
import net.sabafly.slotmachine.slot.counter.PrizeCounterMachineType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MessageServiceTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @Test
    void bundledLocalesHaveExactKeyParity() throws Exception {
        Set<String> enKeys = loadBundledKeys("en_US");
        Set<String> jaKeys = loadBundledKeys("ja_JP");

        assertFalse(enKeys.isEmpty(), "en_US.yml must not be empty");

        Set<String> missingInJa = new TreeSet<>(enKeys);
        missingInJa.removeAll(jaKeys);

        Set<String> extraInJa = new TreeSet<>(jaKeys);
        extraInJa.removeAll(enKeys);

        assertTrue(missingInJa.isEmpty(), "Keys present in en_US.yml but missing in ja_JP.yml: " + missingInJa);
        assertTrue(extraInJa.isEmpty(), "Keys present in ja_JP.yml but missing in en_US.yml: " + extraInJa);
    }

    @Test
    void resolvesExactLanguageAndDefaultLocaleFallbacks(@TempDir Path tempDir) {
        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        assertEquals("en_US", service.resolveLocaleKey(Locale.US));
        assertEquals("en_US", service.resolveLocaleKey(Locale.UK));
        assertEquals("en_US", service.resolveLocaleKey(Locale.ENGLISH));
        assertEquals("ja_JP", service.resolveLocaleKey(Locale.JAPAN));
        assertEquals("ja_JP", service.resolveLocaleKey(Locale.JAPANESE));
        assertEquals("en_US", service.resolveLocaleKey(Locale.FRANCE));
        assertEquals("en_US", service.resolveLocaleKey(null));

        assertEquals("Prize Counter", service.getRaw(Locale.US, "display.prize-counter-name"));
        assertEquals("景品交換所", service.getRaw(Locale.JAPAN, "display.prize-counter-name"));
        assertEquals("Prize Counter", service.getRaw(Locale.FRANCE, "display.prize-counter-name"));

        // Switch default locale to ja_JP
        assertTrue(service.load("ja_JP"));
        assertEquals("ja_JP", service.getDefaultLocaleKey());
        assertEquals("ja_JP", service.resolveLocaleKey(Locale.FRANCE));
        assertEquals("ja_JP", service.resolveLocaleKey(null));
        assertEquals("景品交換所", service.getRaw(Locale.FRANCE, "display.prize-counter-name"));
        assertEquals("Prize Counter", service.getRaw(Locale.UK, "display.prize-counter-name"));
    }

    @Test
    void loadsCustomAdminLanguageFileAndFallsBackForMissingKeys(@TempDir Path tempDir) throws Exception {
        Path langDir = tempDir.resolve("lang");
        Files.createDirectories(langDir);
        Files.writeString(langDir.resolve("ko_KR.yml"), """
                display:
                  prize-counter-name: "경품 교환소"
                """, StandardCharsets.UTF_8);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        assertEquals("ko_KR", service.resolveLocaleKey(Locale.KOREA));
        assertEquals("ko_KR", service.resolveLocaleKey(Locale.KOREAN));
        assertEquals("경품 교환소", service.getRaw(Locale.KOREA, "display.prize-counter-name"));
        // Missing key in ko_KR.yml falls back to default-locale (en_US)
        assertEquals("Exchange Booth", service.getRaw(Locale.KOREA, "display.exchange-booth-name"));
    }

    @Test
    void prioritizesLanguageOnlyFileOverRegionalVariantAndFallsBackThroughLanguage(@TempDir Path tempDir) throws Exception {
        Path langDir = tempDir.resolve("lang");
        Files.createDirectories(langDir);
        Files.writeString(langDir.resolve("en.yml"), """
                display:
                  prize-counter-name: "Generic English Counter"
                """, StandardCharsets.UTF_8);
        Files.writeString(langDir.resolve("fr.yml"), """
                display:
                  prize-counter-name: "Comptoir des prix"
                """, StandardCharsets.UTF_8);
        Files.writeString(langDir.resolve("fr_CA.yml"), """
                prefix: "[CA] "
                """, StandardCharsets.UTF_8);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        // Exact match en_US still wins for US, while en_CA prefers en.yml over en_US.yml
        assertEquals("en_US", service.resolveLocaleKey(Locale.US));
        assertEquals("en", service.resolveLocaleKey(Locale.CANADA));
        assertEquals("Generic English Counter", service.getRaw(Locale.CANADA, "display.prize-counter-name"));

        // fr_CA exact match uses its own prefix, falls back to fr.yml for missing key, then en_US
        assertEquals("fr_CA", service.resolveLocaleKey(Locale.CANADA_FRENCH));
        assertEquals("[CA] ", service.getRaw(Locale.CANADA_FRENCH, "prefix"));
        assertEquals("Comptoir des prix", service.getRaw(Locale.CANADA_FRENCH, "display.prize-counter-name"));
        assertEquals("Exchange Booth", service.getRaw(Locale.CANADA_FRENCH, "display.exchange-booth-name"));
    }

    @Test
    void keepsBundledDefaultsOnBrokenStartupFileAndPreservesStateOnFailedReload(@TempDir Path tempDir) throws Exception {
        Path langDir = tempDir.resolve("lang");
        Files.createDirectories(langDir);
        Files.writeString(langDir.resolve("ja_JP.yml"), "display: [\n", StandardCharsets.UTF_8);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        // Initial load reports error, but still serves valid en_US and bundled ja_JP
        assertFalse(service.load("en_US"));
        assertEquals("Prize Counter", service.getRaw(Locale.US, "display.prize-counter-name"));
        assertEquals("景品交換所", service.getRaw(Locale.JAPAN, "display.prize-counter-name"));

        // Fix ja_JP.yml and reload cleanly with a custom value
        Files.writeString(langDir.resolve("ja_JP.yml"), """
                display:
                  prize-counter-name: "カスタム景品所"
                """, StandardCharsets.UTF_8);
        assertTrue(service.load("en_US"));
        assertEquals("カスタム景品所", service.getRaw(Locale.JAPAN, "display.prize-counter-name"));

        // Break ja_JP.yml on subsequent reload: should fail and preserve previously loaded state
        Files.writeString(langDir.resolve("ja_JP.yml"), "display: [\n", StandardCharsets.UTF_8);
        assertFalse(service.load("en_US"));
        assertEquals("カスタム景品所", service.getRaw(Locale.JAPAN, "display.prize-counter-name"));
    }

    @Test
    void mergesMissingKeysIntoExistingBundledLanguageFileOnReload(@TempDir Path tempDir) throws Exception {
        Path langDir = tempDir.resolve("lang");
        Files.createDirectories(langDir);
        Path enFile = langDir.resolve("en_US.yml");
        Files.writeString(enFile, """
                display:
                  prize-counter-name: "Custom Prize Desk"
                """, StandardCharsets.UTF_8);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        // Custom override preserved while missing keys are merged from bundled defaults
        assertEquals("Custom Prize Desk", service.getRaw(Locale.US, "display.prize-counter-name"));
        assertEquals("Exchange Booth", service.getRaw(Locale.US, "display.exchange-booth-name"));
        String saved = Files.readString(enFile, StandardCharsets.UTF_8);
        assertTrue(saved.contains("exchange-booth-name"), "Missing bundled keys should be merged into lang/en_US.yml");
    }

    @Test
    void counterSignageReflectsDefaultLocaleAndPrefixOnlyReload(@TempDir Path tempDir) throws Exception {
        Path langDir = tempDir.resolve("lang");
        Files.createDirectories(langDir);
        Path enFile = langDir.resolve("en_US.yml");
        Files.writeString(enFile, """
                prefix: "[A] "
                display:
                  prize-counter-sign: "<prefix>Desk"
                """, StandardCharsets.UTF_8);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        PrizeCounterMachineType type = new PrizeCounterMachineType(service);
        CounterMachineEngine engine = (CounterMachineEngine) type.createEngine(1, 0, 0, 0, 0, null, new SlotStats());

        assertEquals("[A] Desk", PLAIN.serialize(engine.getOverlayLines(0L).getFirst().text()));

        // Change only prefix while keeping display.prize-counter-sign identical
        String updated = Files.readString(enFile, StandardCharsets.UTF_8).replace("[A] ", "[B] ");
        Files.writeString(enFile, updated, StandardCharsets.UTF_8);
        assertTrue(service.load("en_US"));
        assertEquals("[B] Desk", PLAIN.serialize(engine.getOverlayLines(1L).getFirst().text()));

        // Switch default locale to ja_JP
        assertTrue(service.load("ja_JP"));
        assertEquals("景品交換所", type.displayName());
        assertEquals("景品交換所", PLAIN.serialize(engine.getOverlayLines(2L).getFirst().text()));
    }

    @Test
    void machineOverlaysRespectDefaultLocale(@TempDir Path tempDir) {
        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        var illusionType = new net.sabafly.slotmachine.slot.illusion.IllusionMachineType(service);
        var illusion = (net.sabafly.slotmachine.slot.illusion.IllusionEngine)
                illusionType.createEngine(1, 50, 0, 0, 0, null, new SlotStats());
        illusion.onSeatChanged(true);
        String enIllusion = PLAIN.serialize(illusion.getOverlayLines(0L).getFirst().text());
        assertTrue(enIllusion.contains("Shift:Leave"), "Expected English illusion hint: " + enIllusion);

        var witherType = new net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType(() -> 5, service);
        var wither = witherType.createEngine(3, 120, 0, 0, 0, null, new SlotStats());
        String enWitherHud = wither.getOverlayLines(0L).stream()
                .filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> PLAIN.serialize(l.text())).findFirst().orElse("");
        assertTrue(enWitherHud.contains("Balls:120 [L]"), "Expected English Wither HUD: " + enWitherHud);
        assertTrue(enWitherHud.contains("Right-click to sit"), "Expected English seat prompt: " + enWitherHud);

        var miningType = new net.sabafly.slotmachine.slot.mining.MiningPachinkoMachineType(() -> 5, service);
        var mining = miningType.createEngine(3, 80, 0, 0, 0, null, new SlotStats());
        String enMiningHud = mining.getOverlayLines(0L).stream()
                .filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> PLAIN.serialize(l.text())).findFirst().orElse("");
        assertTrue(enMiningHud.contains("Balls:80 [L]"), "Expected English Mining HUD: " + enMiningHud);

        // Switch default locale to ja_JP
        assertTrue(service.load("ja_JP"));
        String jaIllusion = PLAIN.serialize(illusion.getOverlayLines(1L).getFirst().text());
        assertTrue(jaIllusion.contains("Shift:離席"), "Expected Japanese illusion hint: " + jaIllusion);
        String jaWitherHud = wither.getOverlayLines(1L).stream()
                .filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> PLAIN.serialize(l.text())).findFirst().orElse("");
        assertTrue(jaWitherHud.contains("玉:120 [左]"), "Expected Japanese Wither HUD: " + jaWitherHud);
        assertTrue(jaWitherHud.contains("右クリックで着席"), "Expected Japanese seat prompt: " + jaWitherHud);
    }

    private static Set<String> loadBundledKeys(String localeCode) throws Exception {
        try (InputStream in = MessageService.class.getResourceAsStream("/lang/" + localeCode + ".yml")) {
            assertNotNull(in, "Missing bundled resource /lang/" + localeCode + ".yml");
            YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
                    .build();
            ConfigurationNode root = loader.load();
            Set<String> keys = new TreeSet<>();
            collectKeys(root, "", keys);
            return keys;
        }
    }

    private static void collectKeys(ConfigurationNode node, String prefix, Set<String> out) {
        if (node.isMap()) {
            for (Map.Entry<Object, ? extends ConfigurationNode> entry : node.childrenMap().entrySet()) {
                String childKey = prefix.isEmpty() ? String.valueOf(entry.getKey()) : prefix + "." + entry.getKey();
                collectKeys(entry.getValue(), childKey, out);
            }
        } else {
            out.add(prefix);
        }
    }
}
