// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.BallRepository;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BallServiceTest {

    private static class InMemoryBallRepository implements BallRepository {
        private final Map<UUID, BallAccount> map = new HashMap<>();

        @Override
        public Optional<BallAccount> findByUuid(UUID uuid) {
            return Optional.ofNullable(map.get(uuid));
        }

        @Override
        public Optional<BallAccount> findByName(String name) {
            return map.values().stream()
                    .filter(a -> a.playerName() != null && a.playerName().equalsIgnoreCase(name))
                    .findFirst();
        }

        @Override
        public List<BallAccount> findAll() {
            return new ArrayList<>(map.values());
        }

        @Override
        public void upsert(BallAccount account) {
            map.put(account.playerUuid(), account);
        }
    }

    @Test
    void addWithdrawPurchaseAndRefundRespectDailyLimit() {
        PluginConfig config = new PluginConfig();
        config.pachinko.savedBallMaxUsePerDay = 500L;
        BallService service = new BallService(new InMemoryBallRepository(), config);
        UUID uuid = UUID.randomUUID();

        assertEquals(1000L, service.addBall(uuid, "Tester", 1000L));
        assertEquals(1000L, service.getBalance(uuid));

        // Withdraw within daily limit (250 + 250 = 500)
        BallService.WithdrawResult r1 = service.tryWithdrawDailyWithBalance(uuid, "Tester", 250L);
        assertTrue(r1.success());
        assertEquals(750L, r1.remainingBalance());

        BallService.WithdrawResult r2 = service.tryWithdrawDailyWithBalance(uuid, "Tester", 250L);
        assertTrue(r2.success());
        assertEquals(500L, r2.remainingBalance());

        // Exceeds daily limit
        BallService.WithdrawResult r3 = service.tryWithdrawDailyWithBalance(uuid, "Tester", 250L);
        assertFalse(r3.success());
        assertEquals(500L, r3.remainingBalance());

        // Refund restores balance & daily quota
        service.refundDailyWithdraw(uuid, "Tester", 250L);
        assertEquals(750L, service.getBalance(uuid));
        assertTrue(service.tryWithdrawDaily(uuid, "Tester", 250L));

        // Purchase prize with saved balls
        assertTrue(service.tryPurchase(uuid, "Tester", 400L));
        assertEquals(100L, service.getBalance(uuid));
        assertFalse(service.tryPurchase(uuid, "Tester", 200L));
    }

    @Test
    void refundWithPreviousWithdrawDateRestoresBalanceWithoutReducingTodayQuota() {
        PluginConfig config = new PluginConfig();
        config.pachinko.savedBallMaxUsePerDay = 500L;
        BallService service = new BallService(new InMemoryBallRepository(), config);
        UUID uuid = UUID.randomUUID();

        service.addBall(uuid, "Tester", 1000L);
        BallService.WithdrawResult todayWithdraw = service.tryWithdrawDailyWithBalance(uuid, "Tester", 500L);
        assertTrue(todayWithdraw.success());
        assertNotNull(todayWithdraw.withdrawDate());
        assertFalse(service.tryWithdrawDaily(uuid, "Tester", 100L));

        // Refunding a withdrawal from yesterday restores balance but keeps today's quota consumed
        service.refundDailyWithdraw(uuid, "Tester", 250L, todayWithdraw.withdrawDate().minusDays(1));
        assertEquals(750L, service.getBalance(uuid));
        assertFalse(service.tryWithdrawDaily(uuid, "Tester", 100L));

        // Refunding with today's withdrawDate restores today's quota
        service.refundDailyWithdraw(uuid, "Tester", 250L, todayWithdraw.withdrawDate());
        assertEquals(1000L, service.getBalance(uuid));
        assertTrue(service.tryWithdrawDaily(uuid, "Tester", 250L));
    }
}
