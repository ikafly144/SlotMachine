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

            var res1 = service.tryWithdrawDailyWithBalance(uuid, "ikafly144", 60);
            assertTrue(res1.success());
            assertEquals(90, res1.remainingBalance());
            // 60 + 50 = 110 > 100 daily limit
            var res2 = service.tryWithdrawDailyWithBalance(uuid, "ikafly144", 50);
            assertFalse(res2.success());
            assertEquals(90, res2.remainingBalance());

            assertTrue(service.tryWithdrawDaily(uuid, "ikafly144", 40));
            assertEquals(50, service.getBalance(uuid));

            service.refundDailyWithdraw(uuid, "ikafly144", 40);
            assertEquals(90, service.getBalance(uuid));
            assertTrue(service.tryWithdrawDaily(uuid, "ikafly144", 40));
            assertEquals(50, service.getBalance(uuid));
        }
    }

    @Test
    void addMedalSaturatesAtLongMaxValueInsteadOfOverflowing() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:medal_overflow_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            MedalService service = new MedalService(new H2MedalRepository(db), new PluginConfig());
            UUID uuid = UUID.randomUUID();

            service.setMedal(uuid, "ikafly144", Long.MAX_VALUE - 10);
            long result = service.addMedal(uuid, "ikafly144", 100);
            assertEquals(Long.MAX_VALUE, result);
            assertEquals(Long.MAX_VALUE, service.getBalance(uuid));
        }
    }
}
