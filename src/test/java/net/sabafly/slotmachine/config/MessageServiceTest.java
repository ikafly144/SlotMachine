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
    void counterSignageReflectsDefaultLocaleReload(@TempDir Path tempDir) {
        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load("en_US"));

        PrizeCounterMachineType type = new PrizeCounterMachineType(service);
        CounterMachineEngine engine = (CounterMachineEngine) type.createEngine(1, 0, 0, 0, 0, null, new SlotStats());

        assertEquals("Prize Counter", type.displayName());
        assertEquals("Prize Counter", PLAIN.serialize(engine.getOverlayLines(0L).getFirst().text()));

        assertTrue(service.load("ja_JP"));
        assertEquals("景品交換所", type.displayName());
        assertEquals("景品交換所", PLAIN.serialize(engine.getOverlayLines(1L).getFirst().text()));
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
