// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.BallRepository;
import net.sabafly.slotmachine.database.MedalRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class CurrencyConcurrencyTest {

    private static final class DelayedCountingMedalRepository implements MedalRepository {
        private final Map<UUID, MedalAccount> store = new ConcurrentHashMap<>();
        private final long delayMillis;
        private final AtomicInteger findByUuidCount = new AtomicInteger();
        private final AtomicInteger upsertCount = new AtomicInteger();
        private final AtomicInteger activeQueries = new AtomicInteger();
        private final AtomicInteger maxConcurrentQueries = new AtomicInteger();
        private volatile CountDownLatch overlapLatch;

        DelayedCountingMedalRepository(long delayMillis) {
            this.delayMillis = delayMillis;
        }

        void setOverlapLatch(CountDownLatch latch) {
            this.overlapLatch = latch;
        }

        void resetCounters() {
            findByUuidCount.set(0);
            upsertCount.set(0);
            maxConcurrentQueries.set(0);
        }

        private void simulateJdbcDelay(boolean trackOverlap) {
            int current = activeQueries.incrementAndGet();
            maxConcurrentQueries.accumulateAndGet(current, Math::max);
            try {
                if (trackOverlap) {
                    CountDownLatch latch = overlapLatch;
                    if (latch != null) {
                        latch.countDown();
                        latch.await(2, TimeUnit.SECONDS);
                    }
                }
                if (delayMillis > 0) {
                    Thread.sleep(delayMillis);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            } finally {
                activeQueries.decrementAndGet();
            }
        }

        @Override
        public Optional<MedalAccount> findByUuid(UUID uuid) {
            findByUuidCount.incrementAndGet();
            simulateJdbcDelay(true);
            return Optional.ofNullable(store.get(uuid));
        }

        @Override
        public Optional<MedalAccount> findByName(String name) {
            simulateJdbcDelay(false);
            return store.values().stream()
                    .filter(a -> a.playerName() != null && a.playerName().equalsIgnoreCase(name))
                    .findFirst();
        }

        @Override
        public List<MedalAccount> findAll() {
            simulateJdbcDelay(false);
            return new ArrayList<>(store.values());
        }

        @Override
        public void upsert(MedalAccount account) {
            upsertCount.incrementAndGet();
            simulateJdbcDelay(false);
            store.put(account.playerUuid(), account);
        }
    }

    private static final class DelayedCountingBallRepository implements BallRepository {
        private final Map<UUID, BallAccount> store = new ConcurrentHashMap<>();
        private final long delayMillis;
        private final AtomicInteger findByUuidCount = new AtomicInteger();
        private final AtomicInteger upsertCount = new AtomicInteger();
        private final AtomicInteger activeQueries = new AtomicInteger();
        private final AtomicInteger maxConcurrentQueries = new AtomicInteger();
        private volatile CountDownLatch overlapLatch;

        DelayedCountingBallRepository(long delayMillis) {
            this.delayMillis = delayMillis;
        }

        void setOverlapLatch(CountDownLatch latch) {
            this.overlapLatch = latch;
        }

        void resetCounters() {
            findByUuidCount.set(0);
            upsertCount.set(0);
            maxConcurrentQueries.set(0);
        }

        private void simulateJdbcDelay(boolean trackOverlap) {
            int current = activeQueries.incrementAndGet();
            maxConcurrentQueries.accumulateAndGet(current, Math::max);
            try {
                if (trackOverlap) {
                    CountDownLatch latch = overlapLatch;
                    if (latch != null) {
                        latch.countDown();
                        latch.await(2, TimeUnit.SECONDS);
                    }
                }
                if (delayMillis > 0) {
                    Thread.sleep(delayMillis);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            } finally {
                activeQueries.decrementAndGet();
            }
        }

        @Override
        public Optional<BallAccount> findByUuid(UUID uuid) {
            findByUuidCount.incrementAndGet();
            simulateJdbcDelay(true);
            return Optional.ofNullable(store.get(uuid));
        }

        @Override
        public Optional<BallAccount> findByName(String name) {
            simulateJdbcDelay(false);
            return store.values().stream()
                    .filter(a -> a.playerName() != null && a.playerName().equalsIgnoreCase(name))
                    .findFirst();
        }

        @Override
        public List<BallAccount> findAll() {
            simulateJdbcDelay(false);
            return new ArrayList<>(store.values());
        }

        @Override
        public void upsert(BallAccount account) {
            upsertCount.incrementAndGet();
            simulateJdbcDelay(false);
            store.put(account.playerUuid(), account);
        }
    }

    @Test
    void distinctPlayersExecuteMedalPurchaseAndWithdrawInParallel() throws Exception {
        DelayedCountingMedalRepository repo = new DelayedCountingMedalRepository(50);
        PluginConfig config = new PluginConfig();
        config.lend.savedMedalMaxUsePerDay = 500;
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            MedalService service = new MedalService(repo, config, executor);
            UUID playerA = UUID.randomUUID();
            UUID playerB = UUID.randomUUID();

            service.addMedal(playerA, "Alice", 1000);
            service.addMedal(playerB, "Bob", 1000);

            CountDownLatch bothInJdbc = new CountDownLatch(2);
            repo.setOverlapLatch(bothInJdbc);

            CompletableFuture<Boolean> purchaseA = service.tryPurchaseAsync(playerA, "Alice", 100);
            CompletableFuture<MedalService.WithdrawResult> withdrawB = service.tryWithdrawDailyWithBalanceAsync(playerB, "Bob", 200);

            assertTrue(bothInJdbc.await(2, TimeUnit.SECONDS), "Distinct players must enter JDBC concurrently");
            assertTrue(purchaseA.get(5, TimeUnit.SECONDS));
            MedalService.WithdrawResult resB = withdrawB.get(5, TimeUnit.SECONDS);
            assertTrue(resB.success());
            assertEquals(800L, resB.remainingBalance());
            assertTrue(repo.maxConcurrentQueries.get() >= 2);
            assertEquals(900L, service.getBalance(playerA));
            assertEquals(800L, service.getBalance(playerB));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void distinctPlayersExecuteBallPurchaseAndWithdrawInParallel() throws Exception {
        DelayedCountingBallRepository repo = new DelayedCountingBallRepository(50);
        PluginConfig config = new PluginConfig();
        config.pachinko.savedBallMaxUsePerDay = 500;
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            BallService service = new BallService(repo, config, executor);
            UUID playerA = UUID.randomUUID();
            UUID playerB = UUID.randomUUID();

            service.addBall(playerA, "Alice", 1000);
            service.addBall(playerB, "Bob", 1000);

            CountDownLatch bothInJdbc = new CountDownLatch(2);
            repo.setOverlapLatch(bothInJdbc);

            CompletableFuture<Boolean> purchaseA = service.tryPurchaseAsync(playerA, "Alice", 150);
            CompletableFuture<BallService.WithdrawResult> withdrawB = service.tryWithdrawDailyWithBalanceAsync(playerB, "Bob", 250);

            assertTrue(bothInJdbc.await(2, TimeUnit.SECONDS), "Distinct players must enter JDBC concurrently");
            assertTrue(purchaseA.get(5, TimeUnit.SECONDS));
            BallService.WithdrawResult resB = withdrawB.get(5, TimeUnit.SECONDS);
            assertTrue(resB.success());
            assertEquals(750L, resB.remainingBalance());
            assertTrue(repo.maxConcurrentQueries.get() >= 2);
            assertEquals(850L, service.getBalance(playerA));
            assertEquals(750L, service.getBalance(playerB));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void samePlayerConcurrentMutationsRemainAtomicAndEnforceDailyLimit() throws Exception {
        DelayedCountingMedalRepository medalRepo = new DelayedCountingMedalRepository(1);
        DelayedCountingBallRepository ballRepo = new DelayedCountingBallRepository(1);
        PluginConfig config = new PluginConfig();
        config.lend.savedMedalMaxUsePerDay = 300;
        config.pachinko.savedBallMaxUsePerDay = 300;
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            MedalService medalService = new MedalService(medalRepo, config, executor);
            BallService ballService = new BallService(ballRepo, config, executor);
            UUID player = UUID.randomUUID();

            medalService.addMedal(player, "Tester", 500);
            ballService.addBall(player, "Tester", 500);

            // 10 concurrent withdrawals of 100 (daily limit = 300 -> at most 3 succeed)
            // + 10 concurrent purchases of 100 (total balance = 500 -> remaining 200 -> at most 2 succeed)
            CountDownLatch start = new CountDownLatch(1);
            AtomicLong medalWithdrawn = new AtomicLong();
            AtomicLong medalPurchased = new AtomicLong();
            AtomicLong ballWithdrawn = new AtomicLong();
            AtomicLong ballPurchased = new AtomicLong();
            List<CompletableFuture<Void>> tasks = new ArrayList<>();

            for (int i = 0; i < 10; i++) {
                tasks.add(CompletableFuture.runAsync(() -> {
                    awaitQuietly(start);
                    var r = medalService.tryWithdrawDailyWithBalance(player, "Tester", 100);
                    assertTrue(r.remainingBalance() >= 0);
                    if (r.success()) medalWithdrawn.addAndGet(100);
                }, executor));
                tasks.add(CompletableFuture.runAsync(() -> {
                    awaitQuietly(start);
                    var r = medalService.tryPurchaseWithBalance(player, "Tester", 100);
                    assertTrue(r.remainingBalance() >= 0);
                    if (r.success()) medalPurchased.addAndGet(100);
                }, executor));
                tasks.add(CompletableFuture.runAsync(() -> {
                    awaitQuietly(start);
                    var r = ballService.tryWithdrawDailyWithBalance(player, "Tester", 100);
                    assertTrue(r.remainingBalance() >= 0);
                    if (r.success()) ballWithdrawn.addAndGet(100);
                }, executor));
                tasks.add(CompletableFuture.runAsync(() -> {
                    awaitQuietly(start);
                    var r = ballService.tryPurchaseWithBalance(player, "Tester", 100);
                    assertTrue(r.remainingBalance() >= 0);
                    if (r.success()) ballPurchased.addAndGet(100);
                }, executor));
            }

            start.countDown();
            CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);

            assertTrue(medalWithdrawn.get() <= 300, "Medal daily limit exceeded: " + medalWithdrawn.get());
            assertEquals(500L - medalWithdrawn.get() - medalPurchased.get(), medalService.getBalance(player));
            assertEquals(0L, medalService.getBalance(player));

            assertTrue(ballWithdrawn.get() <= 300, "Ball daily limit exceeded: " + ballWithdrawn.get());
            assertEquals(500L - ballWithdrawn.get() - ballPurchased.get(), ballService.getBalance(player));
            assertEquals(0L, ballService.getBalance(player));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void combinedAtomicPurchaseUsesSingleReadAndSingleWrite() {
        DelayedCountingMedalRepository medalRepo = new DelayedCountingMedalRepository(0);
        DelayedCountingBallRepository ballRepo = new DelayedCountingBallRepository(0);
        PluginConfig config = new PluginConfig();
        MedalService medalService = new MedalService(medalRepo, config);
        BallService ballService = new BallService(ballRepo, config);
        try {
            UUID player = UUID.randomUUID();
            medalService.addMedal(player, "Buyer", 250);
            ballService.addBall(player, "Buyer", 250);

            medalRepo.resetCounters();
            MedalService.PurchaseResult bulk = medalService.tryPurchaseUpToWithBalance(player, "Buyer", 60, 10);
            assertTrue(bulk.success());
            assertEquals(4, bulk.purchasedCount());
            assertEquals(10L, bulk.remainingBalance());
            assertEquals(1, medalRepo.findByUuidCount.get());
            assertEquals(1, medalRepo.upsertCount.get());

            medalRepo.resetCounters();
            MedalService.PurchaseResult insufficient = medalService.tryPurchaseUpToWithBalance(player, "Buyer", 60, 10);
            assertFalse(insufficient.success());
            assertEquals(0, insufficient.purchasedCount());
            assertEquals(10L, insufficient.remainingBalance());
            assertEquals(1, medalRepo.findByUuidCount.get());
            assertEquals(0, medalRepo.upsertCount.get());

            ballRepo.resetCounters();
            BallService.PurchaseResult ballSingle = ballService.tryPurchaseWithBalance(player, "Buyer", 100);
            assertTrue(ballSingle.success());
            assertEquals(1, ballSingle.purchasedCount());
            assertEquals(150L, ballSingle.remainingBalance());
            assertEquals(1, ballRepo.findByUuidCount.get());
            assertEquals(1, ballRepo.upsertCount.get());

            ballRepo.resetCounters();
            BallService.PurchaseResult freeItem = ballService.tryPurchaseUpToWithBalance(player, "Buyer", 0, 10);
            assertTrue(freeItem.success());
            assertEquals(1, freeItem.purchasedCount());
            assertEquals(150L, freeItem.remainingBalance());
            assertEquals(1, ballRepo.findByUuidCount.get());
            assertEquals(0, ballRepo.upsertCount.get());
        } finally {
            medalService.shutdown();
            ballService.shutdown();
        }
    }

    @Test
    void asyncPurchaseDispatchIsSubMillisecondUnderSimulated20msJdbcLatency() throws Exception {
        DelayedCountingMedalRepository repo = new DelayedCountingMedalRepository(20);
        PluginConfig config = new PluginConfig();
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            MedalService service = new MedalService(repo, config, executor);
            UUID player = UUID.randomUUID();
            service.addMedal(player, "Bench", 10_000);

            // Warm up executor threads
            service.getBalanceAsync(player).get(5, TimeUnit.SECONDS);

            // Baseline synchronous purchase + refresh (1 find + 1 upsert = 2x 20ms = >= 40ms)
            long syncStart = System.nanoTime();
            MedalService.PurchaseResult syncRes = service.tryPurchaseWithBalance(player, "Bench", 10);
            long syncElapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - syncStart);
            assertTrue(syncRes.success());
            assertTrue(syncElapsedMs >= 35, "Expected simulated JDBC latency >= 35ms, got " + syncElapsedMs + "ms");

            // Async dispatch on entity/caller thread must return in < 1ms
            int iterations = 10;
            List<CompletableFuture<MedalService.PurchaseResult>> futures = new ArrayList<>(iterations);
            long dispatchStart = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                futures.add(service.tryPurchaseUpToWithBalanceAsync(player, "Bench", 10, 1));
            }
            long totalDispatchNanos = System.nanoTime() - dispatchStart;
            double avgDispatchMs = (totalDispatchNanos / (double) iterations) / 1_000_000.0;
            assertTrue(avgDispatchMs < 1.0, "Expected average async dispatch < 1ms, got " + avgDispatchMs + "ms");

            for (var future : futures) {
                assertTrue(future.get(5, TimeUnit.SECONDS).success());
            }
            assertEquals(10_000L - 10L - (iterations * 10L), service.getBalance(player));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }
}
