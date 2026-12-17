// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MedalRepository {
    record MedalAccount(
            UUID playerUuid,
            @Nullable String playerName,
            long balance,
            long dailyUsed,
            @Nullable LocalDate lastUsedDate
    ) {}

    Optional<MedalAccount> findByUuid(UUID uuid);

    Optional<MedalAccount> findByName(String name);

    List<MedalAccount> findAll();

    void upsert(MedalAccount account);
}
