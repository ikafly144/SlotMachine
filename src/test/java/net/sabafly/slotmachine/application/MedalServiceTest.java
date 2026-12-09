package net.sabafly.slotmachine.application;

import net.sabafly.slotmachine.infrastructure.config.PluginConfig;
import net.sabafly.slotmachine.infrastructure.persistence.DatabaseManager;
import net.sabafly.slotmachine.infrastructure.persistence.H2MedalRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MedalServiceTest {

    @Test
    void purchaseAndDailyWithdrawLimitWorkAtomically() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:medal_svc_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            PluginConfig config = new PluginConfig();
            config.lend.savedMedalMaxUsePerDay = 100;
            MedalService service = new MedalService(new H2MedalRepository(db), config);
            UUID uuid = UUID.randomUUID();

            assertEquals(200, service.addMedal(uuid, "ikafly144", 200));
            assertTrue(service.tryPurchase(uuid, "ikafly144", 50));
            assertEquals(150, service.getBalance(uuid));
            assertFalse(service.tryPurchase(uuid, "ikafly144", 200));

            assertTrue(service.tryWithdrawDaily(uuid, "ikafly144", 60));
            assertEquals(90, service.getBalance(uuid));
            // 60 + 50 = 110 > 100 daily limit
            assertFalse(service.tryWithdrawDaily(uuid, "ikafly144", 50));
            assertTrue(service.tryWithdrawDaily(uuid, "ikafly144", 40));
            assertEquals(50, service.getBalance(uuid));
        }
    }
}
