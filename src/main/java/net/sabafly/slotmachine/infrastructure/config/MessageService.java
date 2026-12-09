package net.sabafly.slotmachine.infrastructure.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

public class MessageService {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final Path filePath;
    private final Logger logger;
    private ConfigurationNode rootNode;
    private String prefix = "<red><bold>SlotMachine</bold></red> <dark_gray>»</dark_gray> ";

    public MessageService(Path dataFolder, Logger logger) {
        this.filePath = dataFolder.resolve("messages.yml");
        this.logger = logger;
    }

    public boolean load() {
        try {
            Files.createDirectories(filePath.getParent());
            if (Files.notExists(filePath)) {
                try (InputStream in = getClass().getResourceAsStream("/messages.yml")) {
                    if (in != null) {
                        Files.copy(in, filePath);
                    }
                }
            }
            YamlConfigurationLoader loader = YamlConfigurationLoader.builder().path(filePath).build();
            this.rootNode = loader.load();
            this.prefix = rootNode.node("prefix").getString(this.prefix);
            return true;
        } catch (IOException e) {
            logger.warning("Failed to load messages.yml: " + e.getMessage());
            return false;
        }
    }

    public Component get(String key, TagResolver... resolvers) {
        String raw = getRaw(key);
        TagResolver[] allResolvers = new TagResolver[resolvers.length + 1];
        allResolvers[0] = Placeholder.parsed("prefix", prefix);
        System.arraycopy(resolvers, 0, allResolvers, 1, resolvers.length);
        return MINI_MESSAGE.deserialize(raw, allResolvers);
    }

    public String getRaw(String key) {
        if (rootNode == null) {
            return key;
        }
        Object[] path = key.split("\\.");
        return rootNode.node(path).getString(key);
    }
}
