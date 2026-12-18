// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.stream.Stream;

public class MessageService {
    public static final String FALLBACK_LOCALE = "en_US";
    public static final List<String> BUNDLED_LOCALES = List.of("en_US", "ja_JP");
    private static final String DEFAULT_PREFIX = "<red><bold>SlotMachine</bold></red> <dark_gray>»</dark_gray> ";
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final Path dataFolder;
    private final Path langDir;
    private final Logger logger;

    private final Map<String, ConfigurationNode> loadedLocales = new ConcurrentHashMap<>();
    private final Map<String, ConfigurationNode> bundledLocales = new ConcurrentHashMap<>();
    private final Map<String, String> languageToLocale = new ConcurrentHashMap<>();
    private final AtomicLong reloadGeneration = new AtomicLong(0);
    private volatile String defaultLocaleKey = FALLBACK_LOCALE;

    public MessageService(Path dataFolder, Logger logger) {
        this.dataFolder = dataFolder;
        this.langDir = dataFolder.resolve("lang");
        this.logger = logger;
    }

    public boolean load() {
        return load(FALLBACK_LOCALE);
    }

    public boolean load(@Nullable String configuredDefaultLocale) {
        boolean hasExistingState = !loadedLocales.isEmpty();
        boolean anyLoadError = false;
        Map<String, ConfigurationNode> newBundled = new LinkedHashMap<>();
        Map<String, ConfigurationNode> newLoaded = new LinkedHashMap<>();
        Map<String, String> newLangMap = new LinkedHashMap<>();

        try {
            Files.createDirectories(langDir);

            Path legacyMessages = dataFolder.resolve("messages.yml");
            if (Files.exists(legacyMessages)) {
                logger.info("Legacy messages.yml detected; language files now live in plugins/SlotMachine/lang/ (en_US.yml, ja_JP.yml).");
            }

            // 1. Load & extract bundled locales, isolating parse/IO errors per locale
            for (String code : BUNDLED_LOCALES) {
                String normalized = normalizeLocaleCode(code);
                ConfigurationNode bundled = null;
                try {
                    bundled = loadBundledLocale(code);
                    if (bundled != null) {
                        newBundled.put(normalized, bundled);
                    }
                } catch (IOException e) {
                    anyLoadError = true;
                    logger.warning("Failed to load bundled language resource " + code + ".yml: " + e.getMessage());
                }

                Path targetFile = langDir.resolve(code + ".yml");
                boolean freshlyCreated = false;
                if (Files.notExists(targetFile)) {
                    try (InputStream in = getClass().getResourceAsStream("/lang/" + code + ".yml")) {
                        if (in != null) {
                            Files.copy(in, targetFile);
                            freshlyCreated = true;
                        }
                    } catch (IOException e) {
                        anyLoadError = true;
                        logger.warning("Failed to extract default language file " + targetFile.getFileName() + ": " + e.getMessage());
                    }
                }

                ConfigurationNode loadedNode = null;
                if (Files.exists(targetFile)) {
                    try {
                        YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                                .path(targetFile)
                                .indent(2)
                                .nodeStyle(NodeStyle.BLOCK)
                                .build();
                        ConfigurationNode node = loader.load();
                        if (!freshlyCreated && bundled != null && mergeMissing(node, bundled)) {
                            try {
                                loader.save(node);
                            } catch (IOException e) {
                                logger.warning("Failed to save merged default keys to " + targetFile.getFileName() + ": " + e.getMessage());
                            }
                        }
                        loadedNode = node;
                    } catch (IOException e) {
                        anyLoadError = true;
                        logger.warning("Failed to parse language file " + targetFile.getFileName() + ": " + e.getMessage());
                    }
                }

                if (loadedNode != null) {
                    newLoaded.put(normalized, loadedNode);
                    registerLanguageMapping(newLangMap, normalized);
                } else if (bundled != null) {
                    newLoaded.put(normalized, bundled);
                    registerLanguageMapping(newLangMap, normalized);
                }
            }

            // 2. Load any additional admin-provided lang/*.yml files
            try (Stream<Path> files = Files.list(langDir)) {
                List<Path> ymlFiles = files
                        .filter(Files::isRegularFile)
                        .filter(p -> {
                            String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                            return name.endsWith(".yml") || name.endsWith(".yaml");
                        })
                        .sorted()
                        .toList();
                for (Path file : ymlFiles) {
                    String fileName = file.getFileName().toString();
                    int dot = fileName.lastIndexOf('.');
                    if (dot <= 0) {
                        continue;
                    }
                    String normalized = normalizeLocaleCode(fileName.substring(0, dot));
                    if (newLoaded.containsKey(normalized)) {
                        continue;
                    }
                    try {
                        YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                                .path(file)
                                .indent(2)
                                .nodeStyle(NodeStyle.BLOCK)
                                .build();
                        newLoaded.put(normalized, loader.load());
                        registerLanguageMapping(newLangMap, normalized);
                    } catch (IOException e) {
                        anyLoadError = true;
                        logger.warning("Failed to load custom language file " + fileName + ": " + e.getMessage());
                    }
                }
            }

            // On reload after a previous successful load, keep existing working state if any file failed
            if (anyLoadError && hasExistingState) {
                return false;
            }

            String resolvedDefault = normalizeLocaleCode(
                    configuredDefaultLocale != null && !configuredDefaultLocale.isBlank()
                            ? configuredDefaultLocale
                            : FALLBACK_LOCALE
            );
            if (!newLoaded.containsKey(resolvedDefault)) {
                String langFallback = newLangMap.get(extractLanguage(resolvedDefault));
                if (langFallback != null && newLoaded.containsKey(langFallback)) {
                    resolvedDefault = langFallback;
                } else {
                    logger.warning("Configured default-locale '" + configuredDefaultLocale + "' was not found; falling back to " + FALLBACK_LOCALE + ".");
                    resolvedDefault = normalizeLocaleCode(FALLBACK_LOCALE);
                }
            }

            bundledLocales.clear();
            bundledLocales.putAll(newBundled);
            loadedLocales.clear();
            loadedLocales.putAll(newLoaded);
            languageToLocale.clear();
            languageToLocale.putAll(newLangMap);
            defaultLocaleKey = resolvedDefault;
            reloadGeneration.incrementAndGet();
            return !anyLoadError;
        } catch (IOException e) {
            logger.warning("Failed to load language files: " + e.getMessage());
            if (!hasExistingState) {
                commitBundledFallback(newBundled, newLoaded, newLangMap);
            }
            return false;
        }
    }

    private void commitBundledFallback(
            Map<String, ConfigurationNode> existingBundled,
            Map<String, ConfigurationNode> existingLoaded,
            Map<String, String> existingLangMap
    ) {
        for (String code : BUNDLED_LOCALES) {
            String normalized = normalizeLocaleCode(code);
            if (!existingBundled.containsKey(normalized)) {
                try {
                    ConfigurationNode bundled = loadBundledLocale(code);
                    if (bundled != null) {
                        existingBundled.put(normalized, bundled);
                    }
                } catch (IOException ignored) {
                }
            }
            ConfigurationNode bundled = existingBundled.get(normalized);
            if (!existingLoaded.containsKey(normalized) && bundled != null) {
                existingLoaded.put(normalized, bundled);
                registerLanguageMapping(existingLangMap, normalized);
            }
        }
        if (!existingLoaded.isEmpty()) {
            bundledLocales.clear();
            bundledLocales.putAll(existingBundled);
            loadedLocales.clear();
            loadedLocales.putAll(existingLoaded);
            languageToLocale.clear();
            languageToLocale.putAll(existingLangMap);
            defaultLocaleKey = normalizeLocaleCode(FALLBACK_LOCALE);
            reloadGeneration.incrementAndGet();
        }
    }

    public String getDefaultLocaleKey() {
        return defaultLocaleKey;
    }

    public long getReloadGeneration() {
        return reloadGeneration.get();
    }

    public Component get(String key, TagResolver... resolvers) {
        return get((Locale) null, key, resolvers);
    }

    public Component get(@Nullable CommandSender sender, String key, TagResolver... resolvers) {
        return get(localeOf(sender), key, resolvers);
    }

    public Component get(@Nullable Locale locale, String key, TagResolver... resolvers) {
        String resolvedLocale = resolveLocaleKey(locale);
        String raw = getRawForResolved(resolvedLocale, key);
        return deserialize(resolvedLocale, raw, resolvers);
    }

    public List<Component> getList(String key, TagResolver... resolvers) {
        return getList((Locale) null, key, resolvers);
    }

    public List<Component> getList(@Nullable CommandSender sender, String key, TagResolver... resolvers) {
        return getList(localeOf(sender), key, resolvers);
    }

    public List<Component> getList(@Nullable Locale locale, String key, TagResolver... resolvers) {
        String resolvedLocale = resolveLocaleKey(locale);
        List<String> rawLines = getRawListForResolved(resolvedLocale, key);
        if (rawLines.isEmpty()) {
            return List.of();
        }
        List<Component> result = new ArrayList<>(rawLines.size());
        for (String line : rawLines) {
            if (line == null || line.isEmpty()) {
                result.add(Component.empty());
            } else {
                result.add(deserialize(resolvedLocale, line, resolvers));
            }
        }
        return result;
    }

    public String getRaw(String key) {
        return getRaw((Locale) null, key);
    }

    public String getRaw(@Nullable CommandSender sender, String key) {
        return getRaw(localeOf(sender), key);
    }

    public String getRaw(@Nullable Locale locale, String key) {
        String resolvedLocale = resolveLocaleKey(locale);
        return getRawForResolved(resolvedLocale, key);
    }

    public static @Nullable Locale localeOf(@Nullable CommandSender sender) {
        if (sender instanceof Player player) {
            return player.locale();
        }
        return null;
    }

    public String resolveLocaleKey(@Nullable Locale locale) {
        if (locale != null) {
            String normalized = normalizeLocaleCode(locale.toString());
            if (loadedLocales.containsKey(normalized)) {
                return normalized;
            }
            String lang = locale.getLanguage().toLowerCase(Locale.ROOT);
            if (!lang.isEmpty()) {
                if (loadedLocales.containsKey(lang)) {
                    return lang;
                }
                String mapped = languageToLocale.get(lang);
                if (mapped != null && loadedLocales.containsKey(mapped)) {
                    return mapped;
                }
            }
        }
        if (loadedLocales.containsKey(defaultLocaleKey)) {
            return defaultLocaleKey;
        }
        return normalizeLocaleCode(FALLBACK_LOCALE);
    }

    private Component deserialize(String resolvedLocale, String raw, TagResolver... resolvers) {
        String resolvedPrefix = getRawOrNull(resolvedLocale, "prefix");
        if (resolvedPrefix == null) {
            resolvedPrefix = DEFAULT_PREFIX;
        }
        TagResolver[] allResolvers = new TagResolver[resolvers.length + 1];
        allResolvers[0] = Placeholder.parsed("prefix", resolvedPrefix);
        System.arraycopy(resolvers, 0, allResolvers, 1, resolvers.length);
        return MINI_MESSAGE.deserialize(raw, allResolvers);
    }

    private String getRawForResolved(String resolvedLocale, String key) {
        String value = getRawOrNull(resolvedLocale, key);
        return value != null ? value : key;
    }

    private @Nullable String getRawOrNull(String resolvedLocale, String key) {
        Object[] path = key.split("\\.");
        for (ConfigurationNode node : fallbackChain(resolvedLocale)) {
            String value = node.node(path).getString();
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private List<String> getRawListForResolved(String resolvedLocale, String key) {
        Object[] path = key.split("\\.");
        for (ConfigurationNode node : fallbackChain(resolvedLocale)) {
            List<String> list = readStringList(node.node(path));
            if (list != null) {
                return list;
            }
        }
        return List.of();
    }

    private List<ConfigurationNode> fallbackChain(String resolvedLocale) {
        List<ConfigurationNode> chain = new ArrayList<>(6);
        addIfPresent(chain, loadedLocales.get(resolvedLocale));
        addIfPresent(chain, bundledLocales.get(resolvedLocale));

        String lang = extractLanguage(resolvedLocale);
        if (!lang.isEmpty() && !lang.equals(resolvedLocale)) {
            addIfPresent(chain, loadedLocales.get(lang));
            addIfPresent(chain, bundledLocales.get(lang));
            String langFallback = languageToLocale.get(lang);
            if (langFallback != null && !langFallback.equals(resolvedLocale) && !langFallback.equals(lang)) {
                addIfPresent(chain, loadedLocales.get(langFallback));
                addIfPresent(chain, bundledLocales.get(langFallback));
            }
        }

        if (!resolvedLocale.equals(defaultLocaleKey)) {
            addIfPresent(chain, loadedLocales.get(defaultLocaleKey));
            addIfPresent(chain, bundledLocales.get(defaultLocaleKey));
        }
        String enKey = normalizeLocaleCode(FALLBACK_LOCALE);
        if (!resolvedLocale.equals(enKey) && !defaultLocaleKey.equals(enKey)) {
            addIfPresent(chain, loadedLocales.get(enKey));
            addIfPresent(chain, bundledLocales.get(enKey));
        }
        return chain;
    }

    private static void addIfPresent(List<ConfigurationNode> list, @Nullable ConfigurationNode node) {
        if (node != null && !list.contains(node)) {
            list.add(node);
        }
    }

    private static void registerLanguageMapping(Map<String, String> langMap, String normalizedLocale) {
        String lang = extractLanguage(normalizedLocale);
        if (lang.isEmpty()) {
            return;
        }
        if (normalizedLocale.equals(lang)) {
            langMap.put(lang, normalizedLocale);
        } else {
            langMap.putIfAbsent(lang, normalizedLocale);
        }
    }

    static String normalizeLocaleCode(String raw) {
        String cleaned = raw.trim().replace('-', '_');
        int idx = cleaned.indexOf('_');
        if (idx < 0) {
            return cleaned.toLowerCase(Locale.ROOT);
        }
        String lang = cleaned.substring(0, idx).toLowerCase(Locale.ROOT);
        String region = cleaned.substring(idx + 1).toUpperCase(Locale.ROOT);
        return lang + "_" + region;
    }

    private static String extractLanguage(String normalizedLocale) {
        int idx = normalizedLocale.indexOf('_');
        return (idx >= 0 ? normalizedLocale.substring(0, idx) : normalizedLocale).toLowerCase(Locale.ROOT);
    }

    private static @Nullable List<String> readStringList(ConfigurationNode node) {
        if (node.virtual() || node.raw() == null) {
            return null;
        }
        try {
            if (node.isList()) {
                List<String> list = node.getList(String.class);
                return list != null ? list : List.of();
            }
            String single = node.getString();
            return single != null ? List.of(single) : null;
        } catch (SerializationException e) {
            return null;
        }
    }

    private @Nullable ConfigurationNode loadBundledLocale(String code) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/lang/" + code + ".yml")) {
            if (in == null) {
                return null;
            }
            YamlConfigurationLoader defaultLoader = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
                    .build();
            return defaultLoader.load();
        }
    }

    private static boolean mergeMissing(ConfigurationNode target, ConfigurationNode defaults) throws IOException {
        boolean modified = false;
        if (defaults.isMap()) {
            for (Map.Entry<Object, ? extends ConfigurationNode> entry : defaults.childrenMap().entrySet()) {
                if (mergeMissing(target.node(entry.getKey()), entry.getValue())) {
                    modified = true;
                }
            }
            return modified;
        }
        if (target.virtual() || target.raw() == null) {
            target.set(defaults.raw());
            return true;
        }
        return false;
    }
}
