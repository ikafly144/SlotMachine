// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.sound;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SlotSoundTest {

    private record ScheduledTask(int tick, Runnable action) {
    }

    @Test
    void triggersOnCompleteImmediatelyWhenShouldContinueBecomesFalseMidBar() {
        List<ScheduledTask> queue = new ArrayList<>();
        List<Integer> playedTicks = new ArrayList<>();
        AtomicInteger currentTick = new AtomicInteger(0);
        AtomicInteger completeCount = new AtomicInteger(0);
        AtomicInteger completedAtTick = new AtomicInteger(-1);
        AtomicBoolean keepPlaying = new AtomicBoolean(true);

        // BIG_BGM starts at tick 6 (first chord at tick 6, next event at tick 8, ...).
        SlotSound.BIG_BGM.schedulePlayback(
                6,
                keepPlaying::get,
                () -> {
                    completeCount.incrementAndGet();
                    completedAtTick.set(currentTick.get());
                },
                (delayTicks, action) -> queue.add(new ScheduledTask(delayTicks, action)),
                note -> playedTicks.add(currentTick.get())
        );

        queue.sort(Comparator.comparingInt(ScheduledTask::tick));

        for (ScheduledTask task : queue) {
            currentTick.set(task.tick());
            if (task.tick() == 8) {
                // Simulate bonus ending right before tick 8
                keepPlaying.set(false);
            }
            if (task.tick() == 20) {
                // Simulate a new bonus starting before the old loop would have ended
                keepPlaying.set(true);
            }
            task.action().run();
        }

        // Only the initial tick-6 notes should have played; no ghost notes after tick 20
        assertFalse(playedTicks.isEmpty());
        assertTrue(playedTicks.stream().allMatch(t -> t == 6));
        // onComplete must fire immediately at tick 8 and strictly once
        assertEquals(1, completeCount.get());
        assertEquals(8, completedAtTick.get());
    }

    @Test
    void playsAllNotesAndCompletesAtEndWhenContinuouslyActive() {
        List<ScheduledTask> queue = new ArrayList<>();
        AtomicInteger currentTick = new AtomicInteger(0);
        AtomicInteger playedNotes = new AtomicInteger(0);
        AtomicInteger completeCount = new AtomicInteger(0);
        AtomicInteger completedAtTick = new AtomicInteger(-1);

        SlotSound.BIG_BGM.schedulePlayback(
                6,
                () -> true,
                () -> {
                    completeCount.incrementAndGet();
                    completedAtTick.set(currentTick.get());
                },
                (delayTicks, action) -> queue.add(new ScheduledTask(delayTicks, action)),
                note -> playedNotes.incrementAndGet()
        );

        queue.sort(Comparator.comparingInt(ScheduledTask::tick));
        for (ScheduledTask task : queue) {
            currentTick.set(task.tick());
            task.action().run();
        }

        assertEquals(SlotSound.BIG_BGM.getNotes().size(), playedNotes.get());
        assertEquals(1, completeCount.get());
        assertEquals(6 + SlotSound.BIG_BGM.getTotalDurationTicks(), completedAtTick.get());
    }

    @Test
    void notePitchMatchesMinecraftNoteBlockOctaves() {
        var pling = net.kyori.adventure.key.Key.key("block.note_block.pling");
        var bass = net.kyori.adventure.key.Key.key("block.note_block.bass");
        var flute = net.kyori.adventure.key.Key.key("block.note_block.flute");
        var bell = net.kyori.adventure.key.Key.key("block.note_block.bell");

        assertEquals(0.5f, SlotSound.notePitch(pling, "F#3"), 0.0005f);
        assertEquals(1.0f, SlotSound.notePitch(pling, "F#4"), 0.0005f);
        assertEquals(2.0f, SlotSound.notePitch(pling, "F#5"), 0.0005f);
        assertEquals(0.5f, SlotSound.notePitch(bass, "F#1"), 0.0005f);
        assertEquals(1.0f, SlotSound.notePitch(flute, "F#5"), 0.0005f);
        assertEquals(0.5f, SlotSound.notePitch(bell, "F#5"), 0.0005f);
        assertThrows(IllegalArgumentException.class, () -> SlotSound.notePitch(pling, "G5"));
        assertThrows(IllegalArgumentException.class, () -> SlotSound.notePitch(pling, "F3"));
    }

    @Test
    void illusionVariantBgmsAreFullLengthWithValidPitches() {
        List<SlotSound> bgms = List.of(
                SlotSound.BIG_BGM,
                SlotSound.CLASSIC_SPECIAL_BGM,
                SlotSound.MY_ILLUSION_BIG_BGM,
                SlotSound.MY_ILLUSION_SPECIAL_BGM,
                SlotSound.FUNKY_BIG_BGM,
                SlotSound.FUNKY_GUNKAN_BGM,
                SlotSound.FUNKY_WALTZ_BGM
        );
        for (SlotSound bgm : bgms) {
            assertTrue(bgm.getTotalDurationTicks() >= 240,
                    "Expected >= 240 ticks (12s), got " + bgm.getTotalDurationTicks());
            assertTrue(bgm.getNotes().size() >= 100,
                    "Expected rich multi-track score (>= 100 notes), got " + bgm.getNotes().size());
            for (SlotSound.Note note : bgm.getNotes()) {
                assertTrue(note.pitch() >= 0.5f && note.pitch() <= 2.0f,
                        "Out-of-range pitch: " + note.pitch());
                assertTrue(note.volume() > 0f, "Non-positive volume");
                assertTrue(note.delayTicks() >= 0, "Negative delay");
            }
        }
        for (SlotSound win : List.of(
                SlotSound.BIG_WIN,
                SlotSound.BIG_END,
                SlotSound.MY_ILLUSION_BIG_WIN,
                SlotSound.FUNKY_BIG_WIN,
                SlotSound.MY_ILLUSION_BIG_END,
                SlotSound.FUNKY_BIG_END
        )) {
            assertTrue(win.getTotalDurationTicks() >= 40);
            for (SlotSound.Note note : win.getNotes()) {
                assertTrue(note.pitch() >= 0.5f && note.pitch() <= 2.0f);
            }
        }
    }

    @Test
    void exactScoresPreserveTickZeroToTickOneSpacingAtZeroInitialDelay() {
        List<Integer> scheduledTicks = new ArrayList<>();
        AtomicInteger completedAtTick = new AtomicInteger(-1);

        SlotSound.FUNKY_DRIFT.schedulePlayback(
                0,
                () -> true,
                () -> completedAtTick.set(scheduledTicks.isEmpty() ? -1 : scheduledTicks.getLast()),
                (delayTicks, action) -> {
                    scheduledTicks.add(delayTicks);
                    action.run();
                },
                note -> {}
        );

        // FUNKY_DRIFT notes sit at relative ticks 0, 1, 2, 3, 4 -> shifted uniformly to 1, 2, 3, 4, 5
        assertTrue(scheduledTicks.size() >= 6);
        assertEquals(List.of(1, 2, 3, 4, 5), scheduledTicks.subList(0, 5));
        assertEquals(SlotSound.FUNKY_DRIFT.getTotalDurationTicks(), scheduledTicks.getLast());
    }

    @Test
    void zeroDelayExactLoopBgmsMaintainExact256TickPeriodAcrossTwoCycles() {
        for (SlotSound bgm : List.of(SlotSound.BIG_BGM, SlotSound.CLASSIC_SPECIAL_BGM)) {
            List<Integer> cycleStarts = new ArrayList<>();
            AtomicInteger clock = new AtomicInteger(0);
            AtomicInteger remainingCycles = new AtomicInteger(2);

            Runnable[] scheduleCycle = new Runnable[1];
            scheduleCycle[0] = () -> {
                if (remainingCycles.getAndDecrement() <= 0) {
                    return;
                }
                int baseClock = clock.get();
                List<ScheduledTask> tasks = new ArrayList<>();
                AtomicBoolean recordedStart = new AtomicBoolean(false);
                bgm.schedulePlayback(
                        0,
                        () -> true,
                        () -> scheduleCycle[0].run(),
                        (delayTicks, action) -> tasks.add(new ScheduledTask(baseClock + delayTicks, action)),
                        note -> {
                            if (recordedStart.compareAndSet(false, true)) {
                                cycleStarts.add(clock.get());
                            }
                        }
                );
                tasks.sort(Comparator.comparingInt(ScheduledTask::tick));
                for (ScheduledTask task : tasks) {
                    clock.set(task.tick());
                    task.action().run();
                }
            };

            scheduleCycle[0].run();

            assertEquals(2, cycleStarts.size(), "Expected 2 cycles to play");
            assertEquals(1, cycleStarts.get(0), "First cycle starts at tick 1");
            assertEquals(256, cycleStarts.get(1) - cycleStarts.get(0),
                    "Cycle-to-cycle start interval must be exactly 256 ticks");
        }
    }
}
