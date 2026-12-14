// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.config.PluginConfig;
import net.sabafly.slotmachine.database.BallRepository;
import net.sabafly.slotmachine.database.BallRepository.BallAccount;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class BallService {
    public record WithdrawResult(boolean success, long remainingBalance, @Nullable LocalDate withdrawDate) {
        public WithdrawResult(boolean success, long remainingBalance) {
            this(success, remainingBalance, null);
        }
    }

    private final BallRepository repository;
    private final PluginConfig config;

    public BallService(BallRepository repository, PluginConfig config) {
        this.repository = repository;
        this.config = config;
    }

    public synchronized long getBalance(UUID uuid) {
        return repository.findByUuid(uuid).map(BallAccount::balance).orElse(0L);
    }

    public synchronized long addBall(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) return getBalance(uuid);
        BallAccount current = repository.findByUuid(uuid)
                .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
        long nextBalance = amount > Long.MAX_VALUE - current.balance()
                ? Long.MAX_VALUE
                : current.balance() + amount;
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
        return nextBalance;
    }

    public synchronized long removeBall(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) return getBalance(uuid);
        BallAccount current = repository.findByUuid(uuid)
                .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
        long nextBalance = Math.max(0L, current.balance() - amount);
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new BallAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
        return nextBalance;
    }

    public synchronized void setBall(UUID uuid, @Nullable String playerName, long amount) {
        long clamped = Math.max(0L, amount);
        BallAccount current = repository.findByUuid(uuid)
                .orElse(new BallAccount(uuid, playerName, 0L, 0L, null));
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new BallAccount(uuid, resolvedName, clamped, current.dailyUsed(), current.lastUsedDate()));
    }

    public synchronized boolean tryPurchase(UUID uuid, @Nullable String playerName, long priceBalls) {
        if (priceBalls <= 0) return true;
        BallAccount current = repository.findByUuid(uuid).orElse(null);
        if (current == null || current.balance() < priceBalls) {
            return false;
        }
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new BallAccount(uuid, resolvedName, current.balance() - priceBalls, current.dailyUsed(), current.lastUsedDate()));
        return true;
    }

    public synchronized WithdrawResult tryWithdrawDailyWithBalance(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) {
            return new WithdrawResult(false, getBalance(uuid));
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
    }

    public synchronized boolean tryWithdrawDaily(UUID uuid, @Nullable String playerName, long amount) {
        return tryWithdrawDailyWithBalance(uuid, playerName, amount).success();
    }

    public synchronized void refundDailyWithdraw(UUID uuid, @Nullable String playerName, long amount) {
        refundDailyWithdraw(uuid, playerName, amount, LocalDate.now());
    }

    public synchronized void refundDailyWithdraw(UUID uuid, @Nullable String playerName, long amount, @Nullable LocalDate withdrawDate) {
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
    }

    public synchronized Optional<BallAccount> findByName(String name) {
        return repository.findByName(name);
    }

    public synchronized List<BallAccount> listAll() {
        return repository.findAll();
    }
}
