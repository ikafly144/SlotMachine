// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class SlotMachineRegistry {
    public static final String DEFAULT_NAMESPACE = "slotmachine";

    private final Map<Key, SlotMachineType> types = new LinkedHashMap<>();
    private final Map<Key, Key> aliases = new LinkedHashMap<>();
    private @Nullable Key defaultTypeId;

    public synchronized void register(SlotMachineType type) {
        Objects.requireNonNull(type, "type");
        Key id = Objects.requireNonNull(type.id(), "type.id()");
        if (types.containsKey(id)) {
            throw new IllegalArgumentException("SlotMachineType already registered: " + id.asString());
        }
        types.put(id, type);
        if (defaultTypeId == null) {
            defaultTypeId = id;
        }
    }

    public synchronized void registerAlias(Key legacyId, Key targetId) {
        Objects.requireNonNull(legacyId, "legacyId");
        Objects.requireNonNull(targetId, "targetId");
        if (!types.containsKey(targetId)) {
            throw new IllegalArgumentException("Alias target not registered: " + targetId.asString());
        }
        aliases.put(legacyId, targetId);
    }

    public synchronized @Nullable SlotMachineType get(@Nullable Key id) {
        if (id == null) return null;
        Key resolved = aliases.getOrDefault(id, id);
        return types.get(resolved);
    }

    public synchronized @Nullable SlotMachineType find(@Nullable String raw) {
        Key parsed = parseKey(raw);
        return get(parsed);
    }

    public synchronized SlotMachineType getDefault() {
        if (defaultTypeId == null || !types.containsKey(defaultTypeId)) {
            throw new IllegalStateException("No SlotMachineType registered");
        }
        return types.get(defaultTypeId);
    }

    public synchronized Collection<SlotMachineType> all() {
        return Collections.unmodifiableList(types.values().stream().toList());
    }

    public synchronized Set<Key> keys() {
        return Collections.unmodifiableSet(Set.copyOf(types.keySet()));
    }

    public synchronized @Nullable SlotMachineType nextType(@Nullable Key currentId) {
        if (types.isEmpty()) return null;
        var list = types.values().stream().toList();
        if (currentId == null) {
            return list.getFirst();
        }
        Key resolved = aliases.getOrDefault(currentId, currentId);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(resolved)) {
                return list.get((i + 1) % list.size());
            }
        }
        return list.getFirst();
    }

    public static @Nullable Key parseKey(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.contains(":")) {
            normalized = DEFAULT_NAMESPACE + ":" + normalized;
        }
        if (!Key.parseable(normalized)) {
            return null;
        }
        return Key.key(normalized);
    }
}
