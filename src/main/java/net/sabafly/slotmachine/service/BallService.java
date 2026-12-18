// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.BallRepository;
import net.sabafly.slotmachine.database.BallRepository.BallAccount;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

public class BallService {
    public record WithdrawResult(boolean success, long remainingBalance, @Nullable LocalDate withdrawDate) {
        public WithdrawResult(boolean success, long remainingBalance) {
            this(success, remainingBalance, null);
        }
    }

    public record PurchaseResult(boolean success, int purchasedCount, long remainingBalance) {}

    private static final class RefCountedLock {
        final ReentrantLock lock = new ReentrantLock();
        int refs = 0;
    }

    private final BallRepository repository;
    private final PluginConfig config;
    private final Executor asyncExecutor;
    private final boolean ownsExecutor;
    private final ConcurrentHashMap<UUID, RefCountedLock> playerLocks = new ConcurrentHashMap<>();

    public BallService(BallRepository repository, PluginConfig config) {
        this(repository, config, createDefaultExecutor("SlotMachine-BallIO"), true);
    }

    public BallService(BallRepository repository, PluginConfig config, Executor asyncExecutor) {
        this(repository, config, Objects.requireNonNull(asyncExecutor, "asyncExecutor"), false);
    }

    private BallService(BallRepository repository, PluginConfig config, Executor asyncExecutor, boolean ownsExecutor) {
        this.repository = repository;
        this.config = config;
        this.asyncExecutor = asyncExecutor;
        this.ownsExecutor = ownsExecutor;
    }

    private static ExecutorService createDefaultExecutor(String namePrefix) {
        AtomicInteger counter = new AtomicInteger(1);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                4,
                4,
                30L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(),
                r -> {
                    Thread t = new Thread(r, namePrefix + "-" + counter.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                }
        );
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    public void shutdown() {
        if (ownsExecutor && asyncExecutor instanceof ExecutorService es) {
            es.shutdown();
        }
    }

    private <T> T withPlayerLock(UUID uuid, Supplier<T> action) {
        Objects.requireNonNull(uuid, "uuid");
        RefCountedLock entry = playerLocks.compute(uuid, (k, existing) -> {
            RefCountedLock e = existing != null ? existing : new RefCountedLock();
            e.refs++;
            return e;
        });
        entry.lock.lock();
        try {
            return action.get();
        } finally {
            entry.lock.unlock();
            playerLocks.computeIfPresent(uuid, (k, existing) -> {
                existing.refs--;
                return existing.refs == 0 ? null : existing;
            });
        }
    }

    private void withPlayerLockVoid(UUID uuid, Runnable action) {
        withPlayerLock(uuid, () -> {
            action.run();
            return null;
        });
    }

    public long getBalance(UUID uuid) {
        return withPlayerLock(uuid, () -> repository.findByUuid(uuid).map(BallAccount::balance).orElse(0L));
    }

    public CompletableFuture<Long> getBalanceAsync(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> getBalance(uuid), asyncExecutor);
    }

    public long addBall(UUID uuid, @Nullable String playerName, long amount) {
        return withPlayerLock(uuid, () -> {
            if (amount <= 0) return repository.findByUuid(uuid).map(BallAccount::balance).orElse(0L);
            BallAccount current = repository.findByUuid(uuid)
                    .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
            long nextBalance = amount > Long.MAX_VALUE - current.balance()
                    ? Long.MAX_VALUE
                    : current.balance() + amount;
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
            return nextBalance;
        });
    }

    public CompletableFuture<Long> addBallAsync(UUID uuid, @Nullable String playerName, long amount) {
        return CompletableFuture.supplyAsync(() -> addBall(uuid, playerName, amount), asyncExecutor);
    }

    public long removeBall(UUID uuid, @Nullable String playerName, long amount) {
        return withPlayerLock(uuid, () -> {
            if (amount <= 0) return repository.findByUuid(uuid).map(BallAccount::balance).orElse(0L);
            BallAccount current = repository.findByUuid(uuid)
                    .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
            long nextBalance = Math.max(0L, current.balance() - amount);
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
            return nextBalance;
        });
    }

    public CompletableFuture<Long> removeBallAsync(UUID uuid, @Nullable String playerName, long amount) {
        return CompletableFuture.supplyAsync(() -> removeBall(uuid, playerName, amount), asyncExecutor);
    }

    public void setBall(UUID uuid, @Nullable String playerName, long amount) {
        withPlayerLockVoid(uuid, () -> {
            long clamped = Math.max(0L, amount);
            BallAccount current = repository.findByUuid(uuid)
                    .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(uuid, resolvedName, clamped, current.dailyUsed(), current.lastUsedDate()));
        });
    }

    public CompletableFuture<Void> setBallAsync(UUID uuid, @Nullable String playerName, long amount) {
        return CompletableFuture.runAsync(() -> setBall(uuid, playerName, amount), asyncExecutor);
    }

    public boolean tryPurchase(UUID uuid, @Nullable String playerName, long priceBalls) {
        if (priceBalls <= 0) return true;
        return tryPurchaseWithBalance(uuid, playerName, priceBalls).success();
    }

    public CompletableFuture<Boolean> tryPurchaseAsync(UUID uuid, @Nullable String playerName, long priceBalls) {
        return CompletableFuture.supplyAsync(() -> tryPurchase(uuid, playerName, priceBalls), asyncExecutor);
    }

    public PurchaseResult tryPurchaseWithBalance(UUID uuid, @Nullable String playerName, long priceBalls) {
        return tryPurchaseUpToWithBalance(uuid, playerName, priceBalls, 1);
    }

    public CompletableFuture<PurchaseResult> tryPurchaseWithBalanceAsync(UUID uuid, @Nullable String playerName, long priceBalls) {
        return CompletableFuture.supplyAsync(() -> tryPurchaseWithBalance(uuid, playerName, priceBalls), asyncExecutor);
    }

    public PurchaseResult tryPurchaseUpToWithBalance(UUID uuid, @Nullable String playerName, long unitPriceBalls, int maxCount) {
        return withPlayerLock(uuid, () -> {
            BallAccount current = repository.findByUuid(uuid).orElse(null);
            long currentBalance = current != null ? current.balance() : 0L;
            if (maxCount <= 0) {
                return new PurchaseResult(false, 0, currentBalance);
            }
            if (unitPriceBalls <= 0) {
                return new PurchaseResult(true, 1, currentBalance);
            }
            if (current == null || currentBalance < unitPriceBalls) {
                return new PurchaseResult(false, 0, currentBalance);
            }
            int count = (int) Math.min(maxCount, currentBalance / unitPriceBalls);
            long totalCost = unitPriceBalls * count;
            long nextBalance = currentBalance - totalCost;
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
            return new PurchaseResult(true, count, nextBalance);
        });
    }

    public CompletableFuture<PurchaseResult> tryPurchaseUpToWithBalanceAsync(
            UUID uuid,
            @Nullable String playerName,
            long unitPriceBalls,
            int maxCount
    ) {
        return CompletableFuture.supplyAsync(() -> tryPurchaseUpToWithBalance(uuid, playerName, unitPriceBalls, maxCount), asyncExecutor);
    }

    public WithdrawResult tryWithdrawDailyWithBalance(UUID uuid, @Nullable String playerName, long amount) {
        return withPlayerLock(uuid, () -> {
            if (amount <= 0) {
                return new WithdrawResult(false, repository.findByUuid(uuid).map(BallAccount::balance).orElse(0L));
            }
            LocalDate today = LocalDate.now();
            BallAccount current = repository.findByUuid(uuid).orElse(null);
            if (current == null) {
                return new WithdrawResult(false, 0L);
            }
            if (current.balance() < amount) {
                return new WithdrawResult(false, current.balance());
            }
            long usedToday = today.equals(current.lastUsedDate()) ? current.dailyUsed() : 0L;
            long maxUse = config.pachinko.savedBallMaxUsePerDay;
            if (usedToday >= maxUse || amount > maxUse - usedToday) {
                return new WithdrawResult(false, current.balance());
            }
            long nextBalance = current.balance() - amount;
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(
                    uuid,
                    resolvedName,
                    nextBalance,
                    usedToday + amount,
                    today
            ));
            return new WithdrawResult(true, nextBalance, today);
        });
    }

    public CompletableFuture<WithdrawResult> tryWithdrawDailyWithBalanceAsync(UUID uuid, @Nullable String playerName, long amount) {
        return CompletableFuture.supplyAsync(() -> tryWithdrawDailyWithBalance(uuid, playerName, amount), asyncExecutor);
    }

    public boolean tryWithdrawDaily(UUID uuid, @Nullable String playerName, long amount) {
        return tryWithdrawDailyWithBalance(uuid, playerName, amount).success();
    }

    public void refundDailyWithdraw(UUID uuid, @Nullable String playerName, long amount) {
        refundDailyWithdraw(uuid, playerName, amount, LocalDate.now());
    }

    public void refundDailyWithdraw(UUID uuid, @Nullable String playerName, long amount, @Nullable LocalDate withdrawDate) {
        withPlayerLockVoid(uuid, () -> {
            if (amount <= 0) return;
            BallAccount current = repository.findByUuid(uuid)
                    .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
            long nextBalance = amount > Long.MAX_VALUE - current.balance()
                    ? Long.MAX_VALUE
                    : current.balance() + amount;
            long nextDailyUsed = (withdrawDate != null && withdrawDate.equals(current.lastUsedDate()))
                    ? Math.max(0L, current.dailyUsed() - amount)
                    : current.dailyUsed();
            String resolvedName = playerName != null ? playerName : current.playerName();
            repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, nextDailyUsed, current.lastUsedDate()));
        });
    }

    public CompletableFuture<Void> refundDailyWithdrawAsync(UUID uuid, @Nullable String playerName, long amount, @Nullable LocalDate withdrawDate) {
        return CompletableFuture.runAsync(() -> refundDailyWithdraw(uuid, playerName, amount, withdrawDate), asyncExecutor);
    }

    public Optional<BallAccount> findByName(String name) {
        return repository.findByName(name);
    }

    public CompletableFuture<Optional<BallAccount>> findByNameAsync(String name) {
        return CompletableFuture.supplyAsync(() -> findByName(name), asyncExecutor);
    }

    public List<BallAccount> listAll() {
        return repository.findAll();
    }

    public CompletableFuture<List<BallAccount>> listAllAsync() {
        return CompletableFuture.supplyAsync(this::listAll, asyncExecutor);
    }
}
