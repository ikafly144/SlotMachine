// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BallRepository {
    record BallAccount(
            UUID playerUuid,
            @Nullable String playerName,
            long balance,
            long dailyUsed,
            @Nullable LocalDate lastUsedDate
    ) {}

    Optional<BallAccount> findByUuid(UUID uuid);

    Optional<BallAccount> findByName(String name);

    List<BallAccount> findAll();

    void upsert(BallAccount account);
}
