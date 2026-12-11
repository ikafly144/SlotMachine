package net.sabafly.slotmachine.infrastructure.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class MessageService {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final Path filePath;
    private final Logger logger;
    private @Nullable ConfigurationNode rootNode;
    private @Nullable ConfigurationNode defaultNode;
    private String prefix = "<red><bold>SlotMachine</bold></red> <dark_gray>»</dark_gray> ";

    public MessageService(Path dataFolder, Logger logger) {
        this.filePath = dataFolder.resolve("messages.yml");
        this.logger = logger;
    }

    public boolean load() {
        try {
            Files.createDirectories(filePath.getParent());
            this.defaultNode = loadBundledDefaults();

            boolean freshlyCreated = false;
            if (Files.notExists(filePath)) {
                try (InputStream in = getClass().getResourceAsStream("/messages.yml")) {
                    if (in != null) {
                        Files.copy(in, filePath);
                        freshlyCreated = true;
                    }
                }
            }

            YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                    .path(filePath)
                    .indent(2)
                    .nodeStyle(NodeStyle.BLOCK)
                    .build();
            ConfigurationNode loaded = loader.load();
            if (!freshlyCreated && defaultNode != null && mergeMissing(loaded, defaultNode)) {
                try {
                    loader.save(loaded);
                } catch (IOException e) {
                    logger.warning("Failed to save merged default keys to messages.yml: " + e.getMessage());
                }
            }

            this.rootNode = loaded;
            String loadedPrefix = getRawOrNull("prefix");
            if (loadedPrefix != null) {
                this.prefix = loadedPrefix;
            }
            return true;
        } catch (IOException e) {
            logger.warning("Failed to load messages.yml: " + e.getMessage());
            return false;
        }
    }

    public Component get(String key, TagResolver... resolvers) {
        String raw = getRaw(key);
        return deserialize(raw, resolvers);
    }

    public List<Component> getList(String key, TagResolver... resolvers) {
        List<String> rawLines = getRawList(key);
        if (rawLines.isEmpty()) {
            return List.of();
        }
        List<Component> result = new ArrayList<>(rawLines.size());
        for (String line : rawLines) {
            if (line == null || line.isEmpty()) {
                result.add(Component.empty());
            } else {
                result.add(deserialize(line, resolvers));
            }
        }
        return result;
    }

    public String getRaw(String key) {
        String value = getRawOrNull(key);
        return value != null ? value : key;
    }

    private Component deserialize(String raw, TagResolver... resolvers) {
        TagResolver[] allResolvers = new TagResolver[resolvers.length + 1];
        allResolvers[0] = Placeholder.parsed("prefix", prefix);
        System.arraycopy(resolvers, 0, allResolvers, 1, resolvers.length);
        return MINI_MESSAGE.deserialize(raw, allResolvers);
    }

    private @Nullable String getRawOrNull(String key) {
        Object[] path = key.split("\\.");
        if (rootNode != null) {
            String value = rootNode.node(path).getString();
            if (value != null) {
                return value;
            }
        }
        if (defaultNode != null) {
            return defaultNode.node(path).getString();
        }
        return null;
    }

    private List<String> getRawList(String key) {
        Object[] path = key.split("\\.");
        if (rootNode != null) {
            List<String> list = readStringList(rootNode.node(path));
            if (list != null) {
                return list;
            }
        }
        if (defaultNode != null) {
            List<String> fallback = readStringList(defaultNode.node(path));
            if (fallback != null) {
                return fallback;
            }
        }
        return List.of();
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

    private @Nullable ConfigurationNode loadBundledDefaults() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/messages.yml")) {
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
