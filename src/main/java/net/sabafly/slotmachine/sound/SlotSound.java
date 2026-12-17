// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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

import java.util.ArrayList;
import java.util.Comparator;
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
    private static final Key NOTE_HARP = Key.key("block.note_block.harp");
    private static final Key NOTE_BASEDRUM = Key.key("block.note_block.basedrum");
    private static final Key NOTE_FLUTE = Key.key("block.note_block.flute");
    private static final Key NOTE_GUITAR = Key.key("block.note_block.guitar");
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
    private static final Key NOTE_XYLOPHONE = Key.key("block.note_block.iron_xylophone");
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

    // === Classic Illusion Bonus Fanfare, BGM & Ending (Public-Domain Classical Arrangements) ===
    public static final SlotSound BIG_WIN = buildClassicWilliamTellFanfare();
    public static final SlotSound BIG_BGM = buildClassicCanCanBgm();
    public static final SlotSound CLASSIC_SPECIAL_BGM = buildClassicTurkishMarchBgm();
    public static final SlotSound BIG_END = buildClassicOdeToJoyEnd();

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
    // === P MINING RUSH Dedicated SE & BGM ===
    private static final Key STONE_HIT = Key.key("block.stone.hit");
    private static final Key STONE_BREAK = Key.key("block.stone.break");
    private static final Key PORTAL_TRIGGER = Key.key("block.portal.trigger");
    private static final Key TNT_PRIMED = Key.key("entity.tnt.primed");
    private static final Key GENERIC_EXPLODE = Key.key("entity.generic.explode");
    private static final Key XP_PICKUP = Key.key("entity.experience_orb.pickup");
    private static final Key ANVIL_LAND = Key.key("block.anvil.land");

    public static final SlotSound MINING_SAKIBARE = new SlotSound(List.of(
            new Note(ANVIL_LAND, 0.72f, 0, 1.25f),
            new Note(NOTE_BELL, 1.781797f, 1, 1.35f),
            new Note(AMETHYST_CHIME, 1.50f, 2, 1.35f),
            new Note(NOTE_BELL, 2.0f, 3, 1.45f)
    ));

    public static final SlotSound MINING_DIG_HIT = new SlotSound(List.of(
            new Note(STONE_HIT, 1.05f, 0, 0.75f)
    ));

    public static final SlotSound MINING_BLOCK_BREAK = new SlotSound(List.of(
            new Note(STONE_BREAK, 1.0f, 0, 0.9f),
            new Note(XP_PICKUP, 1.2f, 1, 0.7f)
    ));

    public static final SlotSound MINING_PSEUDO_NEXT = new SlotSound(List.of(
            new Note(STONE_BREAK, 0.9f, 0, 1.0f),
            new Note(NOTE_PLING, 1.189207f, 1, 1.1f),
            new Note(NOTE_PLING, 1.498307f, 2, 1.15f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.2f)
    ));

    public static final SlotSound MINING_BIOME_CHANGE = new SlotSound(List.of(
            new Note(AMETHYST_CHIME, 1.0f, 0, 1.1f),
            new Note(NOTE_CHIME, 1.414214f, 2, 1.0f),
            new Note(AMETHYST_CHIME, 1.35f, 3, 1.1f)
    ));

    public static final SlotSound MINING_PICKAXE_DROP = new SlotSound(List.of(
            new Note(ANVIL_LAND, 1.15f, 0, 0.85f),
            new Note(NOTE_BELL, 1.498307f, 1, 1.2f),
            new Note(NOTE_BELL, 2.0f, 2, 1.3f),
            new Note(FIREWORK_BLAST, 1.1f, 1, 0.9f)
    ));

    public static final SlotSound MINING_TNT_PRIMED = new SlotSound(List.of(
            new Note(TNT_PRIMED, 1.0f, 0, 1.2f)
    ));

    public static final SlotSound MINING_TNT_EXPLODE = new SlotSound(List.of(
            new Note(GENERIC_EXPLODE, 0.95f, 0, 1.1f),
            new Note(FIREWORK_BLAST, 1.2f, 2, 1.0f),
            new Note(NOTE_PLING, 1.414214f, 3, 1.2f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.25f),
            new Note(NOTE_BELL, 2.0f, 2, 1.3f)
    ));

    public static final SlotSound MINING_BONUS_EXPLODE = new SlotSound(List.of(
            new Note(GENERIC_EXPLODE, 0.90f, 0, 1.15f),
            new Note(FIREWORK_BLAST, 1.15f, 2, 1.0f)
    ));

    public static final SlotSound MINING_RESERVE_PROMOTE_EXPLODE = new SlotSound(List.of(
            new Note(GENERIC_EXPLODE, 1.12f, 0, 1.0f)
    ));

    public static final SlotSound MINING_GOLD_WIN = ScoreBuilder.create()
            .note(0, NOTE_PLING, "D4", 1.1f).note(0, NOTE_BASS, "D2", 1.0f)
            .note(2, NOTE_PLING, "F#4", 1.1f)
            .note(4, NOTE_PLING, "A4", 1.15f)
            .note(6, NOTE_PLING, "D5", 1.2f).note(6, NOTE_BELL, "D6", 1.2f).note(6, NOTE_BASS, "D2", 1.1f)
            .note(10, NOTE_BELL, "F#6", 1.25f)
            .build(14);

    public static final SlotSound MINING_DIAMOND_LT_PROMOTE = new SlotSound(List.of(
            new Note(PORTAL_TRIGGER, 1.1f, 0, 0.95f),
            new Note(BEACON_ACTIVATE, 1.2f, 2, 1.1f),
            new Note(NOTE_BELL, 1.414214f, 4, 1.2f),
            new Note(NOTE_BELL, 1.681793f, 3, 1.25f),
            new Note(NOTE_BELL, 2.0f, 3, 1.35f),
            new Note(FIREWORK_BLAST, 1.3f, 2, 1.0f)
    ));

    public static final SlotSound MINING_DEEPSLATE_RUSH_BGM = buildMiningDeepslateRushBgm();
    public static final SlotSound MINING_NETHER_LT_BGM = buildMiningNetherLtBgm();

    public static final SlotSound MINING_ITEM_PICKUP = new SlotSound(List.of(
            new Note(Key.key("entity.item.pickup"), 1.15f, 0, 0.80f)
    ));

    public static final SlotSound MINING_XP_DROP = new SlotSound(List.of(
            new Note(Key.key("entity.experience_orb.pickup"), 0.82f, 0, 0.65f),
            new Note(Key.key("entity.experience_orb.pickup"), 1.08f, 2, 0.70f)
    ));

    public static final SlotSound MINING_XP_PICKUP = new SlotSound(List.of(
            new Note(Key.key("entity.experience_orb.pickup"), 1.28f, 0, 0.80f)
    ));

    public static final SlotSound MINING_BLACKOUT_DROP = new SlotSound(List.of(
            new Note(BEACON_POWER_DOWN, 0.55f, 0, 1.15f)
    ));

    public static final SlotSound MINING_BLACKOUT_REVEAL = new SlotSound(List.of(
            new Note(ANVIL_LAND, 0.90f, 0, 1.10f),
            new Note(BEACON_ACTIVATE, 1.25f, 1, 1.20f),
            new Note(NOTE_BELL, 1.498307f, 2, 1.30f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.35f),
            new Note(NOTE_BELL, 2.0f, 2, 1.45f),
            new Note(FIREWORK_BLAST, 1.2f, 1, 1.05f)
    ));

    public static final SlotSound MINING_WARDEN_DARKNESS = new SlotSound(List.of(
            new Note(Key.key("block.sculk_shrieker.shriek"), 0.85f, 0, 0.85f),
            new Note(Key.key("entity.warden.heartbeat"), 0.95f, 6, 1.05f),
            new Note(Key.key("entity.warden.heartbeat"), 1.10f, 8, 1.10f)
    ));

    public static final SlotSound MINING_TORCH_OUT = new SlotSound(List.of(
            new Note(Key.key("block.gravel.break"), 0.80f, 0, 1.05f),
            new Note(STONE_BREAK, 0.72f, 2, 0.95f),
            new Note(Key.key("block.fire.extinguish"), 0.90f, 4, 1.05f)
    ));

    public static final SlotSound MINING_TORCH_RELIGHT = new SlotSound(List.of(
            new Note(Key.key("item.flintandsteel.use"), 1.05f, 0, 1.10f)
    ));

    public static final SlotSound MINING_LEVEL_UP = new SlotSound(List.of(
            new Note(Key.key("entity.player.levelup"), 1.05f, 0, 0.95f),
            new Note(NOTE_CHIME, 1.587401f, 2, 0.75f)
    ));

    public static final SlotSound MINING_P_FLASH = new SlotSound(List.of(
            new Note(BEACON_ACTIVATE, 1.60f, 0, 1.25f),
            new Note(NOTE_BELL, 1.587401f, 1, 1.30f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.35f),
            new Note(NOTE_BELL, 2.000000f, 2, 1.40f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.35f),
            new Note(NOTE_BELL, 2.000000f, 2, 1.45f),
            new Note(FIREWORK_BLAST, 1.40f, 1, 1.10f),
            new Note(Key.key("entity.player.levelup"), 1.35f, 2, 1.15f)
    ));

    public static final SlotSound MINING_COUNTDOWN_TICK = new SlotSound(List.of(
            new Note(Key.key("block.piston.extend"), 1.25f, 0, 0.85f),
            new Note(NOTE_BELL, 1.189207f, 0, 0.95f)
    ));

    public static final SlotSound MINING_RESERVE_HIT = new SlotSound(List.of(
            new Note(ANVIL_LAND, 1.35f, 0, 0.95f),
            new Note(NOTE_CHIME, 1.498307f, 1, 1.05f),
            new Note(NOTE_BELL, 1.781797f, 2, 1.10f)
    ));

    public static final SlotSound MINING_LINE_UPGRADE = new SlotSound(List.of(
            new Note(FIREWORK_BLAST, 1.35f, 0, 1.00f),
            new Note(NOTE_CHIME, 1.414214f, 1, 1.15f),
            new Note(NOTE_BELL, 1.681793f, 2, 1.20f),
            new Note(NOTE_BELL, 2.000000f, 2, 1.30f)
    ));

    public static final SlotSound MINING_CRACK_STRAIN = new SlotSound(List.of(
            new Note(STONE_BREAK, 0.65f, 0, 1.05f),
            new Note(PISTON_CONTRACT, 0.70f, 1, 0.90f),
            new Note(NOTE_BASS, 0.749154f, 1, 0.95f)
    ));

    public static final SlotSound MINING_YUTIME_TRIGGER = new SlotSound(List.of(
            new Note(ANVIL_LAND, 0.85f, 0, 1.15f),
            new Note(BEACON_ACTIVATE, 1.35f, 2, 1.25f),
            new Note(NOTE_CHIME, 1.334840f, 3, 1.20f),
            new Note(NOTE_CHIME, 1.587401f, 3, 1.25f),
            new Note(NOTE_BELL, 1.781797f, 3, 1.30f),
            new Note(NOTE_BELL, 2.000000f, 3, 1.40f),
            new Note(FIREWORK_BLAST, 1.25f, 2, 1.05f)
    ));


    // === My Illusion V Dedicated SE & BGM (Note-name multi-track NoteBlock scores) ===
    public static final SlotSound MY_ILLUSION_PREMIUM = ScoreBuilder.create()
            .note(0, NOTE_CHIME, "G5", 1.1f)
            .note(2, NOTE_CHIME, "B5", 1.1f)
            .note(4, NOTE_CHIME, "D6", 1.2f)
            .note(6, NOTE_BELL, "G6", 1.2f)
            .build(10);

    public static final SlotSound MY_ILLUSION_TORAPPI = ScoreBuilder.create()
            .note(0, NOTE_PLING, "F#4", 1.1f)
            .note(2, NOTE_PLING, "A4", 1.1f)
            .note(4, NOTE_PLING, "D5", 1.2f)
            .note(7, NOTE_BELL, "F#6", 1.3f)
            .build(11);

    public static final SlotSound MY_ILLUSION_BIG_WIN = buildMyIllusionBigWin();
    public static final SlotSound MY_ILLUSION_BIG_BGM = buildMyIllusionNutcrackerMarch();
    public static final SlotSound MY_ILLUSION_SPECIAL_BGM = buildMyIllusionFlohwalzer();
    public static final SlotSound MY_ILLUSION_BIG_END = buildMyIllusionBigEnd();

    // === Funky Illusion 2 Dedicated SE & BGM (Note-name multi-track NoteBlock scores) ===
    public static final SlotSound FUNKY_GAKO_MACHINEGUN = new SlotSound(List.of(
            new Note(PISTON_CONTRACT, 1.1f, 0, 1.2f),
            new Note(NOTE_SNARE, 1.2f, 0, 0.9f),
            new Note(PISTON_CONTRACT, 1.15f, 2, 1.2f),
            new Note(PISTON_CONTRACT, 1.2f, 2, 1.2f),
            new Note(PISTON_CONTRACT, 1.25f, 2, 1.2f),
            new Note(PISTON_CONTRACT, 1.0f, 2, 1.3f),
            new Note(FIREWORK_BLAST, 1.2f, 1, 1.0f),
            new Note(NOTE_BIT, 2.000000f, 1, 1.3f)
    ));

    public static final SlotSound FUNKY_ELEKI = ScoreBuilder.create()
            .note(0, NOTE_BIT, "E4", 1.1f)
            .note(1, NOTE_BIT, "G#4", 1.1f)
            .note(2, NOTE_BIT, "B4", 1.2f)
            .note(3, NOTE_BIT, "E5", 1.2f)
            .note(4, NOTE_BIT, "B4", 1.1f)
            .note(5, NOTE_BIT, "E5", 1.3f)
            .build(8);

    public static final SlotSound FUNKY_DRIFT = ScoreBuilder.create()
            .note(0, NOTE_DIDGERIDOO, "G1", 1.1f)
            .note(1, NOTE_BIT, "C4", 1.0f)
            .note(2, NOTE_BIT, "E4", 1.1f)
            .note(3, NOTE_BIT, "A4", 1.2f)
            .note(4, NOTE_BIT, "D5", 1.2f)
            .build(7);

    public static final SlotSound FUNKY_TENPAI_LETS_GO = ScoreBuilder.create()
            .note(0, NOTE_BIT, "C5", 1.1f)
            .note(1, NOTE_BIT, "D5", 1.2f)
            .note(2, NOTE_BIT, "E5", 1.2f)
            .note(4, NOTE_BIT, "G4", 1.0f)
            .note(4, NOTE_BELL, "G5", 1.3f)
            .build(8);

    public static final SlotSound FUNKY_SEVEN_SEG = ScoreBuilder.create()
            .perc(0, NOTE_SNARE, 1.1f, 0.9f)
            .perc(2, NOTE_SNARE, 1.25f, 0.9f)
            .perc(4, NOTE_SNARE, 1.4f, 1.0f)
            .note(6, NOTE_BIT, "D5", 1.2f)
            .note(8, NOTE_BELL, "G5", 1.3f)
            .build(12);

    public static final SlotSound FUNKY_BIG_WIN = buildFunkyBigWin();
    public static final SlotSound FUNKY_BIG_BGM = buildFunkyFateRock();
    public static final SlotSound FUNKY_GUNKAN_BGM = buildFunkyGunkanMarch();
    public static final SlotSound FUNKY_WALTZ_BGM = buildFunkyMinuteWaltz();
    public static final SlotSound FUNKY_BIG_END = buildFunkyBigEnd();

    // =========================================================================
    // Score Builders (Exact Sheet-Music Multi-Track Arrangements)
    // =========================================================================

    /**
     * Rossini: William Tell Overture (Finale / March of the Swiss Soldiers) - Fanfare arrangement.
     * Key: C major (G3..E5 + G5 bell), 56 ticks (2.8s).
     */
    private static SlotSound buildClassicWilliamTellFanfare() {
        ScoreBuilder s = ScoreBuilder.create();
        // Iconic galloping brass motif into bright C-major cadence
        String[] mel = {
                "G3", "G3", "G3", "G3", "G3", "G3", "G3", "C4", "D4", "E4",
                "G4", "G4", "G4", "G4", "C5", "D5", "E5", "C5", "D5", "E5"
        };
        int[] t = {
                0, 2, 4, 6, 8, 10, 12, 16, 20, 24,
                28, 30, 32, 34, 36, 38, 40, 44, 46, 48
        };
        for (int i = 0; i < mel.length; i++) {
            float vol = i >= 10 ? 1.15f : 1.0f;
            s.note(t[i], NOTE_PLING, mel[i], vol);
            if (i >= 7) {
                s.note(t[i], NOTE_HARP, mel[i], 0.55f);
            }
        }
        // Gallop snare & timpani drive
        for (int tick = 0; tick < 48; tick += 4) {
            s.perc(tick, NOTE_BASEDRUM, 0.9f, 0.85f);
            s.perc(tick + 2, NOTE_SNARE, 1.05f, 0.65f);
        }
        s.note(0, NOTE_BASS, "G1", 0.9f);
        s.note(16, NOTE_BASS, "C2", 0.95f);
        s.note(28, NOTE_BASS, "G2", 1.0f);
        s.note(36, NOTE_BASS, "C2", 1.05f);
        s.note(44, NOTE_BASS, "G2", 1.0f);
        // Triumphant C-major final chord at tick 48
        s.note(48, NOTE_BASS, "C2", 1.1f)
         .note(48, NOTE_HARP, "C4", 0.8f)
         .note(48, NOTE_HARP, "G4", 0.85f)
         .note(48, NOTE_BELL, "G5", 1.1f)
         .perc(48, NOTE_BASEDRUM, 0.95f, 1.0f)
         .perc(48, NOTE_SNARE, 1.15f, 0.85f);
        return s.build(56);
    }

    /**
     * Offenbach: Orpheus in the Underworld - Infernal Galop (Can-Can).
     * Key: D major (A3..F#5), 16 bars x 16 ticks = 256 ticks (12.8s seamless loop).
     */
    private static SlotSound buildClassicCanCanBgm() {
        ScoreBuilder s = ScoreBuilder.create();

        // 8-bar Can-Can melody (each entry = 2 ticks = eighth note; null = sustain/rest)
        String[] phraseA = {
                // Bar 0: D4 - - - D4 - - - (lead-in)
                "D4", null, null, null, "D4", null, "E4", null,
                // Bar 1: G4 F#4 E4 - A4 - A4 -
                "G4", null, "F#4", null, "E4", null, "A4", null,
                // Bar 2: A4 - B4 - F#4 - G4 -
                "A4", null, "B4", null, "F#4", null, "G4", null,
                // Bar 3: E4 - - - E4 - E4 -
                "E4", null, null, null, "E4", null, "E4", null,
                // Bar 4: E4 - G4 - F#4 - E4 -
                "E4", null, "G4", null, "F#4", null, "E4", null,
                // Bar 5: D4 - D5 - C#5 - B4 -
                "D4", null, "D5", null, "C#5", null, "B4", null,
                // Bar 6: A4 - G4 - F#4 - E4 -
                "A4", null, "G4", null, "F#4", null, "E4", null,
                // Bar 7: D4 - A4 - D4 - - -
                "D4", null, "A4", null, "D4", null, "A3", null
        };

        String[] phraseB = {
                // Bar 8: High energetic Can-Can answer
                "D5", null, "D5", null, "D5", null, "E5", null,
                // Bar 9: F#5 E5 D5 C#5 B4 A4 G4 F#4
                "F#5", null, "E5", null, "D5", null, "C#5", null,
                // Bar 10: B4 - G4 - B4 - D5 -
                "B4", null, "G4", null, "B4", null, "D5", null,
                // Bar 11: A4 - F#4 - A4 - D5 -
                "A4", null, "F#4", null, "A4", null, "D5", null,
                // Bar 12: E4 - G4 - F#4 - E4 -
                "E4", null, "G4", null, "F#4", null, "E4", null,
                // Bar 13: A4 - B4 - C#5 - D5 -
                "A4", null, "B4", null, "C#5", null, "D5", null,
                // Bar 14: E5 - D5 - C#5 - E5 -
                "E5", null, "D5", null, "C#5", null, "E5", null,
                // Bar 15: D5 - A4 - D5 - - -
                "D5", null, "A4", null, "D5", null, "A4", null
        };

        String[] bassRoots = {
                "D2", "A2", "D2", "A2", "A2", "D2", "A2", "D2",
                "D2", "D2", "G2", "D2", "A2", "A2", "A2", "D2"
        };
        String[] chordFifths = {
                "A4", "E4", "F#4", "E4", "G4", "F#4", "E4", "F#4",
                "F#4", "A4", "B4", "A4", "G4", "E4", "G4", "F#4"
        };

        for (int i = 0; i < phraseA.length; i++) {
            int tick = i * 2;
            if (phraseA[i] != null) {
                s.note(tick, NOTE_PLING, phraseA[i], 1.1f);
            }
        }
        for (int i = 0; i < phraseB.length; i++) {
            int tick = 128 + i * 2;
            if (phraseB[i] != null) {
                s.note(tick, NOTE_PLING, phraseB[i], 1.15f);
                if (i % 4 == 0) {
                    s.note(tick, NOTE_HARP, phraseB[i], 0.55f);
                }
            }
        }

        // Driving Can-Can oom-pah bass & percussion across all 16 bars
        for (int bar = 0; bar < 16; bar++) {
            int b = bar * 16;
            String root = bassRoots[bar];
            String fifth = chordFifths[bar];
            s.note(b,      NOTE_BASS, root, 0.9f).perc(b,      NOTE_BASEDRUM, 0.9f, 0.85f);
            s.note(b + 4,  NOTE_HARP, fifth, 0.6f).perc(b + 4,  NOTE_SNARE, 1.1f, 0.7f);
            s.note(b + 8,  NOTE_BASS, root, 0.85f).perc(b + 8,  NOTE_BASEDRUM, 0.9f, 0.85f);
            s.note(b + 12, NOTE_HARP, fifth, 0.65f).perc(b + 12, NOTE_SNARE, 1.1f, 0.75f);
            s.perc(b + 2,  NOTE_HAT, 1.4f, 0.35f);
            s.perc(b + 6,  NOTE_HAT, 1.4f, 0.35f);
            s.perc(b + 10, NOTE_HAT, 1.4f, 0.35f);
            s.perc(b + 14, NOTE_HAT, 1.4f, 0.35f);
        }
        return s.build(256);
    }

    /**
     * Mozart: Piano Sonata No. 11 - Rondo Alla Turca (Turkish March).
     * Classic 100G chain special BGM. 16 bars x 16 ticks = 256 ticks (12.8s seamless loop).
     */
    private static SlotSound buildClassicTurkishMarchBgm() {
        ScoreBuilder s = ScoreBuilder.create();

        // Part A (Bars 0-7, A minor -> C major -> Am), 8th-note steps (2 ticks each)
        String[] partA = {
                // Bar 0: B4 A4 G#4 A4 C5 - - -
                "B4", "A4", "G#4", "A4", "C5", null, null, null,
                // Bar 1: D5 C5 B4 C5 E5 - - -
                "D5", "C5", "B4", "C5", "E5", null, null, null,
                // Bar 2: F5 E5 D#5 E5 B4 A4 G#4 A4
                "F5", "E5", "D#5", "E5", "B4", "A4", "G#4", "A4",
                // Bar 3: C5 - A4 C5 B4 A4 G#4 A4
                "C5", null, "A4", "C5", "B4", "A4", "G#4", "A4",
                // Bar 4: C5 - B4 C5 D5 C5 B4 A4
                "C5", null, "B4", "C5", "D5", "C5", "B4", "A4",
                // Bar 5: G4 A4 B4 C5 D5 - B4 -
                "G4", "A4", "B4", "C5", "D5", null, "B4", null,
                // Bar 6: C5 B4 A4 G4 F4 E4 D#4 E4
                "C5", "B4", "A4", "G4", "F4", "E4", "D#4", "E4",
                // Bar 7: A4 - E4 - A4 - - -
                "A4", null, "E4", null, "A4", null, null, null
        };

        // Part B (Bars 8-15, triumphant A major Janissary march), 8th-note steps
        String[] partB = {
                // Bar 8: A4 B4 C#5 - C#5 - C#5 -
                "A4", "B4", "C#5", null, "C#5", null, "C#5", null,
                // Bar 9: C#5 D5 E5 D5 C#5 B4 A4 G#4
                "C#5", "D5", "E5", "D5", "C#5", "B4", "A4", "G#4",
                // Bar 10: A4 B4 C#5 - C#5 - C#5 -
                "A4", "B4", "C#5", null, "C#5", null, "C#5", null,
                // Bar 11: D5 C#5 B4 A4 G#4 - E4 -
                "D5", "C#5", "B4", "A4", "G#4", null, "E4", null,
                // Bar 12: A4 B4 C#5 - E5 - D5 C#5
                "A4", "B4", "C#5", null, "E5", null, "D5", "C#5",
                // Bar 13: B4 C#5 D5 - C#5 - B4 A4
                "B4", "C#5", "D5", null, "C#5", null, "B4", "A4",
                // Bar 14: G#4 A4 B4 C#5 B4 A4 G#4 B4
                "G#4", "A4", "B4", "C#5", "B4", "A4", "G#4", "B4",
                // Bar 15: A4 - C#5 - A4 - - -
                "A4", null, "C#5", null, "A4", null, null, null
        };

        for (int i = 0; i < partA.length; i++) {
            if (partA[i] != null) {
                s.note(i * 2, NOTE_PLING, partA[i], 1.08f);
            }
        }
        for (int i = 0; i < partB.length; i++) {
            int tick = 128 + i * 2;
            if (partB[i] != null) {
                s.note(tick, NOTE_PLING, partB[i], 1.15f);
                if (i % 4 == 0) {
                    s.note(tick, NOTE_HARP, partB[i], 0.6f);
                }
            }
        }

        String[] bassProg = {
                "A2", "A2", "E2", "A2", "C2", "G2", "E2", "A2",
                "A2", "E2", "A2", "E2", "A2", "D2", "E2", "A2"
        };
        for (int bar = 0; bar < 16; bar++) {
            int b = bar * 16;
            String root = bassProg[bar];
            s.note(b,     NOTE_BASS, root, 0.9f).perc(b,     NOTE_BASEDRUM, 0.85f, 0.85f);
            s.perc(b + 4, NOTE_SNARE, 1.05f, 0.65f);
            s.note(b + 8, NOTE_BASS, root, 0.85f).perc(b + 8, NOTE_BASEDRUM, 0.85f, 0.8f);
            s.perc(b + 12, NOTE_SNARE, 1.1f, 0.7f);
            if (bar >= 8) {
                s.perc(b + 2,  NOTE_HAT, 1.3f, 0.4f);
                s.perc(b + 6,  NOTE_HAT, 1.3f, 0.4f);
                s.perc(b + 10, NOTE_HAT, 1.3f, 0.4f);
                s.perc(b + 14, NOTE_HAT, 1.3f, 0.4f);
            }
        }
        return s.build(256);
    }

    /**
     * Beethoven: Symphony No. 9 - Ode to Joy finale cadence (Bonus Ending Jingle).
     * Key: D major, 48 ticks (2.4s).
     */
    private static SlotSound buildClassicOdeToJoyEnd() {
        ScoreBuilder s = ScoreBuilder.create();
        String[] mel = {"F#4", "F#4", "G4", "A4", "A4", "G4", "F#4", "E4", "D4", "E4", "F#4", "D4"};
        int[] t =      {0,     3,     6,    9,    12,   15,   18,    21,   24,   28,   32,    36};
        for (int i = 0; i < mel.length; i++) {
            s.note(t[i], NOTE_PLING, mel[i], 1.1f);
            s.note(t[i], NOTE_HARP, mel[i], 0.55f);
        }
        s.note(0,  NOTE_BASS, "D2", 0.95f).perc(0, NOTE_BASEDRUM, 0.9f, 0.85f);
        s.note(12, NOTE_BASS, "A2", 0.9f);
        s.note(24, NOTE_BASS, "G2", 0.95f).perc(24, NOTE_SNARE, 1.0f, 0.65f);
        s.note(32, NOTE_BASS, "A2", 0.95f);
        // Warm D-major final resolution
        s.note(36, NOTE_BASS, "D2", 1.1f)
         .note(36, NOTE_HARP, "F#4", 0.8f)
         .note(36, NOTE_HARP, "A4", 0.8f)
         .note(36, NOTE_BELL, "F#5", 1.05f)
         .perc(36, NOTE_BASEDRUM, 0.9f, 0.95f);
        return s.build(48);
    }

    private static SlotSound buildMyIllusionBigWin() {
        // Celebratory G-major classical fanfare (56 ticks = 2.8s)
        ScoreBuilder s = ScoreBuilder.create();
        // Rising royal arpeggio + brassy cadence
        String[] mel = {"D4", "G4", "B4", "D5", "B4", "C5", "D5", "E5", "F#5", "D5"};
        int[] t =      {0,    4,    8,    12,   18,   22,   26,   30,   36,    42};
        for (int i = 0; i < mel.length; i++) {
            s.note(t[i], NOTE_PLING, mel[i], 1.15f);
            s.note(t[i], NOTE_HARP, mel[i], 0.55f);
        }
        // Harmony & bass support
        s.note(0, NOTE_BASS, "G2", 0.95f).perc(0, NOTE_BASEDRUM, 0.9f, 0.9f);
        s.note(12, NOTE_BASS, "G2", 0.95f).note(12, NOTE_HARP, "G4", 0.65f).perc(12, NOTE_SNARE, 1.0f, 0.7f);
        s.note(22, NOTE_BASS, "C2", 0.95f).note(22, NOTE_HARP, "G4", 0.6f);
        s.note(30, NOTE_BASS, "D2", 0.95f).note(30, NOTE_HARP, "A4", 0.65f).perc(30, NOTE_SNARE, 1.1f, 0.75f);
        s.note(36, NOTE_BASS, "D2", 1.0f).note(36, NOTE_HARP, "A4", 0.7f);
        // Triumphant final G major chord (G5 via BELL matches concert pitch!)
        s.note(42, NOTE_BASS, "G2", 1.1f)
         .note(42, NOTE_HARP, "G4", 0.8f)
         .note(42, NOTE_HARP, "B4", 0.8f)
         .note(42, NOTE_BELL, "G5", 1.1f)
         .perc(42, NOTE_BASEDRUM, 0.9f, 1.0f)
         .perc(42, NOTE_SNARE, 1.15f, 0.8f);
        return s.build(56);
    }

    /**
     * Tchaikovsky: The Nutcracker - March (Op. 71 No. 2)
     * Transposed to F major so the full melody (C4..F5) sits cleanly inside NOTE_PLING's F#3..F#5 range.
     * 16 full bars in 4/4 (1 beat = 4 ticks, 1 bar = 16 ticks, total = 256 ticks = 12.8s).
     */
    private static SlotSound buildMyIllusionNutcrackerMarch() {
        ScoreBuilder s = ScoreBuilder.create();
        int barLen = 16;

        // Helper for the iconic March Brass Motif (2 bars): C5, C5-C5-C5, D5, D5 E5 C5 | C5, C5-C5-C5, D5, D5 E5 C5
        for (int repeatBar : new int[]{0, 4, 8, 12}) {
            if (repeatBar == 8) continue; // Bars 8-11 are the B-section
            int b1 = repeatBar * barLen;
            int b2 = (repeatBar + 1) * barLen;
            // Bar 1 of motif
            s.note(b1,      NOTE_PLING, "C5", 1.1f).note(b1,      NOTE_HARP, "A4", 0.55f);
            s.note(b1 + 4,  NOTE_PLING, "C5", 0.95f);
            s.note(b1 + 5,  NOTE_PLING, "C5", 0.95f);
            s.note(b1 + 6,  NOTE_PLING, "C5", 1.0f);
            s.note(b1 + 8,  NOTE_PLING, "D5", 1.1f).note(b1 + 8,  NOTE_HARP, "Bb4", 0.55f);
            s.note(b1 + 10, NOTE_PLING, "D5", 1.0f);
            s.note(b1 + 12, NOTE_PLING, "E5", 1.1f).note(b1 + 12, NOTE_HARP, "Bb4", 0.55f);
            s.note(b1 + 14, NOTE_PLING, "C5", 1.05f);
            // Bar 2 of motif
            s.note(b2,      NOTE_PLING, "C5", 1.1f).note(b2,      NOTE_HARP, "A4", 0.55f);
            s.note(b2 + 4,  NOTE_PLING, "C5", 0.95f);
            s.note(b2 + 5,  NOTE_PLING, "C5", 0.95f);
            s.note(b2 + 6,  NOTE_PLING, "C5", 1.0f);
            s.note(b2 + 8,  NOTE_PLING, "D5", 1.1f).note(b2 + 8,  NOTE_HARP, "Bb4", 0.55f);
            s.note(b2 + 10, NOTE_PLING, "D5", 1.0f);
            s.note(b2 + 12, NOTE_PLING, "E5", 1.15f).note(b2 + 12, NOTE_HARP, "C5", 0.55f);
            s.note(b2 + 14, NOTE_PLING, "C5", 1.05f);
            // March bass & snare for both bars
            for (int b : new int[]{b1, b2}) {
                s.note(b,      NOTE_BASS, "F2", 0.85f).perc(b,      NOTE_BASEDRUM, 0.9f, 0.8f);
                s.note(b + 4,  NOTE_BASS, "C2", 0.75f).perc(b + 4,  NOTE_SNARE, 1.0f, 0.65f);
                s.note(b + 8,  NOTE_BASS, "G2", 0.8f).perc(b + 8,   NOTE_BASEDRUM, 0.9f, 0.75f);
                s.note(b + 12, NOTE_BASS, "C2", 0.85f).perc(b + 12, NOTE_SNARE, 1.0f, 0.7f);
            }
        }

        // Bars 2-3 (ticks 32..63): Iconic descending strings answer over climbing bass
        String[] ans1 = {
                "Bb4", "C5", "Bb4", "A4", "G4", "F4", "E4", "C4",
                "A4",  "Bb4", "A4", "G4", "F4", "E4", "F4", "C5"
        };
        for (int i = 0; i < ans1.length; i++) {
            int tick = 32 + i * 2;
            s.note(tick, NOTE_PLING, ans1[i], 1.05f);
        }
        s.note(32, NOTE_BASS, "G2", 0.85f).perc(32, NOTE_BASEDRUM, 0.9f, 0.75f);
        s.note(36, NOTE_BASS, "A2", 0.8f).perc(36, NOTE_SNARE, 1.0f, 0.6f);
        s.note(40, NOTE_BASS, "Bb2", 0.85f).perc(40, NOTE_BASEDRUM, 0.9f, 0.75f);
        s.note(44, NOTE_BASS, "C3", 0.85f).perc(44, NOTE_SNARE, 1.0f, 0.65f);
        s.note(48, NOTE_BASS, "F2", 0.85f).perc(48, NOTE_BASEDRUM, 0.9f, 0.75f);
        s.note(52, NOTE_BASS, "C2", 0.8f).perc(52, NOTE_SNARE, 1.0f, 0.6f);
        s.note(56, NOTE_BASS, "F2", 0.85f).perc(56, NOTE_BASEDRUM, 0.9f, 0.75f);
        s.note(60, NOTE_BASS, "C2", 0.85f).perc(60, NOTE_SNARE, 1.0f, 0.65f);

        // Bars 6-7 (ticks 96..127): Second answer modulating briskly to C major
        String[] ans2 = {
                "Bb4", "C5", "Bb4", "A4", "G4", "F4", "E4", "G4",
                "A4",  "D5", "C5",  "B4", "C5", "D5", "E5", "C5"
        };
        for (int i = 0; i < ans2.length; i++) {
            int tick = 96 + i * 2;
            s.note(tick, NOTE_PLING, ans2[i], 1.08f);
        }
        s.note(96,  NOTE_BASS, "G2", 0.85f).perc(96,  NOTE_BASEDRUM, 0.9f, 0.8f);
        s.note(100, NOTE_BASS, "C2", 0.8f).perc(100,  NOTE_SNARE, 1.0f, 0.65f);
        s.note(104, NOTE_BASS, "F2", 0.85f).perc(104, NOTE_BASEDRUM, 0.9f, 0.8f);
        s.note(108, NOTE_BASS, "G2", 0.85f).perc(108, NOTE_SNARE, 1.0f, 0.65f);
        s.note(112, NOTE_BASS, "C2", 0.9f).perc(112,  NOTE_BASEDRUM, 0.9f, 0.8f);
        s.note(116, NOTE_BASS, "G2", 0.85f).perc(116, NOTE_SNARE, 1.0f, 0.65f);
        s.note(120, NOTE_BASS, "C2", 0.9f).perc(120,  NOTE_BASEDRUM, 0.9f, 0.8f);
        s.note(124, NOTE_BASS, "G2", 0.85f).perc(124, NOTE_SNARE, 1.0f, 0.7f);

        // Bars 8-11 (ticks 128..191): Forte B-Section (D minor -> C -> Bb -> C7 turnaround)
        String[] bSec = {
                // Bar 8 (Dm)
                "A4", "D5", "F5", "E5", "D5", "C#5", "D5", "A4",
                // Bar 9 (Gm -> A7)
                "Bb4", "D5", "C5", "Bb4", "A4", "G4", "A4", "F4",
                // Bar 10 (Bb -> F)
                "G4", "Bb4", "D5", "C5", "A4", "C5", "F5", "E5",
                // Bar 11 (C7 buildup)
                "D5", "C5", "Bb4", "A4", "G4", "A4", "Bb4", "C5"
        };
        for (int i = 0; i < bSec.length; i++) {
            int tick = 128 + i * 2;
            s.note(tick, NOTE_PLING, bSec[i], 1.12f);
            if (i % 4 == 0) {
                s.note(tick, NOTE_HARP, bSec[i], 0.55f);
            }
        }
        String[] bBass = {
                "D2", "A1", "D2", "A1",
                "G2", "D2", "A2", "D2",
                "Bb2", "F2", "F2", "C2",
                "C2", "G2", "C2", "C2"
        };
        for (int i = 0; i < bBass.length; i++) {
            int tick = 128 + i * 4;
            s.note(tick, NOTE_BASS, bBass[i], 0.9f);
            s.perc(tick, (i % 2 == 0) ? NOTE_BASEDRUM : NOTE_SNARE, (i % 2 == 0) ? 0.9f : 1.05f, 0.75f);
        }

        // Bars 14-15 (ticks 224..255): Grand F-major closing cadence
        String[] finale = {
                "Bb4", "C5", "D5", "E5", "F5", "E5", "D5", "C5",
                "D5",  "Bb4", "A4", "G4", "F4", "A4", "C5", "F5"
        };
        for (int i = 0; i < finale.length; i++) {
            int tick = 224 + i * 2;
            s.note(tick, NOTE_PLING, finale[i], 1.15f);
            if (i == 12 || i == 15) {
                s.note(tick, NOTE_HARP, "F4", 0.7f);
                s.note(tick, NOTE_HARP, "A4", 0.7f);
            }
        }
        s.note(224, NOTE_BASS, "Bb2", 0.9f).perc(224, NOTE_BASEDRUM, 0.9f, 0.85f);
        s.note(228, NOTE_BASS, "C2",  0.85f).perc(228, NOTE_SNARE, 1.0f, 0.7f);
        s.note(232, NOTE_BASS, "F2",  0.9f).perc(232, NOTE_BASEDRUM, 0.9f, 0.85f);
        s.note(236, NOTE_BASS, "C2",  0.85f).perc(236, NOTE_SNARE, 1.0f, 0.7f);
        s.note(240, NOTE_BASS, "Bb2", 0.9f).perc(240, NOTE_BASEDRUM, 0.9f, 0.85f);
        s.note(244, NOTE_BASS, "C2",  0.9f).perc(244, NOTE_SNARE, 1.05f, 0.75f);
        s.note(248, NOTE_BASS, "F2",  1.0f).perc(248, NOTE_BASEDRUM, 0.9f, 0.9f);
        s.note(252, NOTE_BASS, "F2",  1.0f).perc(252, NOTE_SNARE, 1.1f, 0.8f);

        return s.build(256);
    }

    /**
     * Der Flohwalzer ("Neko Funjatta") in F# major.
     * 32 bars of 2/4 (1 bar = 8 ticks, A-A-B-B full chorus, total = 256 ticks = 12.8s).
     */
    private static SlotSound buildMyIllusionFlohwalzer() {
        ScoreBuilder s = ScoreBuilder.create();

        // A Section (8 bars = 64 ticks), played twice (ticks 0..63 and 64..127)
        for (int pass = 0; pass < 2; pass++) {
            int o = pass * 64;
            // Bar 1: D#4-C#4 pickup into F#4 - F#4 (F# major)
            s.note(o,      NOTE_PLING, "D#4", 1.05f);
            s.note(o + 1,  NOTE_PLING, "C#4", 1.0f);
            s.note(o + 2,  NOTE_PLING, "F#4", 1.15f).note(o + 2, NOTE_BASS, "F#2", 0.85f);
            s.note(o + 4,  NOTE_HARP,  "A#4", 0.55f).note(o + 4, NOTE_HARP, "C#5", 0.5f).perc(o + 4, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 6,  NOTE_PLING, "F#4", 1.1f);
            // Bar 2: D#4-C#4 -> F#4 - F#4 (F# major)
            s.note(o + 8,  NOTE_PLING, "D#4", 1.05f);
            s.note(o + 9,  NOTE_PLING, "C#4", 1.0f);
            s.note(o + 10, NOTE_PLING, "F#4", 1.15f).note(o + 10, NOTE_BASS, "C#2", 0.85f);
            s.note(o + 12, NOTE_HARP,  "A#4", 0.55f).note(o + 12, NOTE_HARP, "C#5", 0.5f).perc(o + 12, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 14, NOTE_PLING, "F#4", 1.1f);
            // Bar 3: D#4-C#4 -> F#4 - C#4 - F#4 - G#4
            s.note(o + 16, NOTE_PLING, "D#4", 1.05f);
            s.note(o + 17, NOTE_PLING, "C#4", 1.0f);
            s.note(o + 18, NOTE_PLING, "F#4", 1.1f).note(o + 18, NOTE_BASS, "F#2", 0.85f);
            s.note(o + 20, NOTE_PLING, "C#4", 1.0f).perc(o + 20, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 22, NOTE_PLING, "F#4", 1.1f);
            // Bar 4: G#4 - G#4 (C#7)
            s.note(o + 24, NOTE_PLING, "G#4", 1.15f).note(o + 24, NOTE_BASS, "C#2", 0.9f);
            s.note(o + 26, NOTE_HARP,  "F4",  0.55f).note(o + 26, NOTE_HARP, "B4", 0.5f);
            s.note(o + 28, NOTE_PLING, "G#4", 1.1f).perc(o + 28, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 30, NOTE_HARP,  "F4",  0.5f);
            // Bar 5: D#4-C#4 -> G#4 - G#4 (C#7)
            s.note(o + 32, NOTE_PLING, "D#4", 1.05f);
            s.note(o + 33, NOTE_PLING, "C#4", 1.0f);
            s.note(o + 34, NOTE_PLING, "G#4", 1.15f).note(o + 34, NOTE_BASS, "C#2", 0.85f);
            s.note(o + 36, NOTE_HARP,  "F4",  0.55f).note(o + 36, NOTE_HARP, "B4", 0.5f).perc(o + 36, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 38, NOTE_PLING, "G#4", 1.1f);
            // Bar 6: D#4-C#4 -> G#4 - G#4 (C#7)
            s.note(o + 40, NOTE_PLING, "D#4", 1.05f);
            s.note(o + 41, NOTE_PLING, "C#4", 1.0f);
            s.note(o + 42, NOTE_PLING, "G#4", 1.15f).note(o + 42, NOTE_BASS, "G#2", 0.85f);
            s.note(o + 44, NOTE_HARP,  "F4",  0.55f).note(o + 44, NOTE_HARP, "B4", 0.5f).perc(o + 44, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 46, NOTE_PLING, "G#4", 1.1f);
            // Bar 7: D#4-C#4 -> G#4 - C#4 - G#4 - F#4
            s.note(o + 48, NOTE_PLING, "D#4", 1.05f);
            s.note(o + 49, NOTE_PLING, "C#4", 1.0f);
            s.note(o + 50, NOTE_PLING, "G#4", 1.1f).note(o + 50, NOTE_BASS, "C#2", 0.85f);
            s.note(o + 52, NOTE_PLING, "C#4", 1.0f).perc(o + 52, NOTE_HAT, 1.2f, 0.45f);
            s.note(o + 54, NOTE_PLING, "G#4", 1.1f);
            // Bar 8: F#4 resolution (F# major)
            s.note(o + 56, NOTE_PLING, "F#4", 1.2f).note(o + 56, NOTE_BASS, "F#2", 0.9f);
            s.note(o + 58, NOTE_HARP,  "A#4", 0.6f).note(o + 58, NOTE_HARP, "C#5", 0.55f);
            s.note(o + 60, NOTE_PLING, "F#4", 1.1f).perc(o + 60, NOTE_SNARE, 1.1f, 0.5f);
        }

        // B Section (8 bars = 64 ticks), played twice (ticks 128..191 and 192..255)
        String[] bMel = {
                "A#4", "A#4", "A#4", "A#4",  "G#4", "F#4", "G#4", "A#4",
                "G#4", "G#4", "G#4", "G#4",  "F#4", "F4",  "F#4", "G#4",
                "C#5", "D#5", "C#5", "A#4",  "G#4", "F#4", "G#4", "A#4",
                "G#4", "F#4", "F4",  "C#4",  "F#4", "A#4", "F#4", "C#4"
        };
        String[] bBass = {"F#2", "C#2", "C#2", "F#2", "B2", "F#2", "C#2", "F#2"};
        for (int pass = 0; pass < 2; pass++) {
            int o = 128 + pass * 64;
            for (int i = 0; i < bMel.length; i++) {
                s.note(o + i * 2, NOTE_PLING, bMel[i], (i % 4 == 0) ? 1.15f : 1.0f);
            }
            for (int bar = 0; bar < 8; bar++) {
                int bt = o + bar * 8;
                s.note(bt, NOTE_BASS, bBass[bar], 0.85f).perc(bt, NOTE_BASEDRUM, 0.95f, 0.6f);
                s.perc(bt + 4, NOTE_HAT, 1.25f, 0.5f);
            }
        }
        return s.build(256);
    }

    private static SlotSound buildFunkyBigWin() {
        // Sousa: Stars and Stripes Forever brass/rock fanfare motif (C major, 60 ticks = 3.0s)
        ScoreBuilder s = ScoreBuilder.create();
        String[] mel = {"E5", "E5", "D5", "C5", "B4", "C5", "D5", "E5", "G4", "C5", "E5", "G5"};
        int[] t =      {0,    4,    8,    12,   16,   20,   24,   28,   34,   38,   42,   48};
        for (int i = 0; i < mel.length; i++) {
            Key inst = "G5".equals(mel[i]) ? NOTE_BELL : NOTE_BIT;
            s.note(t[i], inst, mel[i], 1.2f);
        }
        s.note(0,  NOTE_BASS, "C2", 1.0f).perc(0,  NOTE_BASEDRUM, 0.9f, 0.95f).perc(0, NOTE_SNARE, 1.1f, 0.8f);
        s.note(8,  NOTE_BASS, "G1", 0.95f).perc(8,  NOTE_SNARE, 1.1f, 0.75f);
        s.note(16, NOTE_BASS, "A1", 0.95f).perc(16, NOTE_BASEDRUM, 0.9f, 0.9f);
        s.note(24, NOTE_BASS, "G1", 0.95f).perc(24, NOTE_SNARE, 1.1f, 0.8f);
        s.note(34, NOTE_BASS, "F2", 1.0f).perc(34, NOTE_BASEDRUM, 0.9f, 0.9f);
        s.note(42, NOTE_BASS, "G2", 1.0f).perc(42, NOTE_SNARE, 1.15f, 0.85f);
        s.note(48, NOTE_BASS, "C2", 1.1f)
         .note(48, NOTE_BIT, "C5", 1.15f)
         .note(48, NOTE_BIT, "E5", 1.1f)
         .perc(48, NOTE_BASEDRUM, 0.9f, 1.0f)
         .perc(48, NOTE_SNARE, 1.2f, 0.9f);
        return s.build(60);
    }

    /**
     * Beethoven: Symphony No. 5 "Fate" (Funky Rock Arrange, C minor)
     * 16 full bars in 4/4 (1 beat = 4 ticks, 1 bar = 16 ticks, total = 256 ticks = 12.8s).
     */
    private static SlotSound buildFunkyFateRock() {
        ScoreBuilder s = ScoreBuilder.create();

        // Driving 8-beat rock drum kit & bass grid across all 16 bars
        String[] barRoots = {
                "C2", "C2", "G1", "G1",
                "C2", "F2", "G1", "C2",
                "C2", "G1", "G1", "C2",
                "Eb2", "Ab1", "F2", "G1"
        };
        for (int bar = 0; bar < 16; bar++) {
            int bt = bar * 16;
            String root = barRoots[bar];
            // 8th-note driving rock bass
            for (int e = 0; e < 8; e++) {
                s.note(bt + e * 2, NOTE_BASS, root, (e % 2 == 0) ? 0.95f : 0.72f);
                s.perc(bt + e * 2, NOTE_HAT, 1.25f, (e % 2 == 0) ? 0.45f : 0.3f);
            }
            // Rock kick & snare
            s.perc(bt,      NOTE_BASEDRUM, 0.85f, 0.95f);
            s.perc(bt + 4,  NOTE_SNARE,    1.1f,  0.85f);
            s.perc(bt + 10, NOTE_BASEDRUM, 0.85f, 0.85f);
            s.perc(bt + 12, NOTE_SNARE,    1.1f,  0.85f);
            // Guitar power-chord punch on beat 1
            s.note(bt, NOTE_GUITAR, root.replace("1", "3").replace("2", "3"), 0.65f);
        }

        // Bars 0-1: Iconic Fate Motif #1 — (rest) G4-G4-G4-Eb4!
        s.note(2,  NOTE_BIT, "G4",  1.2f);
        s.note(4,  NOTE_BIT, "G4",  1.2f);
        s.note(6,  NOTE_BIT, "G4",  1.2f);
        s.note(8,  NOTE_BIT, "Eb4", 1.3f).note(8,  NOTE_HARP, "C4", 0.7f);
        s.note(16, NOTE_BIT, "Eb4", 1.0f);
        // Echo fill bar 1
        s.note(24, NOTE_BIT, "G4",  1.1f);
        s.note(26, NOTE_BIT, "G4",  1.1f);
        s.note(28, NOTE_BIT, "G4",  1.1f);
        s.note(30, NOTE_BIT, "Eb4", 1.15f);

        // Bars 2-3: Iconic Fate Motif #2 — (rest) F4-F4-F4-D4!
        s.note(34, NOTE_BIT, "F4",  1.2f);
        s.note(36, NOTE_BIT, "F4",  1.2f);
        s.note(38, NOTE_BIT, "F4",  1.2f);
        s.note(40, NOTE_BIT, "D4",  1.3f).note(40, NOTE_HARP, "B3", 0.7f);
        s.note(48, NOTE_BIT, "D4",  1.0f);
        s.note(56, NOTE_BIT, "F4",  1.1f);
        s.note(58, NOTE_BIT, "F4",  1.1f);
        s.note(60, NOTE_BIT, "F4",  1.1f);
        s.note(62, NOTE_BIT, "D4",  1.15f);

        // Bars 4-7: Beethoven Allegro Development Drive (Cm -> Fm -> G7 -> Cm)
        // Bar 4: (r) G-G-G-Eb | (r) G-G-G-Eb
        s.note(66, NOTE_BIT, "G4", 1.15f).note(68, NOTE_BIT, "G4", 1.15f).note(70, NOTE_BIT, "G4", 1.15f).note(72, NOTE_BIT, "Eb4", 1.25f);
        s.note(76, NOTE_BIT, "C4", 1.1f).note(78, NOTE_BIT, "Eb4", 1.1f);
        // Bar 5: (r) Ab-Ab-Ab-G | F-Eb
        s.note(82, NOTE_BIT, "Ab4", 1.2f).note(84, NOTE_BIT, "Ab4", 1.2f).note(86, NOTE_BIT, "Ab4", 1.2f).note(88, NOTE_BIT, "G4", 1.25f);
        s.note(92, NOTE_BIT, "F4", 1.1f).note(94, NOTE_BIT, "Eb4", 1.1f);
        // Bar 6: (r) C5-C5-C5-B4 | G4-B4
        s.note(98, NOTE_BIT, "C5", 1.2f).note(100, NOTE_BIT, "C5", 1.2f).note(102, NOTE_BIT, "C5", 1.2f).note(104, NOTE_BIT, "B4", 1.25f);
        s.note(108, NOTE_BIT, "G4", 1.15f).note(110, NOTE_BIT, "B4", 1.15f);
        // Bar 7: C5 accent + rapid funky rock run
        s.note(112, NOTE_BIT, "C5", 1.3f).note(116, NOTE_BIT, "G4", 1.1f).note(118, NOTE_BIT, "Eb4", 1.1f)
         .note(120, NOTE_BIT, "C4", 1.1f).note(122, NOTE_BIT, "Eb4", 1.1f).note(124, NOTE_BIT, "G4", 1.15f).note(126, NOTE_BIT, "C5", 1.2f);

        // Bars 8-11: High Dramatic Sequence (Eb5 -> D5 -> C5 -> climb!)
        // Bar 8
        s.note(130, NOTE_BIT, "G4", 1.15f).note(132, NOTE_BIT, "G4", 1.15f).note(134, NOTE_BIT, "G4", 1.15f).note(136, NOTE_BIT, "Eb5", 1.3f);
        s.note(140, NOTE_BIT, "D5", 1.15f).note(142, NOTE_BIT, "C5", 1.15f);
        // Bar 9
        s.note(146, NOTE_BIT, "D5", 1.2f).note(148, NOTE_BIT, "D5", 1.2f).note(150, NOTE_BIT, "D5", 1.2f).note(152, NOTE_BIT, "B4", 1.25f);
        s.note(156, NOTE_BIT, "G4", 1.15f).note(158, NOTE_BIT, "D5", 1.2f);
        // Bar 10
        s.note(162, NOTE_BIT, "F5", 1.2f).note(164, NOTE_BIT, "F5", 1.2f).note(166, NOTE_BIT, "F5", 1.2f).note(168, NOTE_BIT, "D5", 1.25f);
        s.note(172, NOTE_BIT, "B4", 1.15f).note(174, NOTE_BIT, "D5", 1.2f);
        // Bar 11: C5 climax & turnaround
        s.note(176, NOTE_BIT, "Eb5", 1.3f).note(180, NOTE_BIT, "D5", 1.2f).note(184, NOTE_BIT, "C5", 1.2f).note(188, NOTE_BIT, "Bb4", 1.15f);

        // Bars 12-15: Heroic Second Theme (Eb -> Ab -> Fm -> G7 turnaround to Fate motif)
        // Bar 12 (Eb)
        s.note(192, NOTE_BIT, "Bb4", 1.2f).note(196, NOTE_BIT, "Eb5", 1.25f).note(200, NOTE_BIT, "D5", 1.15f)
         .note(202, NOTE_BIT, "C5", 1.15f).note(204, NOTE_BIT, "Bb4", 1.2f);
        // Bar 13 (Ab)
        s.note(208, NOTE_BIT, "C5", 1.2f).note(212, NOTE_BIT, "Ab4", 1.2f).note(216, NOTE_BIT, "G4", 1.15f).note(220, NOTE_BIT, "F4", 1.15f);
        // Bar 14 (Fm)
        s.note(224, NOTE_BIT, "F4", 1.15f).note(226, NOTE_BIT, "G4", 1.15f).note(228, NOTE_BIT, "Ab4", 1.2f)
         .note(230, NOTE_BIT, "Bb4", 1.2f).note(232, NOTE_BIT, "C5", 1.25f).note(236, NOTE_BIT, "Ab4", 1.2f);
        // Bar 15 (G7 tension cadence back to Bar 0!)
        s.note(240, NOTE_BIT, "G4", 1.25f).note(244, NOTE_BIT, "B4", 1.25f).note(248, NOTE_BIT, "D5", 1.3f).note(252, NOTE_BIT, "B4", 1.2f);

        return s.build(256);
    }

    /**
     * Setoguchi Tokichi: March "Gunkan" (Warship March / 軍艦マーチ, C major)
     * 20 full bars in 4/4 (1 beat = 4 ticks, 1 bar = 16 ticks, total = 320 ticks = 16.0s):
     * Intro Fanfare (4 bars) + Theme A (8 bars) + Theme B (8 bars).
     */
    private static SlotSound buildFunkyGunkanMarch() {
        ScoreBuilder s = ScoreBuilder.create();

        // Marching percussion & bass across 20 bars
        String[] bassProg = {
                // Intro (4 bars)
                "C2", "G1", "C2", "G1", "G1", "D2", "G1", "G1",
                // Theme A (8 bars)
                "C2", "G1", "C2", "G1", "F2", "C2", "G1", "D2",
                "C2", "G1", "A1", "E2", "D2", "G1", "C2", "G1",
                // Theme B (8 bars)
                "C2", "G1", "G1", "D2", "F2", "C2", "G1", "D2",
                "C2", "E2", "F2", "D2", "G1", "G1", "C2", "C2"
        };
        for (int half = 0; half < bassProg.length; half++) {
            int t = half * 8;
            s.note(t,     NOTE_BASS, bassProg[half], 0.9f).perc(t,     NOTE_BASEDRUM, 0.9f, 0.85f);
            s.perc(t + 4, NOTE_SNARE, 1.05f, 0.75f);
            s.perc(t + 6, NOTE_SNARE, 1.05f, 0.45f);
        }

        // --- Intro Fanfare (Bars 0-3, ticks 0..63) ---
        s.note(0,  NOTE_BIT, "G4", 1.2f).note(4,  NOTE_BIT, "C5", 1.2f).note(6,  NOTE_BIT, "C5", 1.15f)
         .note(8,  NOTE_BIT, "C5", 1.2f).note(12, NOTE_BIT, "G4", 1.15f).note(14, NOTE_BIT, "E4", 1.15f);
        s.note(16, NOTE_BIT, "G4", 1.2f).note(20, NOTE_BIT, "C5", 1.2f).note(22, NOTE_BIT, "C5", 1.15f)
         .note(24, NOTE_BIT, "C5", 1.25f).note(28, NOTE_BIT, "E5", 1.25f);
        s.note(32, NOTE_BIT, "D5", 1.2f).note(36, NOTE_BIT, "B4", 1.15f).note(38, NOTE_BIT, "G4", 1.15f)
         .note(40, NOTE_BIT, "A4", 1.15f).note(42, NOTE_BIT, "B4", 1.15f).note(44, NOTE_BIT, "C5", 1.2f).note(46, NOTE_BIT, "D5", 1.2f);
        s.note(48, NOTE_BIT, "E5", 1.3f).note(48, NOTE_HARP, "C5", 0.7f).note(56, NOTE_BIT, "G4", 1.2f);

        // --- Theme A: "Mamoru mo semuru mo kurogane no" (Bars 4-11, ticks 64..191) ---
        // Bar 4
        s.note(64, NOTE_BIT, "G4", 1.15f).note(66, NOTE_BIT, "C5", 1.25f).note(70, NOTE_BIT, "C5", 1.15f)
         .note(72, NOTE_BIT, "C5", 1.2f).note(76, NOTE_BIT, "E5", 1.25f).note(78, NOTE_BIT, "D5", 1.2f);
        // Bar 5
        s.note(80, NOTE_BIT, "C5", 1.25f).note(84, NOTE_BIT, "A4", 1.15f).note(86, NOTE_BIT, "G4", 1.15f)
         .note(88, NOTE_BIT, "G4", 1.2f);
        // Bar 6
        s.note(96, NOTE_BIT, "A4", 1.2f).note(100, NOTE_BIT, "C5", 1.2f).note(102, NOTE_BIT, "A4", 1.15f)
         .note(104, NOTE_BIT, "G4", 1.2f).note(108, NOTE_BIT, "E4", 1.15f).note(110, NOTE_BIT, "G4", 1.15f);
        // Bar 7
        s.note(112, NOTE_BIT, "D4", 1.15f).note(116, NOTE_BIT, "G4", 1.2f).note(118, NOTE_BIT, "A4", 1.2f)
         .note(120, NOTE_BIT, "G4", 1.2f);
        // Bar 8
        s.note(128, NOTE_BIT, "G4", 1.15f).note(130, NOTE_BIT, "C5", 1.25f).note(134, NOTE_BIT, "C5", 1.15f)
         .note(136, NOTE_BIT, "C5", 1.2f).note(140, NOTE_BIT, "E5", 1.25f).note(142, NOTE_BIT, "D5", 1.2f);
        // Bar 9
        s.note(144, NOTE_BIT, "C5", 1.25f).note(148, NOTE_BIT, "E5", 1.25f).note(150, NOTE_BIT, "D5", 1.2f)
         .note(152, NOTE_BIT, "C5", 1.25f);
        // Bar 10
        s.note(160, NOTE_BIT, "D5", 1.2f).note(164, NOTE_BIT, "D5", 1.2f).note(166, NOTE_BIT, "E5", 1.25f)
         .note(168, NOTE_BIT, "D5", 1.2f).note(172, NOTE_BIT, "B4", 1.15f).note(174, NOTE_BIT, "G4", 1.15f);
        // Bar 11
        s.note(176, NOTE_BIT, "C5", 1.3f).note(176, NOTE_HARP, "E4", 0.7f).note(176, NOTE_HARP, "G4", 0.7f);

        // --- Theme B: "Magane no sono fune Hinomoto ni" (Bars 12-19, ticks 192..319) ---
        // Bar 12
        s.note(192, NOTE_BIT, "E5", 1.25f).note(196, NOTE_BIT, "E5", 1.2f).note(198, NOTE_BIT, "D5", 1.15f)
         .note(200, NOTE_BIT, "C5", 1.2f).note(204, NOTE_BIT, "E5", 1.25f);
        // Bar 13
        s.note(208, NOTE_BIT, "D5", 1.25f).note(212, NOTE_BIT, "D5", 1.2f).note(214, NOTE_BIT, "C5", 1.15f)
         .note(216, NOTE_BIT, "B4", 1.2f);
        // Bar 14
        s.note(224, NOTE_BIT, "C5", 1.25f).note(228, NOTE_BIT, "C5", 1.2f).note(230, NOTE_BIT, "B4", 1.15f)
         .note(232, NOTE_BIT, "A4", 1.2f).note(236, NOTE_BIT, "C5", 1.25f);
        // Bar 15
        s.note(240, NOTE_BIT, "B4", 1.2f).note(244, NOTE_BIT, "A4", 1.2f).note(248, NOTE_BIT, "G4", 1.25f);
        // Bar 16
        s.note(256, NOTE_BIT, "G4", 1.15f).note(258, NOTE_BIT, "C5", 1.25f).note(262, NOTE_BIT, "C5", 1.15f)
         .note(264, NOTE_BIT, "D5", 1.2f).note(268, NOTE_BIT, "E5", 1.25f);
        // Bar 17
        s.note(272, NOTE_BIT, "F5", 1.3f).note(276, NOTE_BIT, "E5", 1.2f).note(278, NOTE_BIT, "D5", 1.2f)
         .note(280, NOTE_BIT, "C5", 1.25f);
        // Bar 18
        s.note(288, NOTE_BIT, "D5", 1.25f).note(292, NOTE_BIT, "E5", 1.25f).note(294, NOTE_BIT, "D5", 1.2f)
         .note(296, NOTE_BIT, "B4", 1.2f).note(300, NOTE_BIT, "G4", 1.2f);
        // Bar 19: Grand March Finale
        s.note(304, NOTE_BIT, "C5", 1.3f).note(304, NOTE_HARP, "E4", 0.75f).note(304, NOTE_HARP, "G4", 0.75f)
         .note(312, NOTE_BIT, "C5", 1.3f);

        return s.build(320);
    }

    /**
     * Chopin: Minute Waltz Op. 64 No. 1 (Marokichi Ver., D major, 3/4 time)
     * 24 full bars of 3/4 (1 beat = 4 ticks, 1 bar = 12 ticks, total = 288 ticks = 14.4s).
     */
    private static SlotSound buildFunkyMinuteWaltz() {
        ScoreBuilder s = ScoreBuilder.create();

        // Bars 0-3 (ticks 0..47): Iconic puppy-chasing-tail spinning intro (A4-G#4-A4-C#5-B4...)
        String[] intro = {
                "A4", "G#4", "A4", "C#5", "B4", "A4",
                "G#4", "A4", "C#5", "B4", "A4", "G#4",
                "A4", "C#5", "B4", "A4", "G#4", "A4",
                "C#5", "B4", "A4", "G#4", "A4", "B4"
        };
        for (int i = 0; i < intro.length; i++) {
            s.note(i * 2, NOTE_PLING, intro[i], 1.05f);
        }

        // Waltz Oom-Pah-Pah accompaniment for Bars 4-23 (ticks 48..287)
        String[][] waltzAcc = {
                // Bars 4-11 (Theme A)
                {"D2", "F#4", "A4"}, {"D2", "F#4", "A4"},
                {"A1", "G4",  "C#5"}, {"A1", "G4",  "C#5"},
                {"D2", "F#4", "A4"}, {"B1", "F#4", "B4"},
                {"E2", "G4",  "B4"}, {"D2", "F#4", "A4"},
                // Bars 12-19 (Theme A')
                {"D2", "F#4", "A4"}, {"D2", "F#4", "A4"},
                {"A1", "G4",  "C#5"}, {"A1", "G4",  "C#5"},
                {"G1", "G4",  "B4"}, {"D2", "F#4", "A4"},
                {"A1", "G4",  "C#5"}, {"D2", "F#4", "A4"},
                // Bars 20-23 (Cadence)
                {"G1", "G4",  "B4"}, {"D2", "F#4", "A4"},
                {"A1", "G4",  "C#5"}, {"D2", "F#4", "A4"}
        };
        for (int i = 0; i < waltzAcc.length; i++) {
            int bt = (4 + i) * 12;
            s.note(bt,     NOTE_BASS, waltzAcc[i][0], 0.85f);
            s.note(bt + 4, NOTE_HARP, waltzAcc[i][1], 0.45f).note(bt + 4, NOTE_HARP, waltzAcc[i][2], 0.4f);
            s.note(bt + 8, NOTE_HARP, waltzAcc[i][1], 0.45f).note(bt + 8, NOTE_HARP, waltzAcc[i][2], 0.4f);
        }

        // Bars 4-11 (ticks 48..143): Main Waltz Theme A
        String[][] themeA = {
                {"A4",  null, "D5",  "C#5", "B4",  "A4"},
                {"F#4", null, "D5",  "C#5", "B4",  "A4"},
                {"G4",  null, "E5",  "D5",  "C#5", "B4"},
                {"A4",  null, "E5",  "D5",  "C#5", "B4"},
                {"A4",  null, "F#5", "E5",  "D5",  "C#5"},
                {"B4",  null, "D5",  "C#5", "B4",  "A4"},
                {"G4",  null, "B4",  "A4",  "G4",  "F#4"},
                {"E4",  null, "A4",  null,  "D5",  null}
        };
        for (int b = 0; b < themeA.length; b++) {
            int bt = (4 + b) * 12;
            for (int e = 0; e < 6; e++) {
                if (themeA[b][e] != null) {
                    s.note(bt + e * 2, NOTE_PLING, themeA[b][e], (e == 0) ? 1.15f : 1.05f);
                }
            }
        }

        // Bars 12-19 (ticks 144..239): Sparkling Theme A'
        String[][] themeA2 = {
                {"A4",  "G#4", "A4",  "D5",  "C#5", "B4"},
                {"A4",  "F#4", "A4",  "D5",  "C#5", "B4"},
                {"G4",  "F#4", "G4",  "E5",  "D5",  "C#5"},
                {"B4",  "A4",  "G4",  "F#4", "E4",  "G4"},
                {"B4",  null,  "D5",  "E5",  "F#5", "D5"},
                {"A4",  null,  "D5",  "E5",  "F#5", "D5"},
                {"E5",  "D5",  "C#5", "B4",  "A4",  "G4"},
                {"F#4", null,  null,  null,  "A4",  null}
        };
        for (int b = 0; b < themeA2.length; b++) {
            int bt = (12 + b) * 12;
            for (int e = 0; e < 6; e++) {
                if (themeA2[b][e] != null) {
                    s.note(bt + e * 2, NOTE_PLING, themeA2[b][e], (e == 0) ? 1.15f : 1.05f);
                }
            }
        }

        // Bars 20-23 (ticks 240..287): Bright Waltz Cadence
        s.note(240, NOTE_PLING, "B4",  1.15f).note(244, NOTE_PLING, "D5", 1.15f).note(248, NOTE_PLING, "B4", 1.1f);
        s.note(252, NOTE_PLING, "A4",  1.15f).note(256, NOTE_PLING, "F#4", 1.1f).note(260, NOTE_PLING, "D4", 1.05f);
        s.note(264, NOTE_PLING, "E4",  1.15f).note(268, NOTE_PLING, "G4", 1.15f).note(272, NOTE_PLING, "C#5", 1.2f);
        s.note(276, NOTE_PLING, "D5",  1.25f).note(276, NOTE_HARP, "A4", 0.7f);

        return s.build(288);
    }


    private static SlotSound buildMyIllusionBigEnd() {
        // Warm, graceful My Illusion style music-box/chime ending jingle (G major, 44 ticks = 2.2s)
        ScoreBuilder s = ScoreBuilder.create();
        String[] mel = {"D5", "B4", "G4", "A4", "B4", "C5", "D5", "B4", "G4"};
        int[] t =      {0,    3,    6,    9,    12,   15,   18,   22,   28};
        for (int i = 0; i < mel.length; i++) {
            s.note(t[i], NOTE_PLING, mel[i], 1.1f);
            s.note(t[i], NOTE_HARP, mel[i], 0.5f);
        }
        s.note(0,  NOTE_BASS, "G2", 0.85f);
        s.note(9,  NOTE_BASS, "D2", 0.8f);
        s.note(15, NOTE_BASS, "C2", 0.85f);
        s.note(22, NOTE_BASS, "D2", 0.85f);
        // Gentle sparkling final G major cadence
        s.note(28, NOTE_BASS, "G2", 0.95f)
         .note(28, NOTE_HARP, "B4", 0.65f)
         .note(28, NOTE_HARP, "D5", 0.65f)
         .note(28, NOTE_BELL, "G5", 0.95f)
         .note(31, NOTE_CHIME, "B5", 0.7f)
         .note(34, NOTE_CHIME, "D6", 0.75f);
        return s.build(44);
    }

    private static SlotSound buildFunkyBigEnd() {
        // Punchy Funky Illusion 2 synth-rock ending jingle (C major, 44 ticks = 2.2s)
        ScoreBuilder s = ScoreBuilder.create();
        String[] mel = {"G4", "A4", "B4", "C5", "D5", "E5", "C5", "G4", "C5"};
        int[] t =      {0,    2,    4,    6,    10,   14,   18,   22,   28};
        for (int i = 0; i < mel.length; i++) {
            s.note(t[i], NOTE_BIT, mel[i], 1.15f);
        }
        s.note(0,  NOTE_BASS, "G1", 0.9f).perc(0,  NOTE_SNARE, 1.05f, 0.75f);
        s.note(6,  NOTE_BASS, "C2", 0.95f).perc(6,  NOTE_BASEDRUM, 0.9f, 0.9f);
        s.note(14, NOTE_BASS, "F2", 0.95f).perc(14, NOTE_SNARE, 1.1f, 0.8f);
        s.note(22, NOTE_BASS, "G1", 0.95f).perc(22, NOTE_SNARE, 1.15f, 0.85f);
        // Final rock power-chord punch
        s.note(28, NOTE_BASS,   "C2", 1.1f)
         .note(28, NOTE_GUITAR, "C3", 0.85f)
         .note(28, NOTE_BIT,    "E5", 1.15f)
         .note(28, NOTE_BELL,   "G5", 0.95f)
         .perc(28, NOTE_BASEDRUM, 0.85f, 1.0f)
         .perc(28, NOTE_SNARE,    1.2f,  0.9f);
        return s.build(44);
    }

    // =========================================================================
    // Note-Name Pitch Engine & Multi-Track Score Builder
    // =========================================================================

    static float notePitch(Key instrument, String noteName) {
        int midi = parseMidiNote(noteName);
        int baseMidi = instrumentBaseMidi(instrument);
        int clicks = midi - baseMidi;
        if (clicks < 0 || clicks > 24) {
            throw new IllegalArgumentException("Note " + noteName + " (MIDI " + midi + ") out of NoteBlock range for "
                    + instrument.asString() + " (base MIDI " + baseMidi + ", clicks=" + clicks + ")");
        }
        return (float) Math.pow(2.0, (clicks - 12) / 12.0);
    }

    private static int instrumentBaseMidi(Key instrument) {
        if (NOTE_BASS.equals(instrument) || NOTE_DIDGERIDOO.equals(instrument)) {
            return 30; // F#1 .. F#3
        }
        if (NOTE_GUITAR.equals(instrument)) {
            return 42; // F#2 .. F#4
        }
        if (NOTE_FLUTE.equals(instrument)) {
            return 66; // F#4 .. F#6
        }
        if (NOTE_BELL.equals(instrument) || NOTE_CHIME.equals(instrument)) {
            return 78; // F#5 .. F#7
        }
        return 54; // F#3 .. F#5 (PLING, HARP, BIT, etc.)
    }

    private static int parseMidiNote(String noteName) {
        if (noteName == null || noteName.length() < 2) {
            throw new IllegalArgumentException("Invalid note name: " + noteName);
        }
        int base = switch (Character.toUpperCase(noteName.charAt(0))) {
            case 'C' -> 0;
            case 'D' -> 2;
            case 'E' -> 4;
            case 'F' -> 5;
            case 'G' -> 7;
            case 'A' -> 9;
            case 'B' -> 11;
            default -> throw new IllegalArgumentException("Invalid note letter: " + noteName);
        };
        int idx = 1;
        int accidental = 0;
        if (idx < noteName.length()) {
            char acc = noteName.charAt(idx);
            if (acc == '#') {
                accidental = 1;
                idx++;
            } else if (acc == 'b') {
                accidental = -1;
                idx++;
            }
        }
        int octave = Integer.parseInt(noteName.substring(idx));
        return (octave + 1) * 12 + base + accidental;
    }

    private static final class ScoreBuilder {
        private record TimedNote(int tick, int order, Key instrument, float pitch, float volume) {}

        private final List<TimedNote> events = new ArrayList<>();
        private int seq = 0;

        static ScoreBuilder create() {
            return new ScoreBuilder();
        }

        ScoreBuilder note(int tick, Key instrument, String noteName, float volume) {
            if (tick < 0) {
                throw new IllegalArgumentException("Negative tick: " + tick);
            }
            events.add(new TimedNote(tick, seq++, instrument, notePitch(instrument, noteName), volume));
            return this;
        }

        ScoreBuilder perc(int tick, Key instrument, float pitch, float volume) {
            if (tick < 0) {
                throw new IllegalArgumentException("Negative tick: " + tick);
            }
            events.add(new TimedNote(tick, seq++, instrument, pitch, volume));
            return this;
        }

        SlotSound build(int totalDurationTicks) {
            events.sort(Comparator.comparingInt(TimedNote::tick).thenComparingInt(TimedNote::order));
            List<Note> out = new ArrayList<>(events.size());
            int prevTick = 0;
            for (TimedNote ev : events) {
                int delta = ev.tick() - prevTick;
                out.add(new Note(ev.instrument(), ev.pitch(), delta, ev.volume()));
                prevTick = ev.tick();
            }
            return new SlotSound(out, Math.max(prevTick, totalDurationTicks), true);
        }
    }

    private final List<Note> notes;
    private final int totalDurationTicks;
    private final boolean exactLoopDuration;

    private static SlotSound buildMiningDeepslateRushBgm() {
        ScoreBuilder sb = ScoreBuilder.create();
        String[] mel = {"D4", "F4", "A4", "G4", "F4", "E4", "D4", "A3",
                        "F4", "A4", "C5", "A4", "G4", "F4", "E4", "A4"};
        String[] bass = {"D2", "D2", "A2", "A2", "F2", "F2", "G2", "A2"};
        for (int i = 0; i < 16; i++) {
            int t = i * 4;
            sb.note(t, NOTE_BIT, mel[i], 0.85f);
            if (i % 2 == 0) {
                sb.note(t, NOTE_BASS, bass[i / 2], 0.8f);
                sb.perc(t, NOTE_BASEDRUM, 0.8f, 0.65f);
            } else {
                sb.perc(t, NOTE_HAT, 1.25f, 0.45f);
            }
        }
        return sb.build(64);
    }

    private static SlotSound buildMiningNetherLtBgm() {
        ScoreBuilder sb = ScoreBuilder.create();
        String[] mel = {"E4", "G4", "B4", "E5", "D5", "B4", "A4", "G4",
                        "E4", "A4", "C5", "E5", "D#5", "B4", "C5", "E5"};
        String[] bass = {"E2", "E2", "G2", "G2", "A2", "A2", "B2", "B2"};
        for (int i = 0; i < 16; i++) {
            int t = i * 3;
            sb.note(t, NOTE_PLING, mel[i], 0.95f);
            sb.note(t, NOTE_BIT, mel[i], 0.65f);
            if (i % 2 == 0) {
                sb.note(t, NOTE_BASS, bass[i / 2], 0.9f);
                sb.perc(t, NOTE_BASEDRUM, 0.85f, 0.8f);
            } else {
                sb.perc(t, NOTE_SNARE, 1.15f, 0.55f);
            }
        }
        return sb.build(48);
    }

    public SlotSound(List<Note> notes) {
        this(notes, notes.stream().mapToInt(Note::delayTicks).sum(), false);
    }

    private SlotSound(List<Note> notes, int totalDurationTicks, boolean exactLoopDuration) {
        this.notes = List.copyOf(notes);
        this.totalDurationTicks = totalDurationTicks;
        this.exactLoopDuration = exactLoopDuration;
    }

    List<Note> getNotes() {
        return notes;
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

        int baseDelay = Math.max(0, initialDelayTicks);
        int startTick = exactLoopDuration ? Math.max(1, baseDelay) : baseDelay;
        int cumulative = startTick;
        for (Note note : notes) {
            cumulative += note.delayTicks();
            int scheduledTick = exactLoopDuration ? cumulative : Math.max(1, cumulative);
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
            int endTick;
            if (exactLoopDuration) {
                int targetEnd = baseDelay == 0
                        ? startTick + totalDurationTicks - 1
                        : startTick + totalDurationTicks;
                endTick = Math.max(cumulative + 1, targetEnd);
            } else {
                endTick = Math.max(1, cumulative + 1);
            }
            scheduler.schedule(endTick, finishOnce);
        }
    }
}
