package net.sabafly.slotmachine.application;

import net.sabafly.slotmachine.infrastructure.config.PluginConfig;
import net.sabafly.slotmachine.infrastructure.persistence.MedalRepository;
import net.sabafly.slotmachine.infrastructure.persistence.MedalRepository.MedalAccount;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class MedalService {
    private final MedalRepository repository;
    private final PluginConfig config;

    public MedalService(MedalRepository repository, PluginConfig config) {
        this.repository = repository;
        this.config = config;
    }

    public synchronized long getBalance(UUID uuid) {
        return repository.findByUuid(uuid).map(MedalAccount::balance).orElse(0L);
    }

    public synchronized long addMedal(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) return getBalance(uuid);
        MedalAccount current = repository.findByUuid(uuid)
                .orElse(new MedalAccount(uuid, playerName, 0L, 0L, null));
        long nextBalance = current.balance() + amount;
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new MedalAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
        return nextBalance;
    }

    public synchronized long removeMedal(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) return getBalance(uuid);
        MedalAccount current = repository.findByUuid(uuid)
                .orElse(new MedalAccount(uuid, playerName, 0L, 0L, null));
        long nextBalance = Math.max(0L, current.balance() - amount);
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new MedalAccount(uuid, resolvedName, nextBalance, current.dailyUsed(), current.lastUsedDate()));
        return nextBalance;
    }

    public synchronized void setMedal(UUID uuid, @Nullable String playerName, long amount) {
        long clamped = Math.max(0L, amount);
        MedalAccount current = repository.findByUuid(uuid)
                .orElse(new MedalAccount(uuid, playerName, 0L, 0L, null));
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new MedalAccount(uuid, resolvedName, clamped, current.dailyUsed(), current.lastUsedDate()));
    }

    public synchronized boolean tryPurchase(UUID uuid, @Nullable String playerName, long price) {
        if (price <= 0) return true;
        MedalAccount current = repository.findByUuid(uuid).orElse(null);
        if (current == null || current.balance() < price) {
            return false;
        }
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new MedalAccount(uuid, resolvedName, current.balance() - price, current.dailyUsed(), current.lastUsedDate()));
        return true;
    }

    public synchronized boolean tryWithdrawDaily(UUID uuid, @Nullable String playerName, long amount) {
        if (amount <= 0) return false;
        LocalDate today = LocalDate.now();
        MedalAccount current = repository.findByUuid(uuid).orElse(null);
        if (current == null || current.balance() < amount) {
            return false;
        }
        long usedToday = today.equals(current.lastUsedDate()) ? current.dailyUsed() : 0L;
        if (usedToday + amount > config.lend.savedMedalMaxUsePerDay) {
            return false;
        }
        String resolvedName = playerName != null ? playerName : current.playerName();
        repository.upsert(new MedalAccount(
                uuid,
                resolvedName,
                current.balance() - amount,
                usedToday + amount,
                today
        ));
        return true;
    }

    public synchronized Optional<MedalAccount> findByName(String name) {
        return repository.findByName(name);
    }

    public synchronized List<MedalAccount> listAll() {
        return repository.findAll();
    }
}
