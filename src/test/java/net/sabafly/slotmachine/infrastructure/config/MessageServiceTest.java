package net.sabafly.slotmachine.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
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

        // Newly added bundled keys are merged and available
        assertNotEquals("command.give-success", service.getRaw("command.give-success"));
        assertNotEquals("slot.setting-wand-cycled", service.getRaw("slot.setting-wand-cycled"));
        assertNotEquals("slot.machine-already-exists", service.getRaw("slot.machine-already-exists"));

        // Merged keys are persisted back to disk
        String persisted = Files.readString(existingFile);
        assertTrue(persisted.contains("Custom no perm"));
        assertTrue(persisted.contains("give-success"));
        assertTrue(persisted.contains("setting-wand-cycled"));
    }

    @Test
    void loadCopiesBundledDefaultsWhenFileDoesNotExist(@TempDir Path tempDir) {
        MessageService service = new MessageService(tempDir, Logger.getLogger("MessageServiceTest"));
        assertTrue(service.load());
        assertTrue(Files.exists(tempDir.resolve("messages.yml")));
        assertNotEquals("command.give-success", service.getRaw("command.give-success"));
        assertEquals("nonexistent.key", service.getRaw("nonexistent.key"));
    }
}
