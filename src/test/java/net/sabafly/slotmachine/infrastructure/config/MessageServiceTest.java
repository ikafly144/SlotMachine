package net.sabafly.slotmachine.infrastructure.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MessageServiceTest {

    @Test
    void loadMergesMissingDefaultKeysWhilePreservingCustomValues(@TempDir Path tempDir) throws Exception {
        Path existingFile = tempDir.resolve("messages.yml");
        Files.writeString(existingFile, """
                prefix: "<blue>[Custom]</blue> "
                command:
                  no-permission: "<prefix>Custom no perm"
                """);

        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load());

        // Existing custom value is preserved
        assertEquals("<prefix>Custom no perm", service.getRaw("command.no-permission"));

        // Newly added bundled keys (scalar and list) are merged and available
        assertNotEquals("command.give-success", service.getRaw("command.give-success"));
        assertNotEquals("slot.setting-wand-cycled", service.getRaw("slot.setting-wand-cycled"));
        assertNotEquals("display.tray-count", service.getRaw("display.tray-count"));

        List<Component> ticketLore = service.getList("item.ticket-lore",
                Placeholder.unparsed("date", "2026-12-11"),
                Placeholder.unparsed("coins", "123"));
        assertEquals(5, ticketLore.size());
        assertEquals("2026-12-11", PlainTextComponentSerializer.plainText().serialize(ticketLore.get(0)));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(ticketLore.get(1)).contains("123"));
        assertEquals(Component.empty(), ticketLore.get(2));

        // Merged keys are persisted back to disk
        String persisted = Files.readString(existingFile);
        assertTrue(persisted.contains("Custom no perm"));
        assertTrue(persisted.contains("give-success"));
        assertTrue(persisted.contains("admin-wand-lore"));
    }

    @Test
    void loadAdoptsLoadedMessagesEvenWhenMergedSaveFails(@TempDir Path tempDir) throws Exception {
        Path existingFile = tempDir.resolve("messages.yml");
        Files.writeString(existingFile, """
                prefix: "<green>[RO]</green> "
                command:
                  no-permission: "<prefix>ReadOnly custom"
                """);
        boolean madeReadOnly = existingFile.toFile().setReadOnly();
        try {
            MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
            assertTrue(service.load());

            String rendered = PlainTextComponentSerializer.plainText().serialize(service.get("command.no-permission"));
            assertEquals("[RO] ReadOnly custom", rendered);
            assertNotEquals("command.give-success", service.getRaw("command.give-success"));
            assertFalse(service.getList("item.admin-wand-lore").isEmpty());
        } finally {
            if (madeReadOnly) {
                existingFile.toFile().setWritable(true);
            }
        }
    }

    @Test
    void loadCopiesBundledDefaultsWhenFileDoesNotExist(@TempDir Path tempDir) {
        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load());
        assertTrue(Files.exists(tempDir.resolve("messages.yml")));
        assertNotEquals("command.give-success", service.getRaw("command.give-success"));
        assertFalse(service.getList("menu.config-info-lore").isEmpty());
        assertEquals("nonexistent.key", service.getRaw("nonexistent.key"));
        assertTrue(service.getList("nonexistent.list").isEmpty());
    }
}
