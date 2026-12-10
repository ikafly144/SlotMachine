package net.sabafly.slotmachine.infrastructure.sound;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class SlotSound {
    public record Note(Sound sound, float pitch, int delayTicks, float volume) {}

    public static final SlotSound PAYOUT_TICK = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.529732f, 0, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.529732f, 1, 1f)
    ));

    public static final SlotSound BONUS_ANNOUNCE = new SlotSound(List.of(
            new Note(Sound.BLOCK_PISTON_CONTRACT, 1f, 0, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.781797f, 1, 1.2f)
    ));

    public static final SlotSound TENPAI = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_BELL, 1.587401f, 0, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BELL, 1.887749f, 2, 1f)
    ));

    public static final SlotSound CLICK_CHORD = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1f, 0, 1.2f)
    ));

    public static final SlotSound START = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.059463f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.059463f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.587401f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1.781797f, 4, 1f)
    ));

    public static final SlotSound GRAPE = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 0.707107f, 2, 1f)
    ));

    public static final SlotSound REPLAY = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.414214f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.189207f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BIT, 1.059463f, 2, 1f)
    ));

    public static final SlotSound BIG_WIN = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.793701f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.793701f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.189207f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.890899f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.189207f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.943874f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.943874f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.587401f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.887749f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.781797f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.189207f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.943874f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.890899f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.793701f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.793701f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.059463f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.189207f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.334840f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.414214f, 2, 1f)
    ));

    public static final SlotSound BIG_BGM = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.706290f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.058240f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.889870f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.058240f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.889870f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.706290f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.706290f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 6, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.706290f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.058240f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.889870f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 1.058240f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.998845f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.889870f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.792784f, 1, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.706290f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.666649f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.593917f, 3, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.529120f, 3, 1f)
    ));

    public static final SlotSound BIG_END = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.594604f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.667420f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.707107f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.594604f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.667420f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.707107f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.529732f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.529732f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.529732f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.890899f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.793701f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.667420f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.707107f, 4, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_PLING, 0.707107f, 4, 1f)
    ));

    public static final SlotSound LOSE = new SlotSound(List.of(
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f),
            new Note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.707107f, 2, 1f)
    ));

    private final List<Note> notes;
    private final int totalDurationTicks;

    public SlotSound(List<Note> notes) {
        this.notes = List.copyOf(notes);
        this.totalDurationTicks = notes.stream().mapToInt(Note::delayTicks).sum();
    }

    public int getTotalDurationTicks() {
        return totalDurationTicks;
    }

    public void playAt(Plugin plugin, Location location) {
        playAt(plugin, location, 0, null);
    }

    public void playAt(Plugin plugin, Location location, int initialDelayTicks, Runnable onComplete) {
        if (location == null || location.getWorld() == null) return;
        int cumulative = Math.max(0, initialDelayTicks);
        for (Note note : notes) {
            cumulative += note.delayTicks();
            int scheduledTick = Math.max(1, cumulative);
            Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> {
                for (Player player : location.getWorld().getPlayers()) {
                    if (player.getLocation().distanceSquared(location) <= 48.0 * 48.0) {
                        player.playSound(location, note.sound(), SoundCategory.AMBIENT, note.volume(), note.pitch());
                    }
                }
            }, scheduledTick);
        }
        if (onComplete != null) {
            Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> onComplete.run(), Math.max(1, cumulative + 1));
        }
    }
}
