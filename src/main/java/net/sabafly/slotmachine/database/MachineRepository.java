package net.sabafly.slotmachine.database;

import net.sabafly.slotmachine.slot.MachineRecord;

import java.util.List;
import java.util.UUID;

public interface MachineRepository {
    List<MachineRecord> findAll();

    void save(MachineRecord record);

    void delete(UUID id);
}
