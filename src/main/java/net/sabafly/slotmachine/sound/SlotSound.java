package net.sabafly.slotmachine.sound;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class SlotSound {
    private static final Key NOTE_BIT = Key.key("block.note_block.bit");
    private static final Key NOTE_PLING = Key.key("block.note_block.pling");
    private static final Key NOTE_BELL = Key.key("block.note_block.bell");
    private static final Key NOTE_DIDGERIDOO = Key.key("block.note_block.didgeridoo");
    private static final Key NOTE_BASS = Key.key("block.note_block.bass");
    private static final Key NOTE_HAT = Key.key("block.note_block.hat");
    private static final Key NOTE_CHIME = Key.key("block.note_block.chime");
    private static final Key PISTON_CONTRACT = Key.key("block.piston.contract");
    private static final Key WITHER_SPAWN = Key.key("entity.wither.spawn");
    private static final Key WITHER_SHOOT = Key.key("entity.wither.shoot");
    private static final Key WITHER_DEATH = Key.key("entity.wither.death");
    private static final Key TOTEM_USE = Key.key("item.totem.use");
    private static final Key PLAYER_HURT = Key.key("entity.player.hurt");
    private static final Key BEACON_ACTIVATE = Key.key("block.beacon.activate");
    private static final Key CHEST_OPEN = Key.key("block.chest.open");
    private static final Key FIREWORK_BLAST = Key.key("entity.firework_rocket.blast");
    private static final Key PLAYER_ATTACK_CRIT = Key.key("entity.player.attack.crit");

    public record Note(Key soundKey, float pitch, int delayTicks, float volume) {}

    public static final SlotSound PAYOUT_TICK = new SlotSound(List.of(
            new Note(NOTE_BIT, 0.529732f, 0, 1f),
            new Note(NOTE_BIT, 0.529732f, 1, 1f)
    ));

    public static final SlotSound BONUS_ANNOUNCE = new SlotSound(List.of(
            new Note(PISTON_CONTRACT, 1f, 0, 1f),
            new Note(NOTE_PLING, 1.781797f, 1, 1.2f)
    ));

    public static final SlotSound TENPAI = new SlotSound(List.of(
            new Note(NOTE_BELL, 1.587401f, 0, 1f),
            new Note(NOTE_BELL, 1.887749f, 2, 1f)
    ));

    public static final SlotSound CLICK_CHORD = new SlotSound(List.of(
            new Note(NOTE_DIDGERIDOO, 1f, 0, 1.2f)
    ));

    public static final SlotSound START = new SlotSound(List.of(
            new Note(NOTE_DIDGERIDOO, 1.059463f, 4, 1f),
            new Note(NOTE_DIDGERIDOO, 1.059463f, 4, 1f),
            new Note(NOTE_DIDGERIDOO, 1.059463f, 2, 1f),
            new Note(NOTE_DIDGERIDOO, 1.414214f, 2, 1f),
            new Note(NOTE_DIDGERIDOO, 1.587401f, 4, 1f),
            new Note(NOTE_DIDGERIDOO, 1.781797f, 4, 1f)
    ));

    public static final SlotSound GRAPE = new SlotSound(List.of(
            new Note(NOTE_BIT, 1.059463f, 2, 1f),
            new Note(NOTE_BIT, 0.890899f, 2, 1f),
            new Note(NOTE_BIT, 0.707107f, 2, 1f),
            new Note(NOTE_BIT, 1.059463f, 2, 1f),
            new Note(NOTE_BIT, 0.890899f, 2, 1f),
            new Note(NOTE_BIT, 0.707107f, 2, 1f),
            new Note(NOTE_BIT, 1.059463f, 2, 1f),
            new Note(NOTE_BIT, 0.890899f, 2, 1f),
            new Note(NOTE_BIT, 0.707107f, 2, 1f),
            new Note(NOTE_BIT, 1.059463f, 2, 1f),
            new Note(NOTE_BIT, 0.890899f, 2, 1f),
            new Note(NOTE_BIT, 0.707107f, 2, 1f)
    ));

    public static final SlotSound REPLAY = new SlotSound(List.of(
            new Note(NOTE_BIT, 1.414214f, 4, 1f),
            new Note(NOTE_BIT, 1.334840f, 2, 1f),
            new Note(NOTE_BIT, 1.189207f, 2, 1f),
            new Note(NOTE_BIT, 1.059463f, 2, 1f)
    ));

    public static final SlotSound BIG_WIN = new SlotSound(List.of(
            new Note(NOTE_PLING, 0.793701f, 2, 1f),
            new Note(NOTE_PLING, 0.793701f, 4, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 1.189207f, 2, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 0.890899f, 2, 1f),
            new Note(NOTE_PLING, 0.890899f, 4, 1f),
            new Note(NOTE_PLING, 1.189207f, 2, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 0.890899f, 2, 1f),
            new Note(NOTE_PLING, 0.943874f, 2, 1f),
            new Note(NOTE_PLING, 0.943874f, 4, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 1.587401f, 2, 1f),
            new Note(NOTE_PLING, 1.887749f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 4, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.781797f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 4, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 1.189207f, 2, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 4, 1f),
            new Note(NOTE_PLING, 0.943874f, 2, 1f),
            new Note(NOTE_PLING, 0.890899f, 2, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 0.793701f, 2, 1f),
            new Note(NOTE_PLING, 0.793701f, 4, 1f),
            new Note(NOTE_PLING, 1.059463f, 2, 1f),
            new Note(NOTE_PLING, 1.189207f, 2, 1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f)
    ));

    public static final SlotSound BIG_BGM = new SlotSound(List.of(
            new Note(NOTE_PLING, 0.666649f, 1, 1f),
            new Note(NOTE_PLING, 0.666649f, 3, 1f),
            new Note(NOTE_PLING, 0.706290f, 1, 1f),
            new Note(NOTE_PLING, 0.792784f, 1, 1f),
            new Note(NOTE_PLING, 1.058240f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.889870f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.792784f, 3, 1f),
            new Note(NOTE_PLING, 1.058240f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.889870f, 1, 1f),
            new Note(NOTE_PLING, 0.792784f, 1, 1f),
            new Note(NOTE_PLING, 0.706290f, 3, 1f),
            new Note(NOTE_PLING, 0.666649f, 3, 1f),
            new Note(NOTE_PLING, 0.706290f, 3, 1f),
            new Note(NOTE_PLING, 0.792784f, 3, 1f),
            new Note(NOTE_PLING, 0.666649f, 6, 1f),
            new Note(NOTE_PLING, 0.666649f, 3, 1f),
            new Note(NOTE_PLING, 0.706290f, 1, 1f),
            new Note(NOTE_PLING, 0.792784f, 1, 1f),
            new Note(NOTE_PLING, 1.058240f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.889870f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.792784f, 3, 1f),
            new Note(NOTE_PLING, 1.058240f, 3, 1f),
            new Note(NOTE_PLING, 0.998845f, 3, 1f),
            new Note(NOTE_PLING, 0.889870f, 1, 1f),
            new Note(NOTE_PLING, 0.792784f, 1, 1f),
            new Note(NOTE_PLING, 0.706290f, 3, 1f),
            new Note(NOTE_PLING, 0.666649f, 3, 1f),
            new Note(NOTE_PLING, 0.593917f, 3, 1f),
            new Note(NOTE_PLING, 0.529120f, 3, 1f)
    ));

    public static final SlotSound BIG_END = new SlotSound(List.of(
            new Note(NOTE_PLING, 0.594604f, 2, 1f),
            new Note(NOTE_PLING, 0.667420f, 4, 1f),
            new Note(NOTE_PLING, 0.707107f, 4, 1f),
            new Note(NOTE_PLING, 0.594604f, 4, 1f),
            new Note(NOTE_PLING, 0.667420f, 4, 1f),
            new Note(NOTE_PLING, 0.707107f, 4, 1f),
            new Note(NOTE_PLING, 0.529732f, 4, 1f),
            new Note(NOTE_PLING, 0.529732f, 4, 1f),
            new Note(NOTE_PLING, 0.529732f, 2, 1f),
            new Note(NOTE_PLING, 0.707107f, 2, 1f),
            new Note(NOTE_PLING, 0.890899f, 4, 1f),
            new Note(NOTE_PLING, 0.793701f, 4, 1f),
            new Note(NOTE_PLING, 0.667420f, 4, 1f),
            new Note(NOTE_PLING, 0.707107f, 4, 1f),
            new Note(NOTE_PLING, 0.707107f, 4, 1f)
    ));

    public static final SlotSound LOSE = new SlotSound(List.of(
            new Note(NOTE_BASS, 0.707107f, 2, 1f),
            new Note(NOTE_BASS, 0.707107f, 2, 1f),
            new Note(NOTE_BASS, 0.707107f, 2, 1f),
            new Note(NOTE_BASS, 0.707107f, 2, 1f),
            new Note(NOTE_BASS, 0.707107f, 2, 1f),
            new Note(NOTE_BASS, 0.707107f, 2, 1f)
    ));

    public static final SlotSound PACHINKO_LAUNCH = new SlotSound(List.of(
            new Note(NOTE_HAT, 1.4f, 0, 0.55f)
    ));

    public static final SlotSound PACHINKO_POCKET = new SlotSound(List.of(
            new Note(NOTE_CHIME, 1.414214f, 0, 0.9f),
            new Note(NOTE_CHIME, 1.781797f, 2, 0.9f)
    ));

    public static final SlotSound PACHINKO_ATTACKER = new SlotSound(List.of(
            new Note(NOTE_BELL, 1.587401f, 0, 0.9f)
    ));

    public static final SlotSound PACHINKO_REACH = new SlotSound(List.of(
            new Note(NOTE_PLING, 1.189207f, 0, 1f),
            new Note(NOTE_PLING, 1.414214f, 2, 1f),
            new Note(NOTE_PLING, 1.781797f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_JACKPOT = new SlotSound(List.of(
            new Note(NOTE_PLING, 1.059463f, 0, 1.1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1.1f),
            new Note(NOTE_PLING, 1.587401f, 2, 1.1f),
            new Note(NOTE_PLING, 2.0f, 3, 1.2f),
            new Note(NOTE_BELL, 2.0f, 2, 1.2f)
    ));

    public static final SlotSound PACHINKO_RUSH_BGM = new SlotSound(List.of(
            new Note(NOTE_BIT, 1.059463f, 2, 0.8f),
            new Note(NOTE_BIT, 1.189207f, 2, 0.8f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.8f),
            new Note(NOTE_BIT, 1.587401f, 2, 0.8f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.8f),
            new Note(NOTE_BIT, 1.189207f, 2, 0.8f),
            new Note(NOTE_BIT, 1.334840f, 2, 0.8f),
            new Note(NOTE_BIT, 1.587401f, 2, 0.8f)
    ));


    public static final SlotSound PACHINKO_RESERVE_HOT = new SlotSound(List.of(
            new Note(NOTE_BELL, 1.414214f, 0, 1.0f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.1f),
            new Note(NOTE_PLING, 2.0f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_PSEUDO_NEXT = new SlotSound(List.of(
            new Note(NOTE_PLING, 1.189207f, 0, 1.0f),
            new Note(NOTE_PLING, 1.587401f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_FISH_SCHOOL = new SlotSound(List.of(
            new Note(NOTE_CHIME, 1.189207f, 0, 1.0f),
            new Note(NOTE_CHIME, 1.414214f, 1, 1.0f),
            new Note(NOTE_CHIME, 1.587401f, 1, 1.0f),
            new Note(NOTE_CHIME, 1.781797f, 1, 1.1f),
            new Note(NOTE_CHIME, 2.0f, 1, 1.1f)
    ));

    public static final SlotSound PACHINKO_PUSH = new SlotSound(List.of(
            new Note(PISTON_CONTRACT, 1.2f, 0, 1.0f),
            new Note(NOTE_PLING, 1.781797f, 1, 1.2f)
    ));

    public static final SlotSound PACHINKO_WITHER_SPAWN = new SlotSound(List.of(
            new Note(WITHER_SPAWN, 1.0f, 0, 0.7f)
    ));

    public static final SlotSound PACHINKO_WITHER_ATTACK = new SlotSound(List.of(
            new Note(WITHER_SHOOT, 1.0f, 0, 0.85f),
            new Note(WITHER_SHOOT, 1.15f, 4, 0.85f)
    ));

    public static final SlotSound PACHINKO_ALLY_JOIN = new SlotSound(List.of(
            new Note(NOTE_CHIME, 1.334840f, 0, 1.0f),
            new Note(NOTE_CHIME, 1.587401f, 2, 1.0f),
            new Note(NOTE_CHIME, 2.0f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_DEFEAT = new SlotSound(List.of(
            new Note(PLAYER_HURT, 0.85f, 0, 1.0f),
            new Note(NOTE_BASS, 0.529732f, 3, 1.0f)
    ));

    public static final SlotSound PACHINKO_TOTEM_REVIVE = new SlotSound(List.of(
            new Note(TOTEM_USE, 1.0f, 0, 0.9f),
            new Note(NOTE_PLING, 1.587401f, 4, 1.1f),
            new Note(NOTE_PLING, 2.0f, 3, 1.2f)
    ));

    public static final SlotSound PACHINKO_WITHER_WIN = new SlotSound(List.of(
            new Note(WITHER_DEATH, 1.0f, 0, 0.75f),
            new Note(BEACON_ACTIVATE, 1.0f, 4, 0.9f)
    ));

    public static final SlotSound PACHINKO_CHEST_OPEN = new SlotSound(List.of(
            new Note(CHEST_OPEN, 1.0f, 0, 0.9f),
            new Note(NOTE_PLING, 1.334840f, 4, 0.9f)
    ));

    public static final SlotSound PACHINKO_DAMAGE = new SlotSound(List.of(
            new Note(PLAYER_HURT, 0.95f, 0, 0.95f)
    ));

    public static final SlotSound PACHINKO_FINISHER_STRIKE = new SlotSound(List.of(
            new Note(PLAYER_ATTACK_CRIT, 1.1f, 0, 1.0f),
            new Note(FIREWORK_BLAST, 1.0f, 3, 0.95f)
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
            Sound adventureSound = Sound.sound(note.soundKey(), Sound.Source.AMBIENT, note.volume(), note.pitch());
            Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> {
                for (Player player : location.getWorld().getPlayers()) {
                    if (player.getLocation().distanceSquared(location) <= 48.0 * 48.0) {
                        player.playSound(adventureSound, location.getX(), location.getY(), location.getZ());
                    }
                }
            }, scheduledTick);
        }
        if (onComplete != null) {
            Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> onComplete.run(), Math.max(1, cumulative + 1));
        }
    }
}
