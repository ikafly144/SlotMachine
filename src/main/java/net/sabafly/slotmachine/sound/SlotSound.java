package net.sabafly.slotmachine.sound;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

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
    private static final Key NOTE_SNARE = Key.key("block.note_block.snare");
    private static final Key WITHER_SPAWN = Key.key("entity.wither.spawn");
    private static final Key WITHER_AMBIENT = Key.key("entity.wither.ambient");
    private static final Key WITHER_HURT = Key.key("entity.wither.hurt");
    private static final Key WITHER_SHOOT = Key.key("entity.wither.shoot");
    private static final Key WITHER_DEATH = Key.key("entity.wither.death");
    private static final Key BEACON_POWER_DOWN = Key.key("block.beacon.deactivate");
    private static final Key TOTEM_USE = Key.key("item.totem.use");
    private static final Key PLAYER_HURT = Key.key("entity.player.hurt");
    private static final Key BEACON_ACTIVATE = Key.key("block.beacon.activate");
    private static final Key CHEST_OPEN = Key.key("block.chest.open");
    private static final Key FIREWORK_BLAST = Key.key("entity.firework_rocket.blast");
    private static final Key PLAYER_ATTACK_CRIT = Key.key("entity.player.attack.crit");
    private static final Key WITHER_SKELETON_HURT = Key.key("entity.wither_skeleton.hurt");
    private static final Key WITHER_SKELETON_DEATH = Key.key("entity.wither_skeleton.death");
    private static final Key LIGHTNING_THUNDER = Key.key("entity.lightning_bolt.thunder");
    private static final Key IRON_DOOR_OPEN = Key.key("block.iron_door.open");
    private static final Key NOTE_FLUTE = Key.key("block.note_block.flute");
    private static final Key NOTE_XYLOPHONE = Key.key("block.note_block.iron_xylophone");
    private static final Key NOTE_BASEDRUM = Key.key("block.note_block.basedrum");
    private static final Key AMETHYST_CHIME = Key.key("block.amethyst_block.chime");
    private static final Key ARROW_SHOOT = Key.key("entity.arrow.shoot");
    private static final Key PORTAL_AMBIENT = Key.key("block.portal.trigger");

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
            // Bar 1: La-la-la-la-va! (C5 C5 C5 Eb5 C5)
            new Note(NOTE_BASS, 0.707107f, 2, 0.75f), new Note(NOTE_BIT, 1.414214f, 0, 0.85f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.85f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.681793f, 2, 0.90f),
            new Note(NOTE_BASS, 0.707107f, 2, 0.75f), new Note(NOTE_BIT, 1.414214f, 0, 0.90f),
            new Note(NOTE_HAT, 1.2f, 2, 0.45f),
            // Bar 2: Ch-ch-ch-chi-cken! (Bb4 Bb4 Bb4 C5 Bb4)
            new Note(NOTE_BASS, 0.629961f, 2, 0.75f), new Note(NOTE_BIT, 1.259921f, 0, 0.85f),
            new Note(NOTE_BIT, 1.259921f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            new Note(NOTE_BIT, 1.259921f, 2, 0.85f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.90f),
            new Note(NOTE_BASS, 0.629961f, 2, 0.75f), new Note(NOTE_BIT, 1.259921f, 0, 0.90f),
            new Note(NOTE_HAT, 1.2f, 2, 0.45f),
            // Bar 3: Steve's Lava Chicken, yeah it's (Ab4 Ab4 G4 Ab4 Bb4 C5)
            new Note(NOTE_BASS, 0.561231f, 2, 0.75f), new Note(NOTE_BIT, 1.122462f, 0, 0.85f),
            new Note(NOTE_BIT, 1.122462f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            new Note(NOTE_BIT, 1.059463f, 2, 0.85f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.122462f, 2, 0.85f),
            new Note(NOTE_BIT, 1.259921f, 2, 0.90f), new Note(NOTE_BASS, 0.561231f, 0, 0.75f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.90f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            // Bar 4: tasty as hell! (G4 F4 Eb4 G4)
            new Note(NOTE_BASS, 0.529732f, 2, 0.75f), new Note(NOTE_BIT, 1.059463f, 0, 0.90f),
            new Note(NOTE_BIT, 0.943874f, 2, 0.85f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 0.840896f, 2, 0.85f),
            new Note(NOTE_BIT, 1.059463f, 2, 0.95f), new Note(NOTE_PLING, 1.059463f, 0, 0.65f),
            new Note(NOTE_SNARE, 1.15f, 4, 0.55f),
            // Bar 5: Ooh, mamacita, now you're (C5 C5 Eb5 F5 Eb5 C5)
            new Note(NOTE_BASS, 0.707107f, 2, 0.75f), new Note(NOTE_BIT, 1.414214f, 0, 0.90f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            new Note(NOTE_BIT, 1.681793f, 2, 0.90f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.887749f, 2, 0.95f),
            new Note(NOTE_BIT, 1.681793f, 2, 0.90f), new Note(NOTE_BASS, 0.707107f, 0, 0.75f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            // Bar 6: ringing the bell! (Bb4 C5 Bb4 G4)
            new Note(NOTE_BASS, 0.629961f, 2, 0.75f), new Note(NOTE_BIT, 1.259921f, 0, 0.90f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.90f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.259921f, 2, 0.85f),
            new Note(NOTE_BIT, 1.059463f, 2, 0.90f), new Note(NOTE_BELL, 1.414214f, 0, 0.75f),
            new Note(NOTE_HAT, 1.2f, 4, 0.45f),
            // Bar 7-8: Crispy and juicy... super spicy! (Ab4 Bb4 C5 Eb5 D5 C5)
            new Note(NOTE_BASS, 0.561231f, 2, 0.75f), new Note(NOTE_BIT, 1.122462f, 0, 0.85f),
            new Note(NOTE_BIT, 1.259921f, 2, 0.85f), new Note(NOTE_HAT, 1.2f, 0, 0.45f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.90f), new Note(NOTE_SNARE, 1.0f, 0, 0.55f),
            new Note(NOTE_BIT, 1.681793f, 2, 0.95f),
            new Note(NOTE_BASS, 0.529732f, 2, 0.75f), new Note(NOTE_BIT, 1.587401f, 0, 0.95f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.95f), new Note(NOTE_PLING, 1.414214f, 0, 0.75f),
            new Note(NOTE_SNARE, 1.1f, 2, 0.55f)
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
            new Note(WITHER_HURT, 1.0f, 2, 0.95f),
            new Note(FIREWORK_BLAST, 1.0f, 3, 0.95f)
    ));

    public static final SlotSound PACHINKO_WITHER_ROAR = new SlotSound(List.of(
            new Note(WITHER_AMBIENT, 0.9f, 0, 0.95f)
    ));

    public static final SlotSound PACHINKO_WITHER_HURT = new SlotSound(List.of(
            new Note(WITHER_HURT, 1.0f, 0, 0.9f)
    ));

    public static final SlotSound PACHINKO_LEFT_WARN = new SlotSound(List.of(
            new Note(NOTE_BIT, 1.781797f, 0, 0.95f),
            new Note(NOTE_BIT, 1.334840f, 3, 0.95f)
    ));

    public static final SlotSound PACHINKO_CUT_IN = new SlotSound(List.of(
            new Note(PISTON_CONTRACT, 1.4f, 0, 1.0f),
            new Note(WITHER_AMBIENT, 1.2f, 1, 0.85f),
            new Note(NOTE_CHIME, 1.781797f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_BLACKOUT = new SlotSound(List.of(
            new Note(BEACON_POWER_DOWN, 0.7f, 0, 1.0f)
    ));

    public static final SlotSound PACHINKO_WSKEL_HURT = new SlotSound(List.of(
            new Note(PLAYER_ATTACK_CRIT, 1.15f, 0, 0.95f),
            new Note(WITHER_SKELETON_HURT, 1.0f, 1, 0.95f)
    ));

    public static final SlotSound PACHINKO_WSKEL_DEATH = new SlotSound(List.of(
            new Note(WITHER_SKELETON_DEATH, 1.0f, 0, 0.95f),
            new Note(NOTE_CHIME, 1.587401f, 3, 1.0f),
            new Note(NOTE_CHIME, 2.0f, 2, 1.1f)
    ));

    public static final SlotSound PACHINKO_REACH_ANNOUNCE = new SlotSound(List.of(
            new Note(NOTE_BELL, 1.414214f, 0, 1.0f),
            new Note(NOTE_PLING, 1.781797f, 2, 1.1f),
            new Note(NOTE_BELL, 2.0f, 3, 1.15f)
    ));

    public static final SlotSound PACHINKO_ROUND_PROMOTE = new SlotSound(List.of(
            new Note(BEACON_POWER_DOWN, 0.85f, 0, 0.95f),
            new Note(FIREWORK_BLAST, 1.0f, 12, 1.0f),
            new Note(NOTE_PLING, 1.334840f, 2, 1.1f),
            new Note(NOTE_PLING, 1.587401f, 2, 1.1f),
            new Note(NOTE_PLING, 2.0f, 2, 1.2f),
            new Note(BEACON_ACTIVATE, 1.1f, 2, 1.0f)
    ));

    public static final SlotSound PACHINKO_RUSH_END_RUNOUT = new SlotSound(List.of(
            new Note(NOTE_BASS, 0.793701f, 0, 0.95f),
            new Note(NOTE_BASS, 0.707107f, 5, 0.90f),
            new Note(NOTE_BASS, 0.594604f, 6, 0.85f),
            new Note(BEACON_POWER_DOWN, 0.75f, 4, 0.75f)
    ));

    public static final SlotSound PACHINKO_RUSH_END_CLEAR = new SlotSound(List.of(
            new Note(NOTE_PLING, 1.059463f, 0, 0.95f),
            new Note(NOTE_PLING, 1.334840f, 3, 0.95f),
            new Note(NOTE_PLING, 1.587401f, 3, 1.0f),
            new Note(NOTE_CHIME, 2.0f, 4, 1.0f)
    ));

    public static final SlotSound PACHINKO_ST_HEARTBEAT = new SlotSound(List.of(
            new Note(Key.key("minecraft:entity.warden.heartbeat"), 1.0f, 0, 0.95f),
            new Note(Key.key("minecraft:entity.warden.heartbeat"), 1.15f, 6, 0.80f)
    ));

    // --- Million God (Kamigami no Kiseki) Dedicated Vanilla SE & BGM ---

    /** Heavy resonant GOD lever-on sound (replaces shared Juggler START). */
    public static final SlotSound GOD_LEVER = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.707107f, 0, 0.9f),
            new Note(NOTE_BASS, 0.707107f, 0, 0.85f),
            new Note(NOTE_XYLOPHONE, 1.059463f, 1, 0.75f),
            new Note(NOTE_XYLOPHONE, 1.334840f, 1, 0.75f),
            new Note(NOTE_CHIME, 1.587401f, 1, 0.7f)
    ));

    /** Iconic GOD delayed start sound (遅れ): brief silence then sharp high chime. */
    public static final SlotSound GOD_LEVER_DELAYED = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.594604f, 7, 0.95f),
            new Note(NOTE_CHIME, 1.781797f, 0, 1.0f),
            new Note(NOTE_BELL, 1.414214f, 2, 0.9f)
    ));

    /** Rising 3-step GOD reel stop SEs (1st -> 2nd -> 3rd). */
    public static final SlotSound GOD_STOP_1 = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.890899f, 0, 0.55f),
            new Note(NOTE_XYLOPHONE, 1.059463f, 0, 0.9f)
    ));

    public static final SlotSound GOD_STOP_2 = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 1.0f, 0, 0.55f),
            new Note(NOTE_XYLOPHONE, 1.189207f, 0, 0.95f)
    ));

    public static final SlotSound GOD_STOP_3 = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 1.122462f, 0, 0.6f),
            new Note(NOTE_XYLOPHONE, 1.414214f, 0, 1.0f)
    ));

    /** Crisp AT payout tick for 7-coin/G Million God feel. */
    public static final SlotSound GOD_PAYOUT_TICK = new SlotSound(List.of(
            new Note(NOTE_XYLOPHONE, 1.587401f, 0, 0.7f),
            new Note(NOTE_CHIME, 1.781797f, 1, 0.65f)
    ));

    /** Right-1st Gaia Navi chime (ガイアナビ). */
    public static final SlotSound GOD_GAIA_NAVI = new SlotSound(List.of(
            new Note(AMETHYST_CHIME, 1.4f, 0, 1.1f),
            new Note(NOTE_CHIME, 1.414214f, 0, 0.95f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.0f)
    ));

    /** Artemis Arrow effect SE (アルテミスの矢). */
    public static final SlotSound GOD_ARROW = new SlotSound(List.of(
            new Note(ARROW_SHOOT, 1.4f, 0, 0.9f),
            new Note(NOTE_FLUTE, 1.587401f, 1, 0.9f),
            new Note(NOTE_CHIME, 1.887749f, 2, 1.0f)
    ));

    /** Black Hole effect SE (ブラックホール). */
    public static final SlotSound GOD_BLACKHOLE = new SlotSound(List.of(
            new Note(PORTAL_AMBIENT, 0.7f, 0, 0.7f),
            new Note(NOTE_BASS, 0.793701f, 1, 0.9f),
            new Note(NOTE_BASS, 0.667420f, 3, 0.95f),
            new Note(NOTE_BASS, 0.561231f, 3, 1.0f)
    ));

    /** Gaia stage Aurora shimmer SE (オーロラ). */
    public static final SlotSound GOD_AURORA = new SlotSound(List.of(
            new Note(AMETHYST_CHIME, 1.2f, 0, 1.0f),
            new Note(NOTE_CHIME, 1.189207f, 1, 0.9f),
            new Note(NOTE_CHIME, 1.414214f, 2, 0.95f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.0f)
    ));

    /** 0-0-0 alignment -> Z-ZONE entry fanfare. */
    public static final SlotSound GOD_ZERO_ALIGN = new SlotSound(List.of(
            new Note(BEACON_ACTIVATE, 1.3f, 0, 1.0f),
            new Note(NOTE_BIT, 1.059463f, 0, 1.0f),
            new Note(NOTE_BIT, 1.334840f, 2, 1.0f),
            new Note(NOTE_BIT, 1.587401f, 2, 1.05f),
            new Note(NOTE_BELL, 2.0f, 2, 1.2f),
            new Note(NOTE_CHIME, 2.0f, 0, 1.1f)
    ));

    /** Z-GAME breakthrough fanfare. */
    public static final SlotSound GOD_ZGAME_START = new SlotSound(List.of(
            new Note(LIGHTNING_THUNDER, 1.2f, 0, 0.85f),
            new Note(NOTE_BIT, 1.189207f, 1, 1.1f),
            new Note(NOTE_BIT, 1.414214f, 2, 1.1f),
            new Note(NOTE_BIT, 1.781797f, 2, 1.15f),
            new Note(NOTE_BELL, 2.0f, 2, 1.25f),
            new Note(FIREWORK_BLAST, 1.2f, 1, 0.9f)
    ));

    /** Z-GAME consecutive Yellow 7 stock-up burst. */
    public static final SlotSound GOD_ZGAME_STOCK = new SlotSound(List.of(
            new Note(NOTE_BIT, 1.414214f, 0, 1.05f),
            new Note(NOTE_CHIME, 1.781797f, 1, 1.1f),
            new Note(NOTE_BELL, 2.0f, 2, 1.2f)
    ));

    /** Planetary SGG stage upgrade chime. */
    public static final SlotSound GOD_SGG_STAGE_UP = new SlotSound(List.of(
            new Note(AMETHYST_CHIME, 1.5f, 0, 1.1f),
            new Note(NOTE_BELL, 1.334840f, 1, 1.0f),
            new Note(NOTE_BELL, 1.587401f, 2, 1.05f),
            new Note(NOTE_BELL, 2.0f, 2, 1.2f)
    ));

    public static final SlotSound GOD_FREEZE_BLACKOUT = new SlotSound(List.of(
            new Note(BEACON_POWER_DOWN, 0.5f, 0, 1.2f),
            new Note(NOTE_BASS, 0.529732f, 2, 1.0f)
    ));

    public static final SlotSound GOD_THUNDER = new SlotSound(List.of(
            new Note(LIGHTNING_THUNDER, 1.0f, 0, 1.0f),
            new Note(NOTE_BELL, 1.414214f, 2, 1.1f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.1f)
    ));

    public static final SlotSound GOD_DOOR = new SlotSound(List.of(
            new Note(IRON_DOOR_OPEN, 0.65f, 0, 1.1f),
            new Note(NOTE_BASEDRUM, 0.594604f, 1, 1.0f),
            new Note(NOTE_BASS, 0.594604f, 0, 1.0f)
    ));

    public static final SlotSound GOD_FANFARE = new SlotSound(List.of(
            new Note(LIGHTNING_THUNDER, 0.85f, 0, 1.15f),
            new Note(TOTEM_USE, 1.0f, 0, 0.95f),
            new Note(NOTE_BASS, 0.529732f, 2, 1.0f), new Note(NOTE_BELL, 1.059463f, 0, 1.2f),
            new Note(NOTE_BELL, 1.334840f, 3, 1.2f),
            new Note(NOTE_BELL, 1.587401f, 3, 1.2f),
            new Note(NOTE_BASS, 0.707107f, 4, 1.0f), new Note(NOTE_BELL, 2.0f, 0, 1.3f),
            new Note(NOTE_CHIME, 2.0f, 0, 1.2f),
            new Note(FIREWORK_BLAST, 1.1f, 2, 1.0f)
    ));

    public static final SlotSound GOD_GG_START = new SlotSound(List.of(
            new Note(BEACON_ACTIVATE, 1.1f, 0, 1.0f),
            new Note(NOTE_BASS, 0.707107f, 1, 0.9f), new Note(NOTE_PLING, 1.059463f, 0, 1.1f),
            new Note(NOTE_PLING, 1.334840f, 2, 1.1f),
            new Note(NOTE_PLING, 1.587401f, 2, 1.15f),
            new Note(NOTE_BELL, 2.0f, 3, 1.25f)
    ));

    public static final SlotSound GOD_RED7_SGG = new SlotSound(List.of(
            new Note(WITHER_SPAWN, 1.35f, 0, 0.65f),
            new Note(NOTE_PLING, 1.414214f, 2, 1.2f),
            new Note(NOTE_PLING, 1.681793f, 2, 1.2f),
            new Note(NOTE_BELL, 2.0f, 3, 1.3f),
            new Note(AMETHYST_CHIME, 1.4f, 1, 1.1f)
    ));

    public static final SlotSound GOD_STOCK_UP = new SlotSound(List.of(
            new Note(NOTE_CHIME, 1.414214f, 0, 1.1f),
            new Note(NOTE_CHIME, 1.781797f, 2, 1.1f),
            new Note(NOTE_BELL, 2.0f, 2, 1.2f)
    ));

    public static final SlotSound GOD_NAVI = new SlotSound(List.of(
            new Note(NOTE_XYLOPHONE, 1.781797f, 0, 0.9f)
    ));

    public static final SlotSound GOD_PENALTY = new SlotSound(List.of(
            new Note(NOTE_DIDGERIDOO, 0.529732f, 0, 1.1f),
            new Note(NOTE_DIDGERIDOO, 0.5f, 3, 1.1f)
    ));

    /** Standard GG heroic polyphonic loop (Olympus / Poseidon). */
    public static final SlotSound GOD_GG_BGM = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.7f, 3, 0.8f), new Note(NOTE_BASS, 0.707107f, 0, 0.8f), new Note(NOTE_PLING, 1.059463f, 0, 0.9f),
            new Note(NOTE_PLING, 1.334840f, 3, 0.9f), new Note(NOTE_HAT, 1.2f, 0, 0.4f),
            new Note(NOTE_SNARE, 1.0f, 3, 0.55f), new Note(NOTE_PLING, 1.587401f, 0, 0.95f),
            new Note(NOTE_PLING, 1.414214f, 3, 0.9f), new Note(NOTE_HAT, 1.2f, 0, 0.4f),
            new Note(NOTE_BASEDRUM, 0.7f, 3, 0.8f), new Note(NOTE_BASS, 0.793701f, 0, 0.8f), new Note(NOTE_PLING, 1.587401f, 0, 0.95f),
            new Note(NOTE_PLING, 1.781797f, 3, 1.0f), new Note(NOTE_HAT, 1.2f, 0, 0.4f),
            new Note(NOTE_SNARE, 1.0f, 3, 0.55f), new Note(NOTE_PLING, 1.587401f, 0, 0.95f),
            new Note(NOTE_PLING, 1.334840f, 3, 0.9f), new Note(NOTE_HAT, 1.2f, 0, 0.4f)
    ));

    /** Dedicated solemn cathedral-style BGM for GOD Stage (50G PGG). */
    public static final SlotSound GOD_STAGE_BGM = new SlotSound(List.of(
            new Note(NOTE_BASS, 0.529732f, 4, 0.85f), new Note(NOTE_BELL, 1.059463f, 0, 0.95f), new Note(NOTE_CHIME, 1.587401f, 0, 0.85f),
            new Note(NOTE_BELL, 1.189207f, 4, 0.95f),
            new Note(NOTE_BASS, 0.594604f, 4, 0.85f), new Note(NOTE_BELL, 1.334840f, 0, 1.0f), new Note(NOTE_CHIME, 1.781797f, 0, 0.9f),
            new Note(NOTE_BELL, 1.587401f, 4, 1.0f),
            new Note(NOTE_BASS, 0.667420f, 4, 0.85f), new Note(NOTE_BELL, 1.781797f, 0, 1.05f),
            new Note(NOTE_BELL, 1.587401f, 4, 1.0f),
            new Note(NOTE_BASS, 0.529732f, 4, 0.85f), new Note(NOTE_BELL, 1.334840f, 0, 0.95f), new Note(NOTE_CHIME, 2.0f, 0, 0.9f)
    ));

    /** Driving high-tempo Zeus Stage / Zeus Mode BGM. */
    public static final SlotSound GOD_ZEUS_BGM = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.8f, 2, 0.85f), new Note(NOTE_BASS, 0.793701f, 0, 0.8f), new Note(NOTE_BIT, 1.587401f, 0, 0.95f),
            new Note(NOTE_BIT, 1.781797f, 2, 0.95f), new Note(NOTE_HAT, 1.3f, 0, 0.45f),
            new Note(NOTE_SNARE, 1.1f, 2, 0.6f), new Note(NOTE_BELL, 2.0f, 0, 1.0f),
            new Note(NOTE_BIT, 1.781797f, 2, 0.95f),
            new Note(NOTE_BASEDRUM, 0.8f, 2, 0.85f), new Note(NOTE_BASS, 0.890899f, 0, 0.8f), new Note(NOTE_BIT, 1.587401f, 0, 0.95f),
            new Note(NOTE_BIT, 1.414214f, 2, 0.9f), new Note(NOTE_HAT, 1.3f, 0, 0.45f),
            new Note(NOTE_SNARE, 1.1f, 2, 0.6f), new Note(NOTE_BELL, 1.781797f, 0, 1.0f),
            new Note(NOTE_BIT, 1.587401f, 2, 0.95f)
    ));

    /** Harmonized Amazing Grace BGM (high stock hint). */
    public static final SlotSound GOD_AMAZING_BGM = new SlotSound(List.of(
            new Note(NOTE_BASS, 0.529732f, 4, 0.75f), new Note(NOTE_CHIME, 0.793701f, 0, 0.95f),
            new Note(NOTE_CHIME, 1.059463f, 6, 1.0f), new Note(NOTE_BELL, 1.587401f, 0, 0.7f),
            new Note(NOTE_CHIME, 1.334840f, 3, 0.95f),
            new Note(NOTE_CHIME, 1.059463f, 3, 0.95f),
            new Note(NOTE_BASS, 0.594604f, 6, 0.75f), new Note(NOTE_CHIME, 1.334840f, 0, 1.0f),
            new Note(NOTE_CHIME, 1.189207f, 4, 0.95f),
            new Note(NOTE_BASS, 0.529732f, 6, 0.75f), new Note(NOTE_CHIME, 1.059463f, 0, 1.0f),
            new Note(NOTE_CHIME, 0.890899f, 4, 0.95f),
            new Note(NOTE_BASS, 0.594604f, 6, 0.75f), new Note(NOTE_CHIME, 0.793701f, 0, 1.0f)
    ));

    /** Cosmic planetary SGG BGM (Moon / Mars / Saturn / Pluto / Jupiter). */
    public static final SlotSound GOD_SGG_BGM = new SlotSound(List.of(
            new Note(NOTE_BASS, 0.667420f, 3, 0.75f), new Note(NOTE_CHIME, 1.334840f, 0, 0.9f), new Note(NOTE_FLUTE, 1.059463f, 0, 0.8f),
            new Note(NOTE_BELL, 1.587401f, 3, 0.95f),
            new Note(NOTE_CHIME, 1.781797f, 3, 0.95f), new Note(NOTE_HAT, 1.4f, 0, 0.4f),
            new Note(NOTE_BELL, 2.0f, 3, 1.0f),
            new Note(NOTE_BASS, 0.793701f, 3, 0.75f), new Note(NOTE_CHIME, 1.781797f, 0, 0.95f),
            new Note(NOTE_BELL, 1.587401f, 3, 0.95f), new Note(NOTE_HAT, 1.4f, 0, 0.4f),
            new Note(NOTE_FLUTE, 1.334840f, 3, 0.85f)
    ));

    /** Tense high-tempo Z-ZONE / Z-GAME BGM. */
    public static final SlotSound GOD_Z_BGM = new SlotSound(List.of(
            new Note(NOTE_BASEDRUM, 0.9f, 2, 0.85f), new Note(NOTE_BIT, 1.189207f, 0, 0.95f),
            new Note(NOTE_HAT, 1.4f, 2, 0.5f), new Note(NOTE_BIT, 1.414214f, 0, 0.95f),
            new Note(NOTE_SNARE, 1.2f, 2, 0.65f), new Note(NOTE_BIT, 1.587401f, 0, 1.0f),
            new Note(NOTE_HAT, 1.4f, 2, 0.5f), new Note(NOTE_BIT, 1.414214f, 0, 0.95f),
            new Note(NOTE_BASEDRUM, 0.9f, 2, 0.85f), new Note(NOTE_BIT, 1.334840f, 0, 0.95f),
            new Note(NOTE_SNARE, 1.2f, 2, 0.65f), new Note(NOTE_BELL, 1.781797f, 0, 1.0f)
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
        playAt(plugin, location, initialDelayTicks, null, onComplete);
    }

    @FunctionalInterface
    interface DelayedTaskScheduler {
        void schedule(int delayTicks, Runnable action);
    }

    public void playAt(
            Plugin plugin,
            Location location,
            int initialDelayTicks,
            @Nullable BooleanSupplier shouldContinue,
            @Nullable Runnable onComplete
    ) {
        if (location == null || location.getWorld() == null) return;
        schedulePlayback(
                initialDelayTicks,
                shouldContinue,
                onComplete,
                (delayTicks, action) -> Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> action.run(), delayTicks),
                note -> {
                    Sound adventureSound = Sound.sound(note.soundKey(), Sound.Source.AMBIENT, note.volume(), note.pitch());
                    for (Player player : location.getWorld().getPlayers()) {
                        if (player.getLocation().distanceSquared(location) <= 48.0 * 48.0) {
                            player.playSound(adventureSound, location.getX(), location.getY(), location.getZ());
                        }
                    }
                }
        );
    }

    void schedulePlayback(
            int initialDelayTicks,
            @Nullable BooleanSupplier shouldContinue,
            @Nullable Runnable onComplete,
            DelayedTaskScheduler scheduler,
            Consumer<Note> notePlayer
    ) {
        AtomicBoolean finished = new AtomicBoolean(false);
        Runnable finishOnce = () -> {
            if (finished.compareAndSet(false, true) && onComplete != null) {
                onComplete.run();
            }
        };

        int cumulative = Math.max(0, initialDelayTicks);
        for (Note note : notes) {
            cumulative += note.delayTicks();
            int scheduledTick = Math.max(1, cumulative);
            scheduler.schedule(scheduledTick, () -> {
                if (finished.get()) {
                    return;
                }
                if (shouldContinue != null && !shouldContinue.getAsBoolean()) {
                    finishOnce.run();
                    return;
                }
                notePlayer.accept(note);
            });
        }
        if (onComplete != null) {
            scheduler.schedule(Math.max(1, cumulative + 1), finishOnce);
        }
    }
}
