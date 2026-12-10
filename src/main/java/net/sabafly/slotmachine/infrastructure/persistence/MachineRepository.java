package net.sabafly.slotmachine.infrastructure.persistence;

import net.sabafly.slotmachine.domain.machine.MachineRecord;

import java.util.List;
import java.util.UUID;

public interface MachineRepository {
    List<MachineRecord> findAll();

    void save(MachineRecord record);

    void delete(UUID id);
}
