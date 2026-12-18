// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineContext;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotStats;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.sabafly.slotmachine.packet.VirtualOverlayDisplay;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBoardArt;
import net.sabafly.slotmachine.slot.pachinko.PachinkoEngine;
import net.sabafly.slotmachine.slot.pachinko.PachinkoScreenRenderer;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class MiningPachinkoTest {

    private static final class RecordingContext implements MachineContext {
        final List<SlotSound> playedSounds = new ArrayList<>();
        final List<SlotSound> startedBgms = new ArrayList<>();
        final List<String> particles = new ArrayList<>();
        final List<Double> particleForwards = new ArrayList<>();

        @Override
        public void playSound(SlotSound sound) {
            playedSounds.add(sound);
        }

        @Override
        public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {
            playedSounds.add(sound);
            if (onComplete != null) onComplete.run();
        }

        @Override
        public void playPlayerSound(Key soundKey, float volume, float pitch) {
        }

        @Override
        public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
            startedBgms.add(loopSound);
        }

        @Override
        public void requestLend() {
        }

        @Override
        public void requestCashout() {
        }

        @Override
        public void requestWithdraw() {
        }

        @Override
        public void spawnParticle(String particleKey, double rightOffset, double upOffset, double forwardOffset, int count, double spread, double speed) {
            particles.add(particleKey);
            particleForwards.add(forwardOffset);
        }
    }

    private MiningPachinkoEngine newEngine() {
        MiningPachinkoState state = new MiningPachinkoState();
        state.coin = 250;
        state.lockedBallsPerMedal = 5;
        return new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID,
                3,
                state,
                new SlotStats(),
                () -> 5
        );
    }

    @Test
    void specProbabilitiesAndDistributionsMatchLightMiddleLtDesign() {
        Random rng = new Random(42L);

        // 1. Deepslate RUSH: 30-spin ST at 1/26 (~69.2% continuation) + 70% Gold / 30% Diamond
        int deepTrials = 4000;
        int deepContinues = 0;
        int goldCount = 0;
        int diamondCount = 0;
        for (int t = 0; t < deepTrials; t++) {
            for (int s = 0; s < MiningPachinkoSpec.DEEPSLATE_ST_SPINS; s++) {
                MiningPachinkoSpec.SpinResult r = MiningPachinkoSpec.drawSpin(rng, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH);
                if (r.jackpot()) {
                    deepContinues++;
                    if (r.bonusType() == MiningPachinkoSpec.BonusType.GOLD_RUSH_6R) {
                        goldCount++;
                        assertEquals(6, r.rounds());
                        assertEquals(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, r.nextMode());
                    } else if (r.bonusType() == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R) {
                        diamondCount++;
                        assertEquals(10, r.rounds());
                        assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, r.nextMode());
                    } else {
                        fail("Unexpected Deepslate bonus type: " + r.bonusType());
                    }
                    break;
                }
            }
        }
        double deepRate = (double) deepContinues / deepTrials;
        assertTrue(deepRate > 0.64 && deepRate < 0.72, "Deepslate continuation rate out of expected range: " + deepRate);
        double diamondShare = (double) diamondCount / (goldCount + diamondCount);
        assertTrue(diamondShare > 0.23 && diamondShare < 0.31, "Diamond Rush share out of expected range: " + diamondShare);

        // 2. Nether LT: 50-spin ST at 1/24 (~88.1% continuation), ALL 10R
        int ltTrials = 4000;
        int ltContinues = 0;
        for (int t = 0; t < ltTrials; t++) {
            for (int s = 0; s < MiningPachinkoSpec.NETHER_LT_ST_SPINS; s++) {
                MiningPachinkoSpec.SpinResult r = MiningPachinkoSpec.drawSpin(rng, MiningPachinkoSpec.Mode.NETHER_LT);
                if (r.jackpot()) {
                    ltContinues++;
                    assertEquals(MiningPachinkoSpec.BonusType.NETHER_LT_10R, r.bonusType());
                    assertEquals(10, r.rounds());
                    assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, r.nextMode());
                    break;
                }
            }
        }
        double ltRate = (double) ltContinues / ltTrials;
        assertTrue(ltRate > 0.84 && ltRate < 0.90, "Nether LT continuation rate out of expected range: " + ltRate);
    }

    @Test
    void sakibareTriggersOnPocketEntryAndPickaxeMechanismGlints() {
        MiningPachinkoEngine engine = newEngine();
        engine.setDebug(true);
        engine.setDebugForce(MiningPachinkoEngine.DebugForce.SAKIBARE_HIT);
        engine.setSettingId(6); // highest heso entry rate
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(123L);

        // Shoot left until a ball enters heso
        engine.handleSeatInput(false, false, true, ctx);
        boolean triggered = false;
        for (long tick = 0; tick < 600; tick++) {
            engine.tickWithRandom(tick, rng, ctx);
            if (ctx.playedSounds.contains(SlotSound.MINING_SAKIBARE)) {
                triggered = true;
                MiningPachinkoState snap = engine.getStateSnapshot();
                assertTrue(snap.sakibareFlashTicks > 0, "Sakibare flash should be active on pocket entry");
                List<OverlayItem> items = engine.getOverlayItems(tick);
                assertTrue(items.stream().anyMatch(i -> i.id().equals("pickaxe_mech") && i.glint()),
                        "3D pickaxe mechanism should glint on Sakibare");
                break;
            }
        }
        assertTrue(triggered, "Sakibare should trigger upon heso entry");
    }

    @Test
    void pseudo3AndDiamondRushPromoteToNetherLt() {
        MiningPachinkoEngine engine = newEngine();
        MiningPachinkoState s = engine.getStateSnapshot();
        assertEquals(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, s.mode);

        // Inject a forced DIAMOND_LT_10R reserve directly in DEEPSLATE_RUSH via JSON state
        MiningPachinkoState seeded = new MiningPachinkoState();
        seeded.coin = 250;
        seeded.lockedBallsPerMedal = 5;
        seeded.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        seeded.stRemaining = 25;
        seeded.depthY = -42;
        seeded.denchuReserves.add(new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R,
                MiningPachinkoStaging.ReserveColor.RAINBOW, true, 3,
                MiningPachinkoSpec.PickaxeTier.NETHERITE, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                true, false, 7, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
        ));

        MiningPachinkoEngine rushEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, seeded, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(7L);

        int pseudoCountSeen = 0;
        Set<MiningPachinkoState.Phase> visited = EnumSet.noneOf(MiningPachinkoState.Phase.class);
        MiningPachinkoState.Phase prev = MiningPachinkoState.Phase.IDLE;

        for (long tick = 0; tick < 2500; tick++) {
            rushEngine.tickWithRandom(tick, rng, ctx);
            MiningPachinkoState cur = rushEngine.getStateSnapshot();
            visited.add(cur.phase);
            if (cur.phase == MiningPachinkoState.Phase.PSEUDO_CONTINUE && prev != MiningPachinkoState.Phase.PSEUDO_CONTINUE) {
                pseudoCountSeen++;
            }
            if (cur.phase == MiningPachinkoState.Phase.PUSH_CHANCE) {
                // Click push button
                rushEngine.handleClick(45, 65, false, tick * 50, ctx);
            }
            prev = cur.phase;
            if (cur.mode == MiningPachinkoSpec.Mode.NETHER_LT && cur.phase == MiningPachinkoState.Phase.IDLE) {
                break;
            }
        }

        MiningPachinkoState end = rushEngine.getStateSnapshot();
        assertEquals(3, pseudoCountSeen, "Should step through all 3 pseudo-continuous steps");
        assertTrue(visited.contains(MiningPachinkoState.Phase.STRUCTURE_SP), "Should visit STRUCTURE_SP");
        assertTrue(visited.contains(MiningPachinkoState.Phase.BONUS_JUDGE), "Should visit BONUS_JUDGE");
        assertTrue(visited.contains(MiningPachinkoState.Phase.LT_PROMOTE), "Should visit LT_PROMOTE");
        assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, end.mode, "Should promote to NETHER_LT");
        assertEquals(MiningPachinkoSpec.NETHER_LT_ST_SPINS, end.stRemaining);
        assertTrue(ctx.startedBgms.contains(SlotSound.MINING_NETHER_LT_BGM), "Should start Nether LT BGM");
    }

    @Test
    void tntExplosionRevivalTurnsMissIntoJackpot() {
        MiningPachinkoState seeded = new MiningPachinkoState();
        seeded.coin = 250;
        seeded.lockedBallsPerMedal = 5;
        seeded.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R,
                MiningPachinkoStaging.ReserveColor.RED, false, 1,
                MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE,
                MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.DIAMOND,
                false, true, 7, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
        ));

        MiningPachinkoEngine engine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, seeded, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(99L);

        boolean sawTntOverlay = false;
        boolean sawTntPhase = false;
        for (long tick = 0; tick < 1500; tick++) {
            engine.tickWithRandom(tick, rng, ctx);
            MiningPachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == MiningPachinkoState.Phase.TNT_REVIVAL) {
                sawTntPhase = true;
                if (engine.getOverlayItems(tick).stream().anyMatch(i -> i.id().equals("tnt_revival"))) {
                    sawTntOverlay = true;
                }
            }
            if (cur.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH && cur.phase == MiningPachinkoState.Phase.IDLE) {
                break;
            }
        }

        MiningPachinkoState end = engine.getStateSnapshot();
        assertTrue(sawTntPhase, "Should enter TNT_REVIVAL phase");
        assertTrue(sawTntOverlay, "Should display 3D TNT overlay item before explosion");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_TNT_EXPLODE), "Should play TNT explosion sound");
        assertTrue(ctx.particles.contains("explosion_emitter"), "Should spawn explosion particles");
        assertEquals(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, end.mode, "Should enter DEEPSLATE_RUSH after revival jackpot");
    }

    @Test
    void rushResultTntRevivalRescuesEndingRush() {
        MiningPachinkoState seeded = new MiningPachinkoState();
        seeded.coin = 250;
        seeded.lockedBallsPerMedal = 5;
        seeded.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        seeded.stRemaining = 1;
        seeded.rushStreak = 2;
        seeded.denchuReserves.add(new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                MiningPachinkoSpec.PickaxeTier.IRON, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                false, false, 3, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
        ));

        MiningPachinkoEngine engine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, seeded, new SlotStats(), () -> 5
        );
        engine.setDebug(true);
        engine.setDebugForce(MiningPachinkoEngine.DebugForce.RESULT_TNT_REVIVAL);

        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(11L);
        boolean sawResult = false;
        boolean sawTnt = false;
        for (long tick = 0; tick < 2500; tick++) {
            engine.tickWithRandom(tick, rng, ctx);
            MiningPachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == MiningPachinkoState.Phase.RUSH_RESULT) sawResult = true;
            if (cur.phase == MiningPachinkoState.Phase.TNT_REVIVAL) sawTnt = true;
            if (cur.mode == MiningPachinkoSpec.Mode.NETHER_LT && cur.phase == MiningPachinkoState.Phase.IDLE) {
                break;
            }
        }

        assertTrue(sawResult, "Should enter RUSH_RESULT first");
        assertTrue(sawTnt, "Should trigger TNT revival from RUSH_RESULT");
        assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, engine.getStateSnapshot().mode,
                "Deepslate result TNT revival should upgrade to NETHER_LT");
    }

    @Test
    void stateJsonRoundTripAndAllPhasesRenderCleanly() {
        MiningPachinkoState original = new MiningPachinkoState();
        original.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        original.stRemaining = 18;
        original.depthY = -48;
        original.activeBiome = MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE;
        original.biomeRemainingSpins = 3;
        original.currentPickaxe = MiningPachinkoSpec.PickaxeTier.DIAMOND;

        String json = original.toJson();
        MiningPachinkoState restored = MiningPachinkoState.fromJson(json);
        assertEquals(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, restored.mode);
        assertEquals(18, restored.stRemaining);
        assertEquals(-48, restored.depthY);
        assertEquals(MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE, restored.activeBiome);
        assertEquals(MiningPachinkoSpec.PickaxeTier.DIAMOND, restored.currentPickaxe);

        // Corrupted JSON falls back cleanly
        assertNotNull(MiningPachinkoState.fromJson("{broken"));

        // Render every mode x phase without throwing
        MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();
        for (MiningPachinkoSpec.Mode mode : MiningPachinkoSpec.Mode.values()) {
            for (MiningPachinkoState.Phase phase : MiningPachinkoState.Phase.values()) {
                MiningPachinkoState st = new MiningPachinkoState();
                st.mode = mode;
                st.phase = phase;
                st.phaseTicks = 22;
                st.currentStructure = MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
                st.activeBiome = MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE;
                st.biomeRemainingSpins = 2;
                st.sakibareFlashTicks = 15;
                st.tntExplosionFlashTicks = 10;
                st.jackpotBonusType = MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
                MiningPachinkoEngine eng = new MiningPachinkoEngine(
                        MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
                );
                byte[] bytes = assertDoesNotThrow(() -> renderer.render(eng, 42L, -1, -1));
                assertEquals(128 * 128, bytes.length);
                assertFalse(eng.getOverlayItems(42L).isEmpty(), "Pickaxe 3D overlay should always be present");
            }
        }
    }

    @Test
    void sakibareAndPseudo3ReliabilitiesMatchBalancedTargets() {
        Random rng = new Random(2026L);
        int spins = 250_000;
        int sakibareTotal = 0, sakibareWins = 0;
        int pseudo3Total = 0, pseudo3Wins = 0;
        int redTotal = 0, redWins = 0;
        int goldTotal = 0, goldWins = 0;
        int rainbowTotal = 0, rainbowWins = 0;
        int cdZeroTotal = 0, cdZeroWins = 0;
        int rewriteTotal = 0, rewriteWins = 0;
        int multiLineTotal = 0, multiLineWins = 0;
        int pFlashTotal = 0, pFlashWins = 0;
        int stack2Total = 0, stack2Wins = 0;
        int stack3Total = 0, stack3Wins = 0;

        for (int i = 0; i < spins; i++) {
            MiningPachinkoSpec.SpinResult res = MiningPachinkoSpec.drawSpin(rng, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL);
            MiningPachinkoStaging.ReserveEntry entry = MiningPachinkoStaging.buildReserveEntry(
                    rng, res, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
            );
            if (entry.sakibare()) {
                sakibareTotal++;
                if (entry.jackpot()) sakibareWins++;
            }
            if (entry.pseudoCount() == 3) {
                pseudo3Total++;
                if (entry.jackpot()) pseudo3Wins++;
            }
            if (entry.color() == MiningPachinkoStaging.ReserveColor.RED) {
                redTotal++;
                if (entry.jackpot()) redWins++;
            } else if (entry.color() == MiningPachinkoStaging.ReserveColor.GOLD) {
                goldTotal++;
                if (entry.jackpot()) goldWins++;
            } else if (entry.color() == MiningPachinkoStaging.ReserveColor.RAINBOW) {
                rainbowTotal++;
                if (entry.jackpot()) rainbowWins++;
            }
            if (entry.countdown() && entry.countdownZero()) {
                cdZeroTotal++;
                if (entry.jackpot()) cdZeroWins++;
            }
            if (entry.digitRewriteToSeven()) {
                rewriteTotal++;
                if (entry.jackpot()) rewriteWins++;
            }
            if (entry.multiLineUpgrade()) {
                multiLineTotal++;
                if (entry.jackpot()) multiLineWins++;
            }
            if (entry.pFlash()) {
                pFlashTotal++;
                if (entry.jackpot()) pFlashWins++;
            }
            int cues = entry.hotCueCount();
            if (cues >= 2) {
                stack2Total++;
                if (entry.jackpot()) stack2Wins++;
            }
            if (cues >= 3) {
                stack3Total++;
                if (entry.jackpot()) stack3Wins++;
            }
        }

        double sakibareRel = (double) sakibareWins / sakibareTotal;
        double pseudo3Rel = (double) pseudo3Wins / pseudo3Total;
        double redRel = (double) redWins / redTotal;
        double goldRel = (double) goldWins / goldTotal;
        double cdZeroRel = (double) cdZeroWins / cdZeroTotal;
        double rewriteRel = (double) rewriteWins / rewriteTotal;
        double multiLineRel = (double) multiLineWins / multiLineTotal;
        double stack2Rel = (double) stack2Wins / stack2Total;
        double stack3Rel = (double) stack3Wins / stack3Total;

        assertTrue(sakibareRel > 0.48 && sakibareRel < 0.64,
                "Sakibare reliability should be ~55% (actual: " + sakibareRel + ")");
        assertTrue(pseudo3Rel > 0.43 && pseudo3Rel < 0.60,
                "Pseudo-3 reliability should be ~50% (actual: " + pseudo3Rel + ")");
        assertTrue(redRel > 0.36 && redRel < 0.56,
                "Red reserve reliability should be ~45% (actual: " + redRel + ")");
        assertTrue(goldRel > 0.65 && goldRel < 0.86,
                "Gold reserve reliability should be ~75% (actual: " + goldRel + ")");
        assertTrue(rainbowTotal > 0 && rainbowWins == rainbowTotal,
                "Rainbow reserve must be 100% jackpot guarantee");
        assertTrue(cdZeroRel > 0.60 && cdZeroRel < 0.82,
                "Countdown 0 reliability should be ~70% (actual: " + cdZeroRel + ")");
        assertTrue(rewriteRel > 0.65 && rewriteRel < 0.90,
                "7-rewrite reliability should be ~75-85% (actual: " + rewriteRel + ")");
        assertTrue(multiLineRel > 0.62 && multiLineRel < 0.88,
                "Multi-line upgrade reliability should be ~70-85% (actual: " + multiLineRel + ")");
        assertTrue(pFlashTotal > 0 && pFlashWins == pFlashTotal,
                "P-Flash must be 100% jackpot guarantee");
        assertTrue(stack2Rel > 0.78,
                "2+ stacked hot cues reliability should be >= 78% (actual: " + stack2Rel + ")");
        assertTrue(stack3Rel > 0.93,
                "3+ stacked hot cues reliability should be >= 93% (actual: " + stack3Rel + ")");
        assertEquals(15, MiningPachinkoSpec.ATTACKER_PAYOUT);
        assertEquals(10, MiningPachinkoSpec.ATTACKER_BALLS_PER_ROUND);
        assertEquals(3, MiningPachinkoSpec.NORMAL_ROUNDS);
    }

    @Test
    void reviewFixesProtectLtDemotionStConsumptionStatsAndSnapshot() {
        // 1. Old Deepslate Gold Rush reserve digested inside NETHER_LT upgrades to NETHER_LT_10R (no demotion)
        MiningPachinkoState ltState = new MiningPachinkoState();
        ltState.coin = 250;
        ltState.lockedBallsPerMedal = 5;
        ltState.mode = MiningPachinkoSpec.Mode.NETHER_LT;
        ltState.stRemaining = 10;
        ltState.denchuReserves.add(new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.GOLD_RUSH_6R,
                MiningPachinkoStaging.ReserveColor.GOLD, false, 1,
                MiningPachinkoSpec.PickaxeTier.GOLDEN, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.GOLD,
                false, false, 5, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
        ));
        MiningPachinkoEngine ltEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, ltState, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(101L);
        for (long t = 0; t < 2500; t++) {
            ltEngine.tickWithRandom(t, rng, ctx);
            MiningPachinkoState cur = ltEngine.getStateSnapshot();
            if (cur.phase == MiningPachinkoState.Phase.IDLE && cur.denchuReserves.isEmpty()) {
                break;
            }
        }
        assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, ltEngine.getStateSnapshot().mode,
                "Old Gold Rush reserve should not demote NETHER_LT");
        assertTrue(ltEngine.getStatsSnapshot().totalBonusPayOut > 0,
                "Jackpot round payout should increment stats.totalBonusPayOut");

        // 2. Heso miss reserve does not consume ST remaining spins
        MiningPachinkoState hesoStState = new MiningPachinkoState();
        hesoStState.coin = 250;
        hesoStState.lockedBallsPerMedal = 5;
        hesoStState.mode = MiningPachinkoSpec.Mode.NETHER_LT;
        hesoStState.stRemaining = 1;
        hesoStState.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
        ));
        MiningPachinkoEngine hesoEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, hesoStState, new SlotStats(), () -> 5
        );
        for (long t = 0; t < 300; t++) {
            hesoEngine.tickWithRandom(t, rng, ctx);
        }
        assertEquals(MiningPachinkoSpec.Mode.NETHER_LT, hesoEngine.getStateSnapshot().mode);
        assertEquals(1, hesoEngine.getStateSnapshot().stRemaining,
                "Heso miss should not consume ST spins");

        // 3. cancelPlay during RUSH_RESULT finishes ended RUSH cleanly
        MiningPachinkoState resState = new MiningPachinkoState();
        resState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        resState.stRemaining = 0;
        resState.rushStreak = 3;
        resState.phase = MiningPachinkoState.Phase.RUSH_RESULT;
        MiningPachinkoEngine resEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, resState, new SlotStats(), () -> 5
        );
        resEngine.cancelPlay();
        assertEquals(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, resEngine.getStateSnapshot().mode);
        assertEquals(0, resEngine.getStateSnapshot().rushStreak);

        // 4. snapshot() preserves in-flight balls without mutating active coin; needsHighFrameRate is false
        MiningPachinkoEngine flightEngine = newEngine();
        assertFalse(flightEngine.needsHighFrameRate());
        flightEngine.handleSeatInput(false, false, true, ctx);
        flightEngine.tickWithRandom(0L, rng, ctx); // launches 1 ball (coin: 250 -> 249, 1 ball in flight)
        assertEquals(249L, flightEngine.getCredit());
        assertEquals(250L, flightEngine.snapshot().coin(), "Snapshot coin should include active in-flight balls");

        // 5. RESULT_TNT_REVIVAL debug flag survives reserve generation on final ST spin
        MiningPachinkoState flagState = new MiningPachinkoState();
        flagState.coin = 250;
        flagState.lockedBallsPerMedal = 5;
        flagState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        flagState.stRemaining = 1;
        flagState.shootLane = MiningPachinkoState.ShootLane.RIGHT;
        MiningPachinkoEngine flagEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 6, flagState, new SlotStats(), () -> 5
        );
        flagEngine.setDebug(true);
        flagEngine.setDebugForce(MiningPachinkoEngine.DebugForce.RESULT_TNT_REVIVAL);
        flagEngine.handleSeatInput(false, false, true, ctx);
        boolean sawRevival = false;
        for (long t = 0; t < 1500; t++) {
            flagEngine.tickWithRandom(t, rng, ctx);
            if (flagEngine.getStateSnapshot().phase == MiningPachinkoState.Phase.TNT_REVIVAL) {
                sawRevival = true;
                break;
            }
        }
        assertTrue(sawRevival, "RESULT_TNT_REVIVAL should survive reserve generation and trigger on RUSH_RESULT");
    }

    @Test
    void resultTntRevivalFlagDoesNotBlockNormalModeDraws() {
        MiningPachinkoState st = new MiningPachinkoState();
        st.coin = 100_000;
        st.lockedBallsPerMedal = 5;
        st.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        MiningPachinkoEngine engine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
        );
        engine.setDebug(true);
        engine.setDebugForce(MiningPachinkoEngine.DebugForce.RESULT_TNT_REVIVAL);
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(777L);

        // Shoot left in normal mode; normal jackpots must still be reachable and flag preserved
        engine.handleSeatInput(false, false, true, ctx);
        boolean sawNormalJackpot = false;
        for (long t = 0; t < 150_000; t++) {
            engine.tickWithRandom(t, rng, ctx);
            if (engine.isJackpotPhase()) {
                sawNormalJackpot = true;
                break;
            }
        }
        assertTrue(sawNormalJackpot, "Normal mode draws should still hit jackpots when RESULT_TNT_REVIVAL is armed");
        assertEquals("RESULT_TNT_REVIVAL", engine.getDebugFlagName(),
                "RESULT_TNT_REVIVAL flag should remain armed until RUSH result consumes it");
    }

    @Test
    void spritesLoadAndVisualOverhaulOverlaysAndRenderersWorkCleanly() {
        // 1. All common pachinko board sprites and mining sprites must load from classpath
        assertTrue(PachinkoBoardArt.allSpritesLoaded(), "All common pachinko board sprites should load");
        assertTrue(MiningPachinkoRenderer.allSpritesLoaded(), "All mining block/ore/crack/biome/structure sprites should load");

        // 2. VirtualOverlayDisplay must recognize every mining pickaxe, ore, and TNT without NETHER_STAR fallback
        for (MiningPachinkoSpec.PickaxeTier tier : MiningPachinkoSpec.PickaxeTier.values()) {
            assertTrue(VirtualOverlayDisplay.isKnownItemKey(tier.itemKey()),
                    "Pickaxe tier missing from VirtualOverlayDisplay: " + tier.itemKey());
        }
        for (MiningPachinkoSpec.OreResult ore : MiningPachinkoSpec.OreResult.values()) {
            assertTrue(VirtualOverlayDisplay.isKnownItemKey(ore.itemKey()),
                    "Ore missing from VirtualOverlayDisplay: " + ore.itemKey());
        }
        assertTrue(VirtualOverlayDisplay.isKnownItemKey("tnt"));

        // 3. Idle pickaxe_mech rests at map (1,36) (~-0.49, +0.22), zero wobble, fixed luxury item separated from hand_pickaxe
        MiningPachinkoState st = new MiningPachinkoState();
        st.currentPickaxe = MiningPachinkoSpec.PickaxeTier.WOODEN;
        MiningPachinkoEngine engine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );
        OverlayItem idleMechA = engine.getOverlayItems(10L).stream().filter(i -> i.id().equals("pickaxe_mech")).findFirst().orElseThrow();
        OverlayItem idleMechB = engine.getOverlayItems(11L).stream().filter(i -> i.id().equals("pickaxe_mech")).findFirst().orElseThrow();
        OverlayItem idleHand = engine.getOverlayItems(10L).stream().filter(i -> i.id().equals("hand_pickaxe")).findFirst().orElseThrow();

        assertEquals(idleMechA, idleMechB, "pickaxe_mech must have zero idle wobble");
        assertEquals(0f, idleMechA.yawSpinRadians(), 1e-6f, "pickaxe_mech should have zero yaw wobble");
        assertTrue(idleMechA.rightOffset() <= -0.40 && idleMechA.upOffset() >= 0.20,
                "Idle pickaxe_mech should sit cleanly near left edge");
        assertEquals("diamond_pickaxe", idleMechA.itemKey(), "Normal mode mech should stay fixed luxury diamond_pickaxe");
        assertEquals("wooden_pickaxe", idleHand.itemKey(), "hand_pickaxe should independently reflect currentPickaxe tier");
        assertTrue(idleHand.rightOffset() > 0.10 && idleHand.rightOffset() < 0.24
                        && idleHand.upOffset() > -0.15 && idleHand.upOffset() < -0.02,
                "3D hand_pickaxe should sit inside LCD bottom-right clear of Denchu");

        // 4. During STRUCTURE_SP: slams while pickaxeDropTicks > 0, then retreats cleanly once pickaxeDropTicks == 0
        MiningPachinkoState spState = new MiningPachinkoState();
        spState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        spState.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
        spState.pickaxeDropTicks = 10;
        spState.phaseTicks = 0;
        spState.sceneRevealTicks = 8;
        spState.sceneRevealDuration = 14;
        spState.tunnelAdvanceTicks = 5;
        spState.tunnelAdvanceDuration = 10;
        spState.digestingReserveColor = MiningPachinkoStaging.ReserveColor.GOLD;
        spState.currentStructure = MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
        spState.currentPickaxe = MiningPachinkoSpec.PickaxeTier.IRON;
        spState.activeBiome = MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE;
        spState.reelStopped = new boolean[]{true, false, true};
        spState.reelOffset = new double[]{2.0, 4.35, 2.0};
        MiningPachinkoEngine spEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, spState, new SlotStats(), () -> 5
        );
        OverlayItem spMechSlam = spEngine.getOverlayItems(15L).stream().filter(i -> i.id().equals("pickaxe_mech")).findFirst().orElseThrow();
        assertEquals("netherite_pickaxe", spMechSlam.itemKey(), "RUSH mode mech should be fixed luxury netherite_pickaxe");
        assertTrue(spMechSlam.upOffset() < idleMechA.upOffset() - 0.15, "Swinging pickaxe_mech should slam downward");
        assertTrue(spMechSlam.rightOffset() > idleMechA.rightOffset() + 0.18, "Swinging pickaxe_mech should swing into screen");
        assertTrue(spMechSlam.scale() > idleMechA.scale(), "Swinging pickaxe_mech should enlarge");
        assertTrue(spMechSlam.rollRadians() < -0.9f, "Swinging pickaxe_mech should rotate sharply downward");

        // After pickaxeDropTicks expires, pickaxe_mech retreats to left edge so STRUCTURE_SP is unobstructed
        spState.pickaxeDropTicks = 0;
        spState.phaseTicks = 12;
        OverlayItem spMechRetreat = spEngine.getOverlayItems(20L).stream().filter(i -> i.id().equals("pickaxe_mech")).findFirst().orElseThrow();
        assertEquals(idleMechA.rightOffset(), spMechRetreat.rightOffset(), 1e-6, "pickaxe_mech should retreat cleanly after slam");
        assertEquals(idleMechA.rollRadians(), spMechRetreat.rollRadians(), 1e-6, "pickaxe_mech roll should return to wait pose");

        OverlayItem spHandA = spEngine.getOverlayItems(1L).stream().filter(i -> i.id().equals("hand_pickaxe")).findFirst().orElseThrow();
        OverlayItem spHandB = spEngine.getOverlayItems(3L).stream().filter(i -> i.id().equals("hand_pickaxe")).findFirst().orElseThrow();
        assertNotEquals(spHandA.rollRadians(), spHandB.rollRadians(), 1e-4f, "3D hand_pickaxe should animate digging roll");

        // 5. Both renderers produce 128x128 frames cleanly across tunnel zoom, deep reveal, glowing cracks, and 3-line beams
        MiningPachinkoRenderer miningRenderer = new MiningPachinkoRenderer();
        byte[] miningFrame = miningRenderer.render(spEngine, 15L, -1, -1);
        assertEquals(128 * 128, miningFrame.length);

        PachinkoEngine classicEngine = new PachinkoEngine(
                net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType.ID,
                3, new PachinkoState(), new SlotStats(), () -> 5
        );
        PachinkoScreenRenderer classicRenderer = new PachinkoScreenRenderer();
        byte[] classicFrame = classicRenderer.render(classicEngine, 15L, -1, -1);
        assertEquals(128 * 128, classicFrame.length);
    }

    @Test
    void threeLineReachLogicRushFastDiggingAndHybridParticlesWork() {
        Random rng = new Random(2026L);

        // 1. Non-win indices never create accidental reach or winning lines on any of the 3 paylines
        for (int i = 0; i < 400; i++) {
            int[] idx = MiningPachinkoStaging.pickRandomNonWinIndices(rng);
            assertTrue(MiningPachinkoStaging.evaluateReachLines(idx[0], idx[2]).isEmpty(),
                    "Non-win spin should not create accidental reach lines");
            assertTrue(MiningPachinkoStaging.evaluateWinningLines(idx[0], idx[1], idx[2]).isEmpty(),
                    "Non-win spin should not create accidental winning lines");
        }

        // 2. Reach target generator produces CENTER, DIAG_DOWN, and DIAG_UP reaches and honors win/miss
        boolean sawCenter = false, sawDiagDown = false, sawDiagUp = false;
        for (int i = 0; i < 150; i++) {
            int[] winIdx = MiningPachinkoStaging.pickReachTargetIndices(rng, 7, true);
            List<MiningPachinkoStaging.PayLine> wins = MiningPachinkoStaging.evaluateWinningLines(winIdx[0], winIdx[1], winIdx[2]);
            assertFalse(wins.isEmpty(), "Winning reach must align at least one payline");
            if (wins.contains(MiningPachinkoStaging.PayLine.CENTER)) sawCenter = true;
            if (wins.contains(MiningPachinkoStaging.PayLine.DIAG_DOWN)) sawDiagDown = true;
            if (wins.contains(MiningPachinkoStaging.PayLine.DIAG_UP)) sawDiagUp = true;

            int[] missIdx = MiningPachinkoStaging.pickReachTargetIndices(rng, 7, false);
            assertFalse(MiningPachinkoStaging.evaluateReachLines(missIdx[0], missIdx[2]).isEmpty());
            assertTrue(MiningPachinkoStaging.evaluateWinningLines(missIdx[0], missIdx[1], missIdx[2]).isEmpty(),
                    "Losing reach must not accidentally win on another line");
        }
        assertTrue(sawCenter && sawDiagDown && sawDiagUp, "All 3 paylines (CENTER, DIAG_DOWN, DIAG_UP) should occur");

        // 3. RUSH round fast digging advances tunnel and emits block debris particles
        MiningPachinkoState rushRound = new MiningPachinkoState();
        rushRound.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        rushRound.phase = MiningPachinkoState.Phase.JACKPOT_ROUND;
        rushRound.jackpotTotalRounds = 6;
        rushRound.jackpotCurrentRound = 1;
        rushRound.jackpotBonusType = MiningPachinkoSpec.BonusType.GOLD_RUSH_6R;
        MiningPachinkoEngine rushEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, rushRound, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        for (long tick = 0; tick < 16; tick++) {
            rushEngine.tickWithRandom(tick, rng, ctx);
        }
        assertTrue(ctx.particles.contains("block:deepslate"), "RUSH round fast digging should emit block:deepslate debris");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_BLOCK_BREAK),
                "RUSH round fast digging should play MINING_BLOCK_BREAK");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_ITEM_PICKUP),
                "RUSH round fast digging should play MINING_ITEM_PICKUP");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_XP_DROP),
                "RUSH round fast digging should play MINING_XP_DROP");
        assertTrue(ctx.particleForwards.stream().allMatch(f -> f <= 0.05),
                "All mining particles should spawn near screen surface (forwardOffset <= 0.05)");
    }

    @Test
    void handlePivotInvariancePacingPushMissDwellJackpotBgmAndRightShootGuideWork() {
        // 1. Handle-pivot invariance: inverting rotation recovers exact fixed handle pivot for mech & hand pickaxes
        for (float[] pose : new float[][]{{0.46f, 0.52f}, {0.50f, 0.20f}, {0.54f, -0.78f}, {0.58f, -1.05f}}) {
            double[] center = MiningPachinkoEngine.handlePivotCenter(
                    MiningPachinkoEngine.MECH_PIVOT_X, MiningPachinkoEngine.MECH_PIVOT_Y, pose[0], pose[1]);
            double h = MiningPachinkoEngine.HANDLE_OFFSET_RATIO * pose[0];
            double c = Math.cos(pose[1]);
            double s = Math.sin(pose[1]);
            double recoveredX = center[0] + (-h * c - (-h) * s);
            double recoveredY = center[1] + (-h * s + (-h) * c);
            assertEquals(MiningPachinkoEngine.MECH_PIVOT_X, recoveredX, 1e-9, "Mech handle pivot X must stay invariant");
            assertEquals(MiningPachinkoEngine.MECH_PIVOT_Y, recoveredY, 1e-9, "Mech handle pivot Y must stay invariant");
        }

        // 2. PUSH miss enters Eva-style REACH_REVEAL then dwells >= 24 ticks in MISS_DWELL before IDLE
        MiningPachinkoState pushMiss = new MiningPachinkoState();
        pushMiss.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
        pushMiss.currentSpinJackpot = false;
        pushMiss.currentSpinTntRevival = false;
        pushMiss.currentSpinReach = true;
        MiningPachinkoEngine pushEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, pushMiss, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        Random rng = new Random(55L);
        pushEngine.handleClick(45, 65, false, 100L, ctx);
        assertEquals(MiningPachinkoState.Phase.REACH_REVEAL, pushEngine.getStateSnapshot().phase);
        assertFalse(pushEngine.getStateSnapshot().revealWin);
        int tickClock = 0;
        while (pushEngine.getStateSnapshot().phase == MiningPachinkoState.Phase.REACH_REVEAL && tickClock < 60) {
            pushEngine.tickWithRandom(tickClock++, rng, ctx);
        }
        assertEquals(MiningPachinkoState.Phase.MISS_DWELL, pushEngine.getStateSnapshot().phase,
                "REACH_REVEAL miss should transition to MISS_DWELL");
        for (int t = 0; t < 24; t++) {
            pushEngine.tickWithRandom(tickClock++, rng, ctx);
            assertEquals(MiningPachinkoState.Phase.MISS_DWELL, pushEngine.getStateSnapshot().phase,
                    "PUSH miss should dwell at least 24 ticks for player comprehension (tick " + t + ")");
        }
        for (int t = 0; t < 12; t++) {
            pushEngine.tickWithRandom(tickClock++, rng, ctx);
        }
        assertEquals(MiningPachinkoState.Phase.IDLE, pushEngine.getStateSnapshot().phase,
                "PUSH miss should return to IDLE after dwell completes");

        // 3. GOLD_RUSH_6R starts BGM immediately during jackpot + plays MINING_LEVEL_UP on round count-up
        MiningPachinkoState goldState = new MiningPachinkoState();
        goldState.coin = 250;
        goldState.lockedBallsPerMedal = 5;
        goldState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        goldState.stRemaining = 20;
        goldState.denchuReserves.add(new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.GOLD_RUSH_6R,
                MiningPachinkoStaging.ReserveColor.GOLD, false, 0,
                MiningPachinkoSpec.PickaxeTier.GOLDEN, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.GOLD,
                false, false, 5, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
        ));
        MiningPachinkoEngine goldEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, goldState, new SlotStats(), () -> 5
        );
        RecordingContext goldCtx = new RecordingContext();
        for (long t = 0; t < 1500; t++) {
            goldEngine.tickWithRandom(t, rng, goldCtx);
            if (goldEngine.getStateSnapshot().jackpotCurrentRound >= 2) {
                break;
            }
        }
        assertTrue(goldCtx.startedBgms.contains(SlotSound.MINING_DEEPSLATE_RUSH_BGM),
                "GOLD_RUSH_6R should play BGM during jackpot digestion");
        assertTrue(goldCtx.playedSounds.contains(SlotSound.MINING_LEVEL_UP),
                "Round count-up should play MINING_LEVEL_UP");

        // 4. Right-shoot guide on both MiningPachinkoEngine and PachinkoEngine
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        MiningPachinkoState miningRush = new MiningPachinkoState();
        miningRush.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        miningRush.stRemaining = 20;
        miningRush.shootLane = MiningPachinkoState.ShootLane.LEFT;
        MiningPachinkoEngine miningRushEng = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, miningRush, new SlotStats(), () -> 5
        );
        String miningCallout = miningRushEng.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text()))
                .findFirst().orElse("");
        assertTrue(miningCallout.contains(">>>"),
                "Mining RUSH while shooting LEFT should show symbolic right-shoot cue: " + miningCallout);
        assertFalse(miningCallout.contains("右打ちしてください"),
                "Mining RUSH right-shoot cue should not contain explanatory prose: " + miningCallout);

        PachinkoState witherSt = new PachinkoState();
        witherSt.mode = PachinkoState.Mode.ST;
        witherSt.stRemaining = 20;
        witherSt.shootLane = PachinkoState.ShootLane.LEFT;
        PachinkoEngine witherStEng = new PachinkoEngine(
                net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType.ID, 3, witherSt, new SlotStats(), () -> 5
        );
        String witherCallout = witherStEng.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text()))
                .findFirst().orElse("");
        assertTrue(witherCallout.contains(">>>"),
                "Wither ST while shooting LEFT should show symbolic right-shoot cue: " + witherCallout);
        assertFalse(witherCallout.contains("右打ちしてください"),
                "Wither ST right-shoot cue should not contain explanatory prose: " + witherCallout);
    }

    @Test
    void officialMinecraftAssetCacheExtractsSynthesizesReloadsAndFallsBack(@TempDir Path tempDir) throws Exception {
        MinecraftAssetCache.resetForTest();
        try {
            assertFalse(MinecraftAssetCache.isLoaded());
            assertNull(MinecraftAssetCache.getBlock(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL));

            // Create a minimal mock client.jar containing 16x16 official texture entries
            Path mockJar = tempDir.resolve("mock-client.jar");
            String[] entries = {
                    "stone", "deepslate", "netherrack",
                    "coal_ore", "iron_ore", "lapis_ore", "redstone_ore", "gold_ore", "diamond_ore", "ancient_debris_side",
                    "deepslate_coal_ore", "deepslate_iron_ore", "deepslate_lapis_ore",
                    "deepslate_redstone_ore", "deepslate_gold_ore", "deepslate_diamond_ore", "nether_gold_ore",
                    "destroy_stage_1", "destroy_stage_3", "destroy_stage_5", "destroy_stage_7", "destroy_stage_9",
                    "dripstone_block", "moss_block", "amethyst_block", "oak_planks", "obsidian", "sculk"
            };
            try (ZipOutputStream zos = new ZipOutputStream(java.nio.file.Files.newOutputStream(mockJar))) {
                for (int i = 0; i < entries.length; i++) {
                    BufferedImage tex = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = tex.createGraphics();
                    g.setColor(new Color((i * 37) % 255, (i * 71) % 255, (i * 113) % 255, 255));
                    g.fillRect(0, 0, 16, 16);
                    g.dispose();
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(tex, "png", baos);
                    zos.putNextEntry(new ZipEntry("assets/minecraft/textures/block/" + entries[i] + ".png"));
                    zos.write(baos.toByteArray());
                    zos.closeEntry();
                }
            }

            Path cacheDir = tempDir.resolve("cache/mc-assets/1.21.4");
            assertTrue(MinecraftAssetCache.populateFromClientJar(mockJar, cacheDir),
                    "Should extract official textures and synthesize 80x70 scenes from client.jar");
            assertTrue(MinecraftAssetCache.isLoaded());
            assertNotNull(MinecraftAssetCache.getBlock(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL));
            assertNotNull(MinecraftAssetCache.getOre(MiningPachinkoSpec.OreResult.DIAMOND));
            BufferedImage normalDia = MinecraftAssetCache.getOre(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, MiningPachinkoSpec.OreResult.DIAMOND);
            BufferedImage deepDia = MinecraftAssetCache.getOre(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, MiningPachinkoSpec.OreResult.DIAMOND);
            BufferedImage netherOre = MinecraftAssetCache.getOre(MiningPachinkoSpec.Mode.NETHER_LT, MiningPachinkoSpec.OreResult.DIAMOND);
            BufferedImage netherGold = MinecraftAssetCache.getOre(MiningPachinkoSpec.Mode.NETHER_LT, MiningPachinkoSpec.OreResult.GOLD);
            assertNotNull(deepDia);
            assertNotNull(netherOre);
            assertNotEquals(normalDia.getRGB(0, 0), deepDia.getRGB(0, 0),
                    "Deepslate mode should return deepslate ore variant");
            assertEquals(netherGold.getRGB(0, 0), netherOre.getRGB(0, 0),
                    "Nether mode should return nether_gold_ore for standard ores");
            assertNotNull(MinecraftAssetCache.getCrack(4));
            assertEquals(80, MinecraftAssetCache.getBiome(MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE).getWidth());
            assertEquals(70, MinecraftAssetCache.getStructure(MiningPachinkoSpec.StructureReach.ANCIENT_CITY).getHeight());

            // Reset memory and reload strictly from cached PNG directory without client.jar
            MinecraftAssetCache.resetForTest();
            assertFalse(MinecraftAssetCache.isLoaded());
            assertTrue(MinecraftAssetCache.loadFromCacheDir(cacheDir),
                    "Should reload cached PNGs from disk");
            assertTrue(MinecraftAssetCache.isLoaded());
            assertNotNull(MinecraftAssetCache.getStructure(MiningPachinkoSpec.StructureReach.RUINED_PORTAL));
        } finally {
            MinecraftAssetCache.resetForTest();
        }
    }

    @Test
    void sakibareHasNoTextCracksAreMonotonicOreMiningAnd3StageStructuresWork() {
        // 1. Sakibare must NOT display text callout (audio + particles + LED/glint only)
        MiningPachinkoState sakiState = new MiningPachinkoState();
        sakiState.sakibareFlashTicks = 25;
        MiningPachinkoEngine sakiEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, sakiState, new SlotStats(), () -> 5
        );
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        String sakiCallout = sakiEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text()))
                .findFirst().orElse("");
        assertFalse(sakiCallout.contains("先バレ"), "Sakibare should not show immersion-breaking text callout");

        // 2. Crack stage progression is monotonically non-decreasing (never wraps back to 0)
        MiningPachinkoState crackState = new MiningPachinkoState();
        crackState.phase = MiningPachinkoState.Phase.MINING_SPIN;
        int prevStage = -1;
        for (int t = 0; t <= 60; t++) {
            crackState.phaseTicks = t;
            int stage = MiningPachinkoRenderer.computeCrackStage(crackState);
            assertTrue(stage >= prevStage, "Crack stage must never wrap backward at tick " + t);
            prevStage = stage;
        }
        assertEquals(4, prevStage, "Crack stage should reach and hold at max stage 4");

        // 3. Non-reach spin with revealed ore enters ORE_MINE and mines the ore before MISS_DWELL
        MiningPachinkoState oreState = new MiningPachinkoState();
        oreState.coin = 250;
        oreState.lockedBallsPerMedal = 5;
        oreState.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.BLUE, false, 0,
                MiningPachinkoSpec.PickaxeTier.IRON, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.IRON,
                false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
        ));
        MiningPachinkoEngine oreEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, oreState, new SlotStats(), () -> 5
        );
        RecordingContext oreCtx = new RecordingContext();
        Random rng = new Random(19L);
        boolean sawOreMine = false;
        for (long t = 0; t < 160; t++) {
            oreEngine.tickWithRandom(t, rng, oreCtx);
            if (oreEngine.getStateSnapshot().phase == MiningPachinkoState.Phase.ORE_MINE) {
                sawOreMine = true;
            }
        }
        assertTrue(sawOreMine, "Revealed non-stone ore should enter ORE_MINE phase to dig the ore");
        assertTrue(oreCtx.playedSounds.contains(SlotSound.MINING_ITEM_PICKUP), "ORE_MINE should play item pickup SE");
        assertTrue(oreCtx.playedSounds.contains(SlotSound.MINING_XP_PICKUP), "ORE_MINE should play XP pickup SE");
        assertEquals(MiningPachinkoSpec.OreResult.STONE, oreEngine.getStateSnapshot().currentOre,
                "Collected ore must be cleared to STONE so it does not linger on the next block");
        MiningPachinkoState approachingOre = new MiningPachinkoState();
        approachingOre.phase = MiningPachinkoState.Phase.ORE_MINE;
        approachingOre.tunnelAdvanceTicks = 5;
        assertEquals(-1, MiningPachinkoRenderer.computeCrackStage(approachingOre),
                "Approaching ore should not show cracks while tunnel is still stepping forward");

        // 4. All 3 structures render cleanly across all 3 conquest stages + REACH_REVEAL giant digit & reel return
        MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();
        for (MiningPachinkoSpec.StructureReach struct : new MiningPachinkoSpec.StructureReach[]{
                MiningPachinkoSpec.StructureReach.MINESHAFT,
                MiningPachinkoSpec.StructureReach.RUINED_PORTAL,
                MiningPachinkoSpec.StructureReach.ANCIENT_CITY
        }) {
            for (int tickMark : new int[]{4, 24, 46}) {
                MiningPachinkoState st = new MiningPachinkoState();
                st.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
                st.pickaxeDropTicks = 0;
                st.phaseTicks = tickMark;
                st.currentStructure = struct;
                MiningPachinkoEngine eng = new MiningPachinkoEngine(
                        MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
                );
                assertEquals(128 * 128, renderer.render(eng, tickMark, -1, -1).length);
            }
        }
        for (boolean win : new boolean[]{true, false}) {
            for (int t : new int[]{2, 10, 22, 28}) {
                MiningPachinkoState rev = new MiningPachinkoState();
                rev.phase = MiningPachinkoState.Phase.REACH_REVEAL;
                rev.phaseTicks = t;
                rev.revealWin = win;
                rev.revealDigit = win ? 7 : 6;
                rev.currentStructure = MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
                MiningPachinkoEngine eng = new MiningPachinkoEngine(
                        MiningPachinkoMachineType.ID, 3, rev, new SlotStats(), () -> 5
                );
                assertEquals(128 * 128, renderer.render(eng, t, -1, -1).length);
            }
        }

        // 5. STRUCTURE_SP holds post-climax dwell (~16 ticks in normal mode) before advancing
        MiningPachinkoState dwellState = new MiningPachinkoState();
        dwellState.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
        dwellState.pickaxeDropTicks = 0;
        dwellState.phaseTicks = 0;
        dwellState.currentStructure = MiningPachinkoSpec.StructureReach.MINESHAFT;
        dwellState.currentSpinHasPush = true;
        MiningPachinkoEngine dwellEng = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, dwellState, new SlotStats(), () -> 5
        );
        RecordingContext dwellCtx = new RecordingContext();
        Random dwellRng = new Random(77L);
        for (int t = 0; t < MiningPachinkoEngine.STRUCTURE_SP_TICKS + 10; t++) {
            dwellEng.tickWithRandom(t, dwellRng, dwellCtx);
            assertEquals(MiningPachinkoState.Phase.STRUCTURE_SP, dwellEng.getStateSnapshot().phase,
                    "STRUCTURE_SP should hold post-climax dwell before PUSH_CHANCE (tick " + t + ")");
        }
        for (int t = 0; t < MiningPachinkoEngine.STRUCTURE_SP_POST_DWELL_TICKS; t++) {
            dwellEng.tickWithRandom(100 + t, dwellRng, dwellCtx);
        }
        assertEquals(MiningPachinkoState.Phase.PUSH_CHANCE, dwellEng.getStateSnapshot().phase,
                "STRUCTURE_SP should transition to PUSH_CHANCE after post-climax dwell completes");
        // PUSH_CHANCE over structure renders cleanly with structure backdrop intact
        assertEquals(128 * 128, renderer.render(dwellEng, 120L, -1, -1).length);
    }

    @Test
    void allSevenDebugForceFlagsWorkWithoutVisualDebugToggle() {
        Random rng = new Random(909L);

        // Verify all 6 immediate spin-forcing flags with debug == false AND an already-queued dummy reserve
        for (MiningPachinkoEngine.DebugForce flag : new MiningPachinkoEngine.DebugForce[]{
                MiningPachinkoEngine.DebugForce.RUSH_ENTRY_3R,
                MiningPachinkoEngine.DebugForce.GOLD_RUSH_6R,
                MiningPachinkoEngine.DebugForce.DIAMOND_LT_10R,
                MiningPachinkoEngine.DebugForce.SAKIBARE_HIT,
                MiningPachinkoEngine.DebugForce.PSEUDO3_HIT,
                MiningPachinkoEngine.DebugForce.TNT_REVIVAL_HIT
        }) {
            MiningPachinkoState st = new MiningPachinkoState();
            st.coin = 250;
            st.lockedBallsPerMedal = 5;
            st.mode = (flag == MiningPachinkoEngine.DebugForce.GOLD_RUSH_6R || flag == MiningPachinkoEngine.DebugForce.DIAMOND_LT_10R)
                    ? MiningPachinkoSpec.Mode.DEEPSLATE_RUSH : MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
            st.stRemaining = st.mode.isRush() ? 20 : 0;
            // Pre-queue a plain miss reserve so we confirm tryStartNextSpin also honors debugForce!
            MiningPachinkoStaging.ReserveEntry dummyMiss = new MiningPachinkoStaging.ReserveEntry(
                    false, false, MiningPachinkoSpec.BonusType.NONE,
                    MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                    MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                    false, false, 3, st.mode
            );
            if (st.mode.isRush()) {
                st.denchuReserves.add(dummyMiss);
            } else {
                st.hesoReserves.add(dummyMiss);
            }
            MiningPachinkoEngine eng = new MiningPachinkoEngine(
                    MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
            );
            assertFalse(eng.isDebug(), "Visual debug overlay intentionally OFF");
            eng.setDebugForce(flag);

            RecordingContext ctx = new RecordingContext();
            boolean hitJackpot = false;
            boolean sawTnt = false;
            boolean sawPseudo3 = false;
            for (long t = 0; t < 600; t++) {
                eng.tickWithRandom(t, rng, ctx);
                MiningPachinkoState cur = eng.getStateSnapshot();
                if (cur.phase == MiningPachinkoState.Phase.PUSH_CHANCE) {
                    eng.handleClick(45, 65, false, t * 50, ctx);
                }
                if (cur.phase == MiningPachinkoState.Phase.TNT_REVIVAL) sawTnt = true;
                if (cur.pseudoStep >= 3) sawPseudo3 = true;
                if (eng.isJackpotPhase() || cur.phase == MiningPachinkoState.Phase.BONUS_JUDGE) {
                    hitJackpot = true;
                    break;
                }
            }
            assertTrue(hitJackpot, "DebugForce " + flag + " must trigger jackpot even when debug==false");
            assertNull(eng.getDebugFlagName(), "DebugForce " + flag + " should auto-clear after consumption");
            if (flag == MiningPachinkoEngine.DebugForce.SAKIBARE_HIT) {
                assertTrue(ctx.playedSounds.contains(SlotSound.MINING_SAKIBARE), "SAKIBARE_HIT must play MINING_SAKIBARE");
            }
            if (flag == MiningPachinkoEngine.DebugForce.TNT_REVIVAL_HIT) {
                assertTrue(sawTnt, "TNT_REVIVAL_HIT must pass through TNT_REVIVAL");
            }
            if (flag == MiningPachinkoEngine.DebugForce.PSEUDO3_HIT) {
                assertTrue(sawPseudo3, "PSEUDO3_HIT must reach pseudoStep 3");
            }
        }

        // Verify 7th flag: RESULT_TNT_REVIVAL with debug == false
        MiningPachinkoState resSt = new MiningPachinkoState();
        resSt.coin = 250;
        resSt.lockedBallsPerMedal = 5;
        resSt.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        resSt.stRemaining = 1;
        resSt.denchuReserves.add(new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                MiningPachinkoSpec.PickaxeTier.IRON, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                false, false, 3, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
        ));
        MiningPachinkoEngine resEng = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, resSt, new SlotStats(), () -> 5
        );
        resEng.setDebugForce(MiningPachinkoEngine.DebugForce.RESULT_TNT_REVIVAL);
        RecordingContext resCtx = new RecordingContext();
        boolean sawResTnt = false;
        for (long t = 0; t < 400; t++) {
            resEng.tickWithRandom(t, rng, resCtx);
            if (resEng.getStateSnapshot().phase == MiningPachinkoState.Phase.TNT_REVIVAL) {
                sawResTnt = true;
                break;
            }
        }
        assertTrue(sawResTnt, "RESULT_TNT_REVIVAL must work even when debug==false");
    }

    @Test
    void reviewFixesReachLinesBonusJudgeSyncRightShootAndReelStopRecovery() {
        // 1. Reach strip produces both single-line and multi-line reaches (not 100% triple reach)
        Random rng = new Random(99L);
        boolean sawSingle = false;
        boolean sawMulti = false;
        for (int i = 0; i < 200; i++) {
            int digit = 1 + (i % 9);
            int[] idx = MiningPachinkoStaging.pickReachTargetIndices(rng, digit, i % 2 == 0);
            int lines = MiningPachinkoStaging.evaluateReachLines(idx[0], idx[2]).size();
            assertTrue(lines >= 1, "Reach target must form at least 1 reach line");
            if (lines == 1) sawSingle = true;
            if (lines >= 2) sawMulti = true;
        }
        assertTrue(sawSingle, "REEL_STRIPS should allow single-line reaches");
        assertTrue(sawMulti, "REEL_STRIPS should also allow multi-line reaches");

        // 2. BONUS_JUDGE 3D ore overlay reveals at BONUS_JUDGE_REVEAL_TICK (24), not tick 18..23
        MiningPachinkoState bjState = new MiningPachinkoState();
        bjState.phase = MiningPachinkoState.Phase.BONUS_JUDGE;
        bjState.jackpotBonusType = MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
        bjState.currentSpinBonus = MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
        bjState.phaseTicks = MiningPachinkoEngine.BONUS_JUDGE_REVEAL_TICK - 1;
        MiningPachinkoEngine bjEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, bjState, new SlotStats(), () -> 5
        );
        assertTrue(bjEngine.getOverlayItems(10L).stream().noneMatch(i -> i.id().equals("bonus_ore")),
                "reward_ore must not appear before BONUS_JUDGE_REVEAL_TICK");
        bjState.phaseTicks = MiningPachinkoEngine.BONUS_JUDGE_REVEAL_TICK;
        assertTrue(bjEngine.getOverlayItems(10L).stream().anyMatch(i -> i.id().equals("bonus_ore")),
                "reward_ore must appear at BONUS_JUDGE_REVEAL_TICK");

        // 3. Right-shoot callout is hidden during JACKPOT_END and when already on RIGHT lane
        MiningPachinkoState rsState = new MiningPachinkoState();
        rsState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        rsState.phase = MiningPachinkoState.Phase.JACKPOT_ROUND;
        rsState.shootLane = MiningPachinkoState.ShootLane.RIGHT;
        rsState.rightShootGuideTicks = 20;
        MiningPachinkoEngine rsEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, rsState, new SlotStats(), () -> 5
        );
        boolean hasRightPromptOnRight = rsEngine.getOverlayLines(10L).stream()
                .anyMatch(l -> l.id().equals("callout") && l.text() != null);
        assertFalse(hasRightPromptOnRight, "Must not prompt switch to right shoot when already on RIGHT lane");

        rsState.shootLane = MiningPachinkoState.ShootLane.LEFT;
        rsState.phase = MiningPachinkoState.Phase.JACKPOT_END;
        boolean hasRightPromptOnEnd = rsEngine.getOverlayLines(10L).stream()
                .anyMatch(l -> l.id().equals("callout") && l.text() != null);
        assertFalse(hasRightPromptOnEnd, "Must not prompt right shoot during JACKPOT_END");

        // 4. Reels recover and stop after sanitize() clears reelStopping past stop ticks
        MiningPachinkoState recState = new MiningPachinkoState();
        recState.phase = MiningPachinkoState.Phase.MINING_SPIN;
        recState.phaseTicks = 40;
        recState.currentSpinReach = false;
        recState.currentOre = MiningPachinkoSpec.OreResult.STONE;
        recState.targetIndices = new int[]{0, 4, 2};
        recState.reelStopped = new boolean[]{false, false, false};
        recState.reelStopping = new boolean[]{false, false, false};
        MiningPachinkoEngine recEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, recState, new SlotStats(), () -> 5
        );
        RecordingContext recCtx = new RecordingContext();
        for (long t = 0; t < 40; t++) {
            recEngine.tickWithRandom(t, rng, recCtx);
        }
        assertNotEquals(MiningPachinkoState.Phase.MINING_SPIN, recEngine.getStateSnapshot().phase,
                "Reels must recover and finish stopping after reload past stop ticks");

        // 5. RATE alignment: non-normal-launched heso reserve (countedForRate=false) does not inflate normalGameCount
        MiningPachinkoState rateState = new MiningPachinkoState();
        rateState.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        rateState.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, false
        ));
        MiningPachinkoEngine rateEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, rateState, new SlotStats(), () -> 5
        );
        rateEngine.tickWithRandom(1L, rng, new RecordingContext());
        assertEquals(1L, rateEngine.getStatsSnapshot().totalGameCount);
        assertEquals(0L, rateEngine.getStatsSnapshot().normalGameCount,
                "Reserve with countedForRate=false must not increment normalGameCount");
    }

    @Test
    void minimalTextUiAcrossBothPachinkoMachinesPreservesBottomHud() {
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        String[] forbiddenProse = {
                "右打ちしてください", "左打ちに戻してください", "RUSH終了", "YOU DIED",
                "TNT 着火", "回転:", "右打ち中", "廃坑侵入", "最深部"
        };

        // Mining Pachinko checks across phases
        MiningPachinkoState mState = new MiningPachinkoState();
        mState.seated = true;
        mState.coin = 500;
        mState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        mState.stRemaining = 12;
        mState.rushStreak = 3;
        mState.rushTotalPayout = 4500;
        mState.shootLane = MiningPachinkoState.ShootLane.LEFT;
        MiningPachinkoEngine mEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, mState, new SlotStats(), () -> 5
        );

        for (MiningPachinkoState.Phase ph : new MiningPachinkoState.Phase[]{
                MiningPachinkoState.Phase.IDLE,
                MiningPachinkoState.Phase.PUSH_CHANCE,
                MiningPachinkoState.Phase.TNT_REVIVAL,
                MiningPachinkoState.Phase.JACKPOT_INTRO,
                MiningPachinkoState.Phase.JACKPOT_ROUND,
                MiningPachinkoState.Phase.RUSH_RESULT,
                MiningPachinkoState.Phase.SUDDEN_EVENT
        }) {
            mState.phase = ph;
            mState.currentSuddenEvent = (ph == MiningPachinkoState.Phase.SUDDEN_EVENT)
                    ? MiningPachinkoSpec.SuddenEvent.BLACKOUT
                    : MiningPachinkoSpec.SuddenEvent.NONE;
            var lines = mEngine.getOverlayLines(10L);
            for (var line : lines) {
                if (line.text() == null) continue;
                String text = plain.serialize(line.text());
                if (line.id().equals("header") || line.id().equals("callout")) {
                    for (String bad : forbiddenProse) {
                        assertFalse(text.contains(bad),
                                "Mining " + ph + " " + line.id() + " must not contain '" + bad + "': " + text);
                    }
                }
            }
            if (ph == MiningPachinkoState.Phase.SUDDEN_EVENT) {
                assertTrue(lines.stream().filter(l -> l.id().equals("header") || l.id().equals("callout"))
                        .allMatch(l -> l.text() == null), "SUDDEN_EVENT must hide header and callout text");
            }
            String hud = lines.stream().filter(l -> l.id().equals("hud") && l.text() != null)
                    .map(l -> plain.serialize(l.text())).findFirst().orElse("");
            assertTrue(hud.contains("玉:"), "Mining bottom status HUD must be preserved: " + hud);
            assertTrue(hud.contains("[A/D]") && hud.contains("[SPACE]"), "Mining seated control hint must be preserved: " + hud);
        }

        // Left-shoot warning uses symbolic "<<<"
        mState.phase = MiningPachinkoState.Phase.IDLE;
        mState.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        mState.shootLane = MiningPachinkoState.ShootLane.RIGHT;
        mState.leftShootWarningTicks = 20;
        String mLeftWarn = mEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(mLeftWarn.contains("<<<"), "Mining left-shoot warning must show <<<: " + mLeftWarn);

        // Wither Pachinko checks
        PachinkoState wState = new PachinkoState();
        wState.seated = false;
        wState.coin = 300;
        wState.mode = PachinkoState.Mode.NORMAL;
        wState.leftShootWarningTicks = 20;
        wState.rushStreak = 2;
        wState.rushTotalPayout = 2100;
        PachinkoEngine wEngine = new PachinkoEngine(
                net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType.ID, 3, wState, new SlotStats(), () -> 5
        );
        String wLeftWarn = wEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(wLeftWarn.contains("<<<"), "Wither left-shoot warning must show <<<: " + wLeftWarn);
        for (String bad : forbiddenProse) {
            assertFalse(wLeftWarn.contains(bad), "Wither callout must not contain '" + bad + "': " + wLeftWarn);
        }
        String wHud = wEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(wHud.contains("玉:") && wHud.contains("右クリックで着席"),
                "Wither unseated bottom HUD must be preserved: " + wHud);

        wState.leftShootWarningTicks = 0;
        wState.phase = PachinkoState.Phase.ST_RESULT;
        String wRes = wEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("callout") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(wRes.contains("2連"), "Wither RESULT should show compact chain count: " + wRes);
        assertFalse(wRes.contains("RUSH終了"), "Wither RESULT must not contain RUSH終了: " + wRes);
    }

    @Test
    void suddenEventsDebugFlagsMissPathsAndRendererWork() {
        Random rng = new Random(2027L);

        // 1. All 4 new DebugForce flags work with debug==false and transition cleanly to jackpot
        record FlagExpectation(
                MiningPachinkoEngine.DebugForce flag,
                MiningPachinkoSpec.SuddenEvent event,
                SlotSound expectedSound
        ) {}
        List<FlagExpectation> expectations = List.of(
                new FlagExpectation(MiningPachinkoEngine.DebugForce.BLACKOUT_HIT,
                        MiningPachinkoSpec.SuddenEvent.BLACKOUT, SlotSound.MINING_BLACKOUT_REVEAL),
                new FlagExpectation(MiningPachinkoEngine.DebugForce.SUDDEN_DROP_HIT,
                        MiningPachinkoSpec.SuddenEvent.SUDDEN_DROP, SlotSound.MINING_PICKAXE_DROP),
                new FlagExpectation(MiningPachinkoEngine.DebugForce.WARDEN_DARKNESS_HIT,
                        MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS, SlotSound.MINING_WARDEN_DARKNESS),
                new FlagExpectation(MiningPachinkoEngine.DebugForce.TORCH_BLACKOUT_HIT,
                        MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT, SlotSound.MINING_TORCH_RELIGHT)
        );

        for (FlagExpectation exp : expectations) {
            MiningPachinkoState st = new MiningPachinkoState();
            st.coin = 500;
            st.lockedBallsPerMedal = 5;
            st.shootLane = MiningPachinkoState.ShootLane.LEFT;
            st.shooting = true;
            MiningPachinkoEngine eng = new MiningPachinkoEngine(
                    MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
            );
            eng.setDebugForce(exp.flag());
            RecordingContext ctx = new RecordingContext();
            boolean sawSudden = false;
            boolean sawExpectedEvent = false;
            boolean reachedJackpot = false;

            for (long t = 0; t < 1200; t++) {
                eng.tickWithRandom(t, rng, ctx);
                MiningPachinkoState snap = eng.getStateSnapshot();
                if (snap.phase == MiningPachinkoState.Phase.SUDDEN_EVENT) {
                    sawSudden = true;
                    if (snap.currentSuddenEvent == exp.event()) {
                        sawExpectedEvent = true;
                    }
                }
                if (snap.phase == MiningPachinkoState.Phase.BONUS_JUDGE
                        || snap.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                        || snap.phase == MiningPachinkoState.Phase.JACKPOT_ROUND) {
                    reachedJackpot = true;
                    break;
                }
            }
            assertTrue(sawSudden, exp.flag() + " must enter SUDDEN_EVENT");
            assertTrue(sawExpectedEvent, exp.flag() + " must set currentSuddenEvent=" + exp.event());
            assertTrue(reachedJackpot, exp.flag() + " must transition to jackpot");
            assertTrue(ctx.playedSounds.contains(exp.expectedSound()),
                    exp.flag() + " must play " + exp.expectedSound() + ", got " + ctx.playedSounds);
        }

        // 2. Miss (gase) paths for WARDEN_DARKNESS and TORCH_BLACKOUT finish cleanly via MISS_DWELL -> IDLE
        for (MiningPachinkoSpec.SuddenEvent missEvent : new MiningPachinkoSpec.SuddenEvent[]{
                MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS,
                MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT
        }) {
            MiningPachinkoState st = new MiningPachinkoState();
            st.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                    false, false, MiningPachinkoSpec.BonusType.NONE,
                    MiningPachinkoStaging.ReserveColor.BLUE, false, 0,
                    MiningPachinkoSpec.PickaxeTier.IRON, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                    false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, true, missEvent
            ));
            MiningPachinkoEngine eng = new MiningPachinkoEngine(
                    MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
            );
            RecordingContext ctx = new RecordingContext();
            boolean sawSudden = false;
            boolean sawMissDwell = false;
            boolean returnedIdle = false;
            for (long t = 0; t < 200; t++) {
                eng.tickWithRandom(t, rng, ctx);
                MiningPachinkoState snap = eng.getStateSnapshot();
                if (snap.phase == MiningPachinkoState.Phase.SUDDEN_EVENT) {
                    sawSudden = true;
                }
                if (snap.phase == MiningPachinkoState.Phase.MISS_DWELL) {
                    sawMissDwell = true;
                }
                if (sawMissDwell && snap.phase == MiningPachinkoState.Phase.IDLE) {
                    returnedIdle = true;
                    break;
                }
            }
            assertTrue(sawSudden, missEvent + " miss must enter SUDDEN_EVENT");
            assertTrue(sawMissDwell, missEvent + " miss must transition to MISS_DWELL");
            assertTrue(returnedIdle, missEvent + " miss must return cleanly to IDLE");
            assertEquals(0L, eng.getStatsSnapshot().totalBigBonusCount, missEvent + " miss must not award jackpot");
        }

        // 3. Renderer produces valid 128x128 frames for all 4 SuddenEvent types (pre-reveal and post-reveal)
        for (MiningPachinkoSpec.SuddenEvent ev : new MiningPachinkoSpec.SuddenEvent[]{
                MiningPachinkoSpec.SuddenEvent.BLACKOUT,
                MiningPachinkoSpec.SuddenEvent.SUDDEN_DROP,
                MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS,
                MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT
        }) {
            for (int tick : new int[]{4, 16, 28}) {
                MiningPachinkoState st = new MiningPachinkoState();
                st.phase = MiningPachinkoState.Phase.SUDDEN_EVENT;
                st.currentSuddenEvent = ev;
                st.currentSpinJackpot = true;
                st.currentOre = MiningPachinkoSpec.OreResult.DIAMOND;
                st.phaseTicks = tick;
                MiningPachinkoEngine rEng = new MiningPachinkoEngine(
                        MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
                );
                byte[] frame = new MiningPachinkoRenderer().render(rEng, tick, 128, 128);
                assertNotNull(frame, "Rendered frame must not be null for " + ev);
                assertEquals(128 * 128, frame.length, "Rendered frame must be 128x128 bytes for " + ev);
            }
        }
    }

    @Test
    void miningBonusExplosionSoundAndPocketReservePromotionWork() {
        Random rng = new Random(31415L);

        // 1. ReserveColor.promote upgrades cleanly and respects cap
        assertEquals(MiningPachinkoStaging.ReserveColor.RED,
                MiningPachinkoStaging.ReserveColor.BLUE.promote(2, MiningPachinkoStaging.ReserveColor.GOLD));
        assertEquals(MiningPachinkoStaging.ReserveColor.GREEN,
                MiningPachinkoStaging.ReserveColor.BLUE.promote(2, MiningPachinkoStaging.ReserveColor.GREEN));

        // 2. RESERVE_PROMOTE_HIT triggers pocket-entry explosion sound, promotes reserve color, and plays MINING_BONUS_EXPLODE on bonus entry
        MiningPachinkoState st = new MiningPachinkoState();
        st.coin = 500;
        st.lockedBallsPerMedal = 5;
        st.shootLane = MiningPachinkoState.ShootLane.LEFT;
        st.shooting = true;
        MiningPachinkoEngine eng = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );
        eng.setDebugForce(MiningPachinkoEngine.DebugForce.RESERVE_PROMOTE_HIT);

        RecordingContext ctx = new RecordingContext();
        boolean sawPromotedHotReserve = false;
        boolean reachedBonus = false;
        for (long t = 0; t < 1500; t++) {
            eng.tickWithRandom(t, rng, ctx);
            MiningPachinkoState snap = eng.getStateSnapshot();
            if (!snap.hesoReserves.isEmpty() && snap.hesoReserves.getLast().color().ordinal() >= MiningPachinkoStaging.ReserveColor.RED.ordinal()) {
                sawPromotedHotReserve = true;
            }
            if (snap.phase == MiningPachinkoState.Phase.BONUS_JUDGE
                    || snap.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                    || snap.phase == MiningPachinkoState.Phase.JACKPOT_ROUND) {
                reachedBonus = true;
                break;
            }
        }
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_RESERVE_PROMOTE_EXPLODE),
                "Pocket-entry reserve promotion must play MINING_RESERVE_PROMOTE_EXPLODE");
        assertTrue(sawPromotedHotReserve || ctx.playedSounds.contains(SlotSound.PACHINKO_RESERVE_HOT),
                "Forced reserve promotion must upgrade BLUE reserve to hot tier");
        assertTrue(reachedBonus, "RESERVE_PROMOTE_HIT must reach bonus");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_BONUS_EXPLODE),
                "Bonus entry must play MINING_BONUS_EXPLODE");
    }

    @Test
    void witherRenameAliasAndClientJarEntitySpritesWork(@TempDir Path tempDir) throws Exception {
        // 1. Wither ID, display name, and legacy alias
        var witherType = new net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType(() -> 5);
        assertEquals("slotmachine:wither_pachinko", witherType.id().asString());
        assertEquals("P WITHER BATTLE", witherType.displayName());
        var registry = new net.sabafly.slotmachine.slot.SlotMachineRegistry();
        registry.register(witherType);
        registry.registerAlias(net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType.LEGACY_ID, witherType.id());
        assertSame(witherType, registry.find("wither_pachinko"));
        assertSame(witherType, registry.find("pachinko"));

        // 2. Mock client.jar with block + entity textures populates Wither & Cut-in portraits
        MinecraftAssetCache.resetForTest();
        try {
            Path mockJar = tempDir.resolve("mock-wither-client.jar");
            String[] blockEntries = {
                    "stone", "deepslate", "netherrack",
                    "coal_ore", "iron_ore", "lapis_ore", "redstone_ore", "gold_ore", "diamond_ore", "ancient_debris_side",
                    "deepslate_coal_ore", "deepslate_iron_ore", "deepslate_lapis_ore",
                    "deepslate_redstone_ore", "deepslate_gold_ore", "deepslate_diamond_ore", "nether_gold_ore"
            };
            String[][] entityEntries = {
                    {"wither/wither", "64", "64"},
                    {"wither/wither_invulnerable", "64", "64"},
                    {"skeleton/wither_skeleton", "64", "32"},
                    {"player/wide/steve", "64", "64"},
                    {"axolotl/axolotl_lucy", "64", "64"},
                    {"bee/bee", "64", "64"},
                    {"wolf/wolf", "64", "32"},
                    {"iron_golem/iron_golem", "128", "128"}
            };
            try (ZipOutputStream zos = new ZipOutputStream(java.nio.file.Files.newOutputStream(mockJar))) {
                for (int i = 0; i < blockEntries.length; i++) {
                    BufferedImage tex = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = tex.createGraphics();
                    g.setColor(new Color((i * 41) % 255, (i * 67) % 255, (i * 97) % 255, 255));
                    g.fillRect(0, 0, 16, 16);
                    g.dispose();
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(tex, "png", baos);
                    zos.putNextEntry(new ZipEntry("assets/minecraft/textures/block/" + blockEntries[i] + ".png"));
                    zos.write(baos.toByteArray());
                    zos.closeEntry();
                }
                for (int i = 0; i < entityEntries.length; i++) {
                    int w = Integer.parseInt(entityEntries[i][1]);
                    int h = Integer.parseInt(entityEntries[i][2]);
                    BufferedImage tex = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = tex.createGraphics();
                    g.setColor(new Color(40 + i * 25, 60 + i * 20, 90 + i * 15, 255));
                    g.fillRect(0, 0, w, h);
                    g.dispose();
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(tex, "png", baos);
                    zos.putNextEntry(new ZipEntry("assets/minecraft/textures/entity/" + entityEntries[i][0] + ".png"));
                    zos.write(baos.toByteArray());
                    zos.closeEntry();
                }
                BufferedImage swordTex = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                Graphics2D sg = swordTex.createGraphics();
                sg.setColor(new Color(0x94, 0xA3, 0xB8, 255));
                sg.fillRect(2, 2, 12, 12);
                sg.dispose();
                ByteArrayOutputStream sBaos = new ByteArrayOutputStream();
                ImageIO.write(swordTex, "png", sBaos);
                zos.putNextEntry(new ZipEntry("assets/minecraft/textures/item/stone_sword.png"));
                zos.write(sBaos.toByteArray());
                zos.closeEntry();
            }

            Path cacheDir = tempDir.resolve("cache/mc-assets/1.21.4");
            assertTrue(MinecraftAssetCache.populateFromClientJar(mockJar, cacheDir));
            assertTrue(MinecraftAssetCache.hasWitherAssets());
            assertNotNull(MinecraftAssetCache.getWitherBoss(false));
            assertNotNull(MinecraftAssetCache.getWitherBoss(true));
            assertNotNull(MinecraftAssetCache.getWitherSkeleton());
            assertEquals(32, MinecraftAssetCache.getWitherSkeleton().getWidth());
            assertEquals(34, MinecraftAssetCache.getWitherSkeleton().getHeight());
            for (var ally : net.sabafly.slotmachine.slot.pachinko.PachinkoStaging.AllyType.values()) {
                assertNotNull(MinecraftAssetCache.getCutInPortrait(ally), "Missing cut-in portrait for " + ally);
            }

            // Reload from disk cache and render Wither & Cut-in scenes cleanly
            MinecraftAssetCache.resetForTest();
            assertTrue(MinecraftAssetCache.loadFromCacheDir(cacheDir));
            assertTrue(MinecraftAssetCache.hasWitherAssets());

            var renderer = new net.sabafly.slotmachine.slot.pachinko.PachinkoScreenRenderer();
            PachinkoState wst = new PachinkoState();
            wst.phase = PachinkoState.Phase.BATTLE_CLASH;
            wst.witherHp = 40;
            PachinkoEngine weng = new PachinkoEngine(witherType.id(), 3, wst, new SlotStats(), () -> 5);
            assertEquals(128 * 128, renderer.render(weng, 10L, -1, -1).length);

            wst.phase = PachinkoState.Phase.CUT_IN;
            wst.allyJoined = true;
            wst.currentAlly = net.sabafly.slotmachine.slot.pachinko.PachinkoStaging.AllyType.AXOLOTL;
            assertEquals(128 * 128, renderer.render(weng, 12L, -1, -1).length);

            // Render SKULL_COLLECT using official Wither Skeleton sprite (normal & red hit-flash frame)
            wst.phase = PachinkoState.Phase.SKULL_COLLECT;
            wst.phaseTicks = 10;
            byte[] skelNormal = renderer.render(weng, 10L, -1, -1);
            assertEquals(128 * 128, skelNormal.length);
            wst.phaseTicks = 22;
            byte[] skelHit = renderer.render(weng, 10L, -1, -1);
            assertEquals(128 * 128, skelHit.length);
            assertFalse(java.util.Arrays.equals(skelNormal, skelHit));

            // Strict hasWitherAssets() returns false if wither_skeleton.png is missing from cache
            java.nio.file.Files.delete(cacheDir.resolve("wither_skeleton.png"));
            MinecraftAssetCache.resetForTest();
            assertTrue(MinecraftAssetCache.loadFromCacheDir(cacheDir));
            assertFalse(MinecraftAssetCache.hasWitherAssets());
        } finally {
            MinecraftAssetCache.resetForTest();
        }
    }

    @Test
    void pachinkoOverlayExcludesTrayFromBallCountAndHidesNormalHeader() {
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        // Mining Pachinko: normal mode hides header, HUD shows coin only (excludes tray)
        MiningPachinkoState mState = new MiningPachinkoState();
        mState.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        mState.coin = 123;
        mState.tray = 456;
        MiningPachinkoEngine mEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, mState, new SlotStats(), () -> 5
        );
        var mNormalLines = mEngine.getOverlayLines(10L);
        assertTrue(mNormalLines.stream().filter(l -> l.id().equals("header")).allMatch(l -> l.text() == null),
                "Mining normal mode must hide top header");
        String mHud = mNormalLines.stream().filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(mHud.contains("玉:123 "), "Mining HUD must show coin only, excluding tray: " + mHud);
        assertFalse(mHud.contains("玉:579"), "Mining HUD must not include tray in ball count: " + mHud);

        // Mining RUSH mode keeps ST remaining header
        mState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        mState.stRemaining = 15;
        String mRushHeader = mEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("header") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(mRushHeader.contains("残15"), "Mining RUSH mode must keep ST header: " + mRushHeader);

        // Wither Pachinko: normal mode hides header, HUD shows coin only (excludes tray)
        PachinkoState wState = new PachinkoState();
        wState.mode = PachinkoState.Mode.NORMAL;
        wState.coin = 250;
        wState.tray = 750;
        PachinkoEngine wEngine = new PachinkoEngine(
                net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType.ID, 3, wState, new SlotStats(), () -> 5
        );
        var wNormalLines = wEngine.getOverlayLines(10L);
        assertTrue(wNormalLines.stream().filter(l -> l.id().equals("header")).allMatch(l -> l.text() == null),
                "Wither normal mode must hide top header");
        String wHud = wNormalLines.stream().filter(l -> l.id().equals("hud") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(wHud.contains("玉:250 "), "Wither HUD must show coin only, excluding tray: " + wHud);
        assertFalse(wHud.contains("玉:1000"), "Wither HUD must not include tray in ball count: " + wHud);

        // Wither ST mode keeps ST remaining header
        wState.mode = PachinkoState.Mode.ST;
        wState.stRemaining = 20;
        String wStHeader = wEngine.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("header") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(wStHeader.contains("残20"), "Wither ST mode must keep ST header: " + wStHeader);
    }

    @Test
    void allFiveNewExcitementDebugFlagsWorkAndRenderCleanly() {
        MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();
        record FlagCheck(MiningPachinkoEngine.DebugForce flag, SlotSound expectedSound) {}
        List<FlagCheck> checks = List.of(
                new FlagCheck(MiningPachinkoEngine.DebugForce.P_FLASH_HIT, SlotSound.MINING_P_FLASH),
                new FlagCheck(MiningPachinkoEngine.DebugForce.COUNTDOWN_HIT, SlotSound.MINING_COUNTDOWN_TICK),
                new FlagCheck(MiningPachinkoEngine.DebugForce.SEVEN_REWRITE_HIT, SlotSound.MINING_LINE_UPGRADE),
                new FlagCheck(MiningPachinkoEngine.DebugForce.PUSH_MASH_HIT, SlotSound.MINING_P_FLASH),
                new FlagCheck(MiningPachinkoEngine.DebugForce.RESERVE_STRIKE_HIT, SlotSound.MINING_RESERVE_HIT)
        );

        for (FlagCheck check : checks) {
            MiningPachinkoState st = new MiningPachinkoState();
            st.coin = 250;
            st.lockedBallsPerMedal = 5;
            st.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                    false, false, MiningPachinkoSpec.BonusType.NONE,
                    MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                    MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                    false, false, 1, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
            ));
            MiningPachinkoEngine eng = new MiningPachinkoEngine(
                    MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
            );
            eng.setDebugForce(check.flag());
            RecordingContext ctx = new RecordingContext();
            Random rng = new Random(999L + check.flag().ordinal());

            boolean reachedJackpot = false;
            boolean sawCrackStrain = false;
            boolean sawReachReveal = false;
            for (long t = 0; t < 1500; t++) {
                eng.tickWithRandom(t, rng, ctx);
                MiningPachinkoState snap = eng.getStateSnapshot();
                if (snap.phase == MiningPachinkoState.Phase.PUSH_CHANCE) {
                    eng.handleClick(45, 65, false, t * 50, ctx);
                }
                if (snap.phase == MiningPachinkoState.Phase.REACH_REVEAL) {
                    sawReachReveal = true;
                    // Render both pre-shatter zoom/shake/cracks and post-shatter light flood
                    byte[] pixels = renderer.render(eng, t, -1, -1);
                    assertEquals(128 * 128, pixels.length);
                }
                if (t % 10 == 0) {
                    byte[] pixels = renderer.render(eng, t, -1, -1);
                    assertEquals(128 * 128, pixels.length);
                }
                if (ctx.playedSounds.contains(SlotSound.MINING_CRACK_STRAIN)) {
                    sawCrackStrain = true;
                }
                if (eng.isJackpotPhase()) {
                    reachedJackpot = true;
                    break;
                }
            }
            assertTrue(reachedJackpot, "DebugForce " + check.flag() + " should reach jackpot");
            assertTrue(ctx.playedSounds.contains(check.expectedSound()),
                    "DebugForce " + check.flag() + " should play " + check.expectedSound());
            assertTrue(sawReachReveal && sawCrackStrain,
                    "DebugForce " + check.flag() + " should pass through zoom/crack-strain REACH_REVEAL");
            if (check.flag() == MiningPachinkoEngine.DebugForce.SEVEN_REWRITE_HIT) {
                assertEquals(7, eng.getStateSnapshot().currentReachDigit, "SEVEN_REWRITE_HIT should rewrite reach digit to 7");
                assertTrue(eng.getStateSnapshot().doubleReach, "SEVEN_REWRITE_HIT should activate multi-line upgrade");
            }
            if (check.flag() == MiningPachinkoEngine.DebugForce.RESERVE_STRIKE_HIT) {
                assertEquals(MiningPachinkoStaging.ReserveColor.GOLD, eng.getStateSnapshot().digestingReserveColor,
                        "RESERVE_STRIKE_HIT should promote digesting reserve to GOLD");
            }
        }
    }

    @Test
    void pushMashHoldChargesAuraAndAutoAdvancesOnTimeout() {
        // 1. Mashing PUSH button charges pushCharge 0 -> 10, escalates pushAuraTier, and triggers P-Flash on jackpot
        MiningPachinkoState mash = new MiningPachinkoState();
        mash.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
        mash.pushMashMode = true;
        mash.pushMaxAuraTier = 4;
        mash.currentSpinJackpot = true;
        mash.currentSpinReach = true;
        mash.currentSpinBonus = MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
        mash.currentPickaxe = MiningPachinkoSpec.PickaxeTier.GOLDEN;
        MiningPachinkoEngine mashEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, mash, new SlotStats(), () -> 5
        );
        RecordingContext ctx = new RecordingContext();
        MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();
        for (int i = 0; i < 4; i++) {
            mashEngine.handleClick(45, 65, false, i * 100L, ctx);
            assertEquals(MiningPachinkoState.Phase.PUSH_CHANCE, mashEngine.getStateSnapshot().phase);
            assertEquals((i + 1) * 2, mashEngine.getStateSnapshot().pushCharge);
            assertEquals(128 * 128, renderer.render(mashEngine, i, -1, -1).length);
        }
        // 5th click reaches PUSH_CHARGE_MAX (10), triggers P-Flash + enters REACH_REVEAL
        mashEngine.handleClick(45, 65, false, 500L, ctx);
        MiningPachinkoState afterMax = mashEngine.getStateSnapshot();
        assertEquals(MiningPachinkoState.Phase.REACH_REVEAL, afterMax.phase);
        assertEquals(4, afterMax.pushAuraTier);
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_P_FLASH));
        assertTrue(afterMax.currentPickaxe.ordinal() >= MiningPachinkoSpec.PickaxeTier.DIAMOND.ordinal());

        // 2. Timeout auto-advances PUSH_CHANCE even if player never presses
        MiningPachinkoState idlePush = new MiningPachinkoState();
        idlePush.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
        idlePush.pushMashMode = true;
        idlePush.currentSpinJackpot = false;
        idlePush.currentSpinReach = true;
        MiningPachinkoEngine timeoutEngine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID, 3, idlePush, new SlotStats(), () -> 5
        );
        Random rng = new Random(12L);
        for (int t = 0; t < 80; t++) {
            timeoutEngine.tickWithRandom(t, rng, ctx);
            if (timeoutEngine.getStateSnapshot().phase == MiningPachinkoState.Phase.REACH_REVEAL) {
                break;
            }
        }
        assertEquals(MiningPachinkoState.Phase.REACH_REVEAL, timeoutEngine.getStateSnapshot().phase,
                "PUSH mash mode must auto-advance to REACH_REVEAL on timeout");
    }

    @Test
    void woodenPickaxeBiomeParticlesAndDisplayNamePolish() {
        // 1. RUSH_ENTRY_3R displayName is standardized to English
        assertEquals("3R RUSH ENTRY", MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R.displayName());

        // 2. WOODEN pickaxe appears in normal non-reach miss spins (~25%)
        Random rng = new Random(77L);
        int woodenCount = 0;
        for (int i = 0; i < 400; i++) {
            MiningPachinkoSpec.SpinResult miss = new MiningPachinkoSpec.SpinResult(false, false, MiningPachinkoSpec.BonusType.NONE);
            MiningPachinkoStaging.ReserveEntry entry = MiningPachinkoStaging.buildReserveEntry(
                    rng, miss, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
            );
            if (entry.pickaxe() == MiningPachinkoSpec.PickaxeTier.WOODEN) {
                woodenCount++;
            }
        }
        assertTrue(woodenCount > 60 && woodenCount < 140,
                "WOODEN pickaxe should appear ~25% on normal non-reach misses (actual: " + woodenCount + "/400)");

        // 3. Cave biomes emit distinct entry particles
        record BiomeParticle(MiningPachinkoSpec.CaveBiome biome, String particle) {}
        for (BiomeParticle bp : List.of(
                new BiomeParticle(MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE, "campfire_cosy_smoke"),
                new BiomeParticle(MiningPachinkoSpec.CaveBiome.LUSH_CAVE, "happy_villager"),
                new BiomeParticle(MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE, "end_rod")
        )) {
            MiningPachinkoState st = new MiningPachinkoState();
            st.coin = 250;
            st.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                    false, false, MiningPachinkoSpec.BonusType.NONE,
                    MiningPachinkoStaging.ReserveColor.BLUE, false, 0,
                    MiningPachinkoSpec.PickaxeTier.STONE, bp.biome(),
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                    false, false, 2, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
            ));
            MiningPachinkoEngine eng = new MiningPachinkoEngine(
                    MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
            );
            RecordingContext ctx = new RecordingContext();
            eng.tickWithRandom(1L, rng, ctx);
            assertTrue(ctx.particles.contains(bp.particle()),
                    "Biome " + bp.biome() + " should emit " + bp.particle() + " (actual: " + ctx.particles + ")");
        }

        // 4. Legacy JSON without new excitement fields deserializes cleanly
        String legacyJson = "{\"coin\":100,\"mode\":\"OVERWORLD_NORMAL\",\"phase\":\"IDLE\"}";
        MiningPachinkoState parsed = MiningPachinkoState.fromJson(legacyJson);
        assertEquals(100, parsed.coin);
        assertFalse(parsed.countdownActive);
        assertFalse(parsed.pushMashMode);
        assertFalse(parsed.pFlashPending);
        assertNull(parsed.reserveStrikeTargetColor);
    }

    @Test
    void codeRabbitReviewFixesProtectReserveGradeSpProgressAndMultiLineDigits() {
        Random rng = new Random(20261217L);

        // 1. Reserve strike never downgrades an already-promoted GOLD reserve to RED, while GREEN -> RED still upgrades
        MiningPachinkoStaging.ReserveEntry greenWithRedStrike = new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R,
                MiningPachinkoStaging.ReserveColor.GREEN, false, 0,
                MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                false, false, 7, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, false,
                MiningPachinkoSpec.SuddenEvent.NONE, false, false,
                MiningPachinkoStaging.ReserveColor.RED, false, false, false, false
        );
        // Simulate entry-time 2-step promotion GREEN -> GOLD
        MiningPachinkoStaging.ReserveEntry promotedGold = greenWithRedStrike.withColor(MiningPachinkoStaging.ReserveColor.GOLD);
        assertNull(promotedGold.inSpinPromoteTo(), "withColor(GOLD) should clear lower inSpinPromoteTo=RED");

        // Even if a stale entry had color=GOLD and inSpinPromoteTo=RED directly, engine must never downgrade it
        MiningPachinkoStaging.ReserveEntry staleGold = new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R,
                MiningPachinkoStaging.ReserveColor.GOLD, false, 0,
                MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                false, false, 7, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL, false,
                MiningPachinkoSpec.SuddenEvent.NONE, false, false,
                MiningPachinkoStaging.ReserveColor.RED, false, false, false, false
        );
        MiningPachinkoState goldSt = new MiningPachinkoState();
        goldSt.coin = 250;
        goldSt.hesoReserves.add(staleGold);
        MiningPachinkoEngine goldEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, goldSt, new SlotStats(), () -> 5);
        RecordingContext goldCtx = new RecordingContext();
        for (int t = 0; t < 20; t++) {
            goldEng.tickWithRandom(t, rng, goldCtx);
            assertEquals(MiningPachinkoStaging.ReserveColor.GOLD, goldEng.getStateSnapshot().digestingReserveColor,
                    "GOLD reserve must never downgrade to RED during spin");
        }
        assertFalse(goldCtx.playedSounds.contains(SlotSound.MINING_RESERVE_HIT));

        // Unpromoted GREEN -> RED still upgrades
        MiningPachinkoState greenSt = new MiningPachinkoState();
        greenSt.coin = 250;
        greenSt.hesoReserves.add(greenWithRedStrike);
        MiningPachinkoEngine greenEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, greenSt, new SlotStats(), () -> 5);
        RecordingContext greenCtx = new RecordingContext();
        for (int t = 0; t < 20; t++) {
            greenEng.tickWithRandom(t, rng, greenCtx);
        }
        assertEquals(MiningPachinkoStaging.ReserveColor.RED, greenEng.getStateSnapshot().digestingReserveColor,
                "GREEN reserve should upgrade to RED on reserve strike");
        assertTrue(greenCtx.playedSounds.contains(SlotSound.MINING_RESERVE_HIT));

        // 2. P-Flash in STRUCTURE_SP Act 3 does NOT rewind phaseTicks back to 0 (no Act 1 replay)
        MiningPachinkoState spState = new MiningPachinkoState();
        spState.coin = 250;
        spState.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        spState.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
        spState.phaseTicks = 68; // Next tick hits Act 3 (69) and triggers P-Flash
        spState.pickaxeDropTicks = 0;
        spState.currentSpinJackpot = true;
        spState.currentSpinReach = true;
        spState.currentSpinHasPush = false;
        spState.pFlashPending = true;
        spState.currentStructure = MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
        spState.currentReachDigit = 7;
        MiningPachinkoEngine spEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, spState, new SlotStats(), () -> 5);
        RecordingContext spCtx = new RecordingContext();
        spEng.tickWithRandom(1L, rng, spCtx); // tick 69 -> triggers P-Flash (sets pickaxeDropTicks=18)
        assertTrue(spCtx.playedSounds.contains(SlotSound.MINING_P_FLASH));
        assertTrue(spEng.getStateSnapshot().pickaxeDropTicks > 0);
        int prevPhaseTicks = spEng.getStateSnapshot().phaseTicks;
        for (int t = 2; t <= 12; t++) {
            spEng.tickWithRandom(t, rng, spCtx);
            int curTicks = spEng.getStateSnapshot().phaseTicks;
            assertTrue(curTicks > prevPhaseTicks,
                    "STRUCTURE_SP phaseTicks must advance monotonically after Act 3 P-Flash (prev=" + prevPhaseTicks + ", cur=" + curTicks + ")");
            prevPhaseTicks = curTicks;
        }

        // 3. multiLineUpgrade always produces 2+ active paylines (never falls back to 1-line digit 5)
        assertFalse(MiningPachinkoStaging.hasMultiLineCandidate(5));
        int multiChecked = 0;
        for (int i = 0; i < 40_000; i++) {
            MiningPachinkoSpec.SpinResult res = MiningPachinkoSpec.drawSpin(rng, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL);
            MiningPachinkoStaging.ReserveEntry entry = MiningPachinkoStaging.buildReserveEntry(
                    rng, res, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
            );
            if (entry.multiLineUpgrade()) {
                multiChecked++;
                int[] idx = MiningPachinkoStaging.pickMultiLineReachIndices(rng, entry.reachDigit(), entry.jackpot());
                assertTrue(MiningPachinkoStaging.evaluateReachLines(idx[0], idx[2]).size() >= 2,
                        "multiLineUpgrade must guarantee 2+ paylines for digit " + entry.reachDigit());
            }
        }
        assertTrue(multiChecked > 50, "Should verify many multiLineUpgrade draws (checked: " + multiChecked + ")");
    }

    @Test
    void yutimeTriggersAt500NormalSpinsEnters100SpinRushAndResetsCleanly() {
        Random rng = new Random(500L);
        MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        // 1. 499 normal misses do NOT trigger Yutime; 500th normal miss triggers YUTIME_ENTRY -> DEEPSLATE_RUSH ST 100
        MiningPachinkoState st = new MiningPachinkoState();
        st.coin = 250;
        st.lockedBallsPerMedal = 5;
        st.yutimeNormalSpins = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - 2; // 498 -> remaining 2 (emphasis active!)
        // Verify countdown badge & emphasis render cleanly at remaining 100, 30, and 2
        MiningPachinkoEngine eng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5);
        assertEquals(128 * 128, renderer.render(eng, 4L, -1, -1).length);

        MiningPachinkoStaging.ReserveEntry miss = new MiningPachinkoStaging.ReserveEntry(
                false, false, MiningPachinkoSpec.BonusType.NONE,
                MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
        );
        st.hesoReserves.add(miss);
        st.hesoReserves.add(miss);

        RecordingContext ctx = new RecordingContext();
        boolean sawYutimeEntry = false;
        boolean saw499 = false;
        for (long t = 0; t < 300; t++) {
            eng.tickWithRandom(t, rng, ctx);
            MiningPachinkoState snap = eng.getStateSnapshot();
            if (snap.yutimeNormalSpins == MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - 1
                    && snap.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                saw499 = true;
            }
            if (snap.phase == MiningPachinkoState.Phase.YUTIME_ENTRY) {
                sawYutimeEntry = true;
                assertEquals(128 * 128, renderer.render(eng, t, -1, -1).length);
            }
            if (snap.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH && snap.phase == MiningPachinkoState.Phase.IDLE) {
                break;
            }
        }
        MiningPachinkoState afterYt = eng.getStateSnapshot();
        assertTrue(saw499, "499th normal miss should increment yutimeNormalSpins to 499 without triggering yet");
        assertTrue(sawYutimeEntry, "500th normal miss should enter YUTIME_ENTRY");
        assertTrue(ctx.playedSounds.contains(SlotSound.MINING_YUTIME_TRIGGER));
        assertEquals(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, afterYt.mode);
        assertEquals(MiningPachinkoSpec.YUTIME_ST_SPINS, afterYt.stRemaining);
        assertTrue(afterYt.yutimeActive);
        assertEquals(0, afterYt.yutimeNormalSpins);
        assertTrue(ctx.startedBgms.contains(SlotSound.MINING_DEEPSLATE_RUSH_BGM));
        String header = eng.getOverlayLines(10L).stream()
                .filter(l -> l.id().equals("header") && l.text() != null)
                .map(l -> plain.serialize(l.text())).findFirst().orElse("");
        assertTrue(header.contains("YT") && header.contains("100"), "Yutime header should display YT and 100: " + header);

        // 2. Self-hit on spin 500 prioritizes jackpot and resets yutimeNormalSpins to 0 (no YUTIME_ENTRY)
        MiningPachinkoState hitSt = new MiningPachinkoState();
        hitSt.coin = 250;
        hitSt.yutimeNormalSpins = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - 1;
        hitSt.hesoReserves.add(new MiningPachinkoStaging.ReserveEntry(
                true, true, MiningPachinkoSpec.BonusType.NORMAL_3R,
                MiningPachinkoStaging.ReserveColor.GOLD, false, 0,
                MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.GOLD,
                false, false, 4, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
        ));
        MiningPachinkoEngine hitEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, hitSt, new SlotStats(), () -> 5);
        RecordingContext hitCtx = new RecordingContext();
        for (long t = 0; t < 250; t++) {
            hitEng.tickWithRandom(t, rng, hitCtx);
            assertNotEquals(MiningPachinkoState.Phase.YUTIME_ENTRY, hitEng.getStateSnapshot().phase);
            if (hitEng.isJackpotPhase()) {
                break;
            }
        }
        assertTrue(hitEng.isJackpotPhase(), "500th spin jackpot should enter jackpot directly");
        assertEquals(0, hitEng.getStateSnapshot().yutimeNormalSpins);
        assertFalse(hitEng.getStateSnapshot().yutimeActive);

        // 3. DebugForce.YUTIME_TRIGGER triggers Yutime cleanly on next normal spin
        MiningPachinkoState dbgSt = new MiningPachinkoState();
        dbgSt.coin = 250;
        dbgSt.hesoReserves.add(miss);
        MiningPachinkoEngine dbgEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, dbgSt, new SlotStats(), () -> 5);
        dbgEng.setDebugForce(MiningPachinkoEngine.DebugForce.YUTIME_TRIGGER);
        RecordingContext dbgCtx = new RecordingContext();
        for (long t = 0; t < 250; t++) {
            dbgEng.tickWithRandom(t, rng, dbgCtx);
            if (dbgEng.getStateSnapshot().yutimeActive) {
                break;
            }
        }
        assertTrue(dbgEng.getStateSnapshot().yutimeActive, "DebugForce.YUTIME_TRIGGER should enter Yutime");
        assertEquals(MiningPachinkoSpec.YUTIME_ST_SPINS, dbgEng.getStateSnapshot().stRemaining);

        // 4. cancelPlay() during YUTIME_ENTRY cancels only the presentation and preserves the granted 100-spin Yutime
        MiningPachinkoState cancelSt = new MiningPachinkoState();
        cancelSt.coin = 250;
        cancelSt.yutimeNormalSpins = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - 1;
        cancelSt.hesoReserves.add(miss);
        MiningPachinkoEngine cancelEng = new MiningPachinkoEngine(MiningPachinkoMachineType.ID, 3, cancelSt, new SlotStats(), () -> 5);
        RecordingContext cancelCtx = new RecordingContext();
        for (long t = 0; t < 200; t++) {
            cancelEng.tickWithRandom(t, rng, cancelCtx);
            if (cancelEng.getStateSnapshot().phase == MiningPachinkoState.Phase.YUTIME_ENTRY) {
                break;
            }
        }
        assertEquals(MiningPachinkoState.Phase.YUTIME_ENTRY, cancelEng.getStateSnapshot().phase);
        cancelEng.cancelPlay();
        MiningPachinkoState afterCancel = cancelEng.getStateSnapshot();
        assertEquals(MiningPachinkoState.Phase.IDLE, afterCancel.phase);
        assertEquals(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH, afterCancel.mode,
                "cancelPlay during YUTIME_ENTRY must preserve DEEPSLATE_RUSH mode");
        assertEquals(MiningPachinkoSpec.YUTIME_ST_SPINS, afterCancel.stRemaining,
                "cancelPlay during YUTIME_ENTRY must preserve 100-spin Yutime ST");
        assertTrue(afterCancel.yutimeActive, "cancelPlay during YUTIME_ENTRY must preserve yutimeActive");

        // 5. Legacy JSON without yutime fields deserializes cleanly
        MiningPachinkoState legacy = MiningPachinkoState.fromJson("{\"coin\":50,\"mode\":\"OVERWORLD_NORMAL\",\"phase\":\"IDLE\"}");
        assertEquals(0, legacy.yutimeNormalSpins);
        assertFalse(legacy.yutimeActive);
    }

    @Test
    void handleClickIgnoresAttackClicksOnAllButtons() {
        MiningPachinkoState state = new MiningPachinkoState();
        state.coin = 250;
        state.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
        MiningPachinkoEngine engine = new MiningPachinkoEngine(
                MiningPachinkoMachineType.ID,
                3,
                state,
                new SlotStats(),
                () -> 5
        );

        int[] lendCount = {0};
        int[] withdrawCount = {0};
        int[] cashoutCount = {0};
        MachineContext trackingContext = new MachineContext() {
            @Override
            public void playSound(SlotSound sound) {
            }

            @Override
            public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {
            }

            @Override
            public void playPlayerSound(Key soundKey, float volume, float pitch) {
            }

            @Override
            public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
            }

            @Override
            public void requestLend() {
                lendCount[0]++;
            }

            @Override
            public void requestCashout() {
                cashoutCount[0]++;
            }

            @Override
            public void requestWithdraw() {
                withdrawCount[0]++;
            }
        };

        // Attack clicks must be completely ignored for all buttons
        engine.handleClick(118, 20, true, 1000L, trackingContext); // LEND_COINS
        engine.handleClick(118, 50, true, 1000L, trackingContext); // WITHDRAW_MEDAL
        engine.handleClick(118, 80, true, 1000L, trackingContext); // CASHOUT
        engine.handleClick(50, 68, true, 1000L, trackingContext);  // PUSH_BUTTON

        assertEquals(0, lendCount[0], "Attack click on LEND_COINS must be ignored");
        assertEquals(0, withdrawCount[0], "Attack click on WITHDRAW_MEDAL must be ignored");
        assertEquals(0, cashoutCount[0], "Attack click on CASHOUT must be ignored");
        assertEquals(MiningPachinkoState.Phase.PUSH_CHANCE, engine.getStateSnapshot().phase,
                "Attack click on PUSH_BUTTON must not advance PUSH_CHANCE");

        // Regular (non-attack) clicks continue to work
        engine.handleClick(118, 20, false, 1000L, trackingContext);
        engine.handleClick(118, 50, false, 1000L, trackingContext);
        engine.handleClick(118, 80, false, 1000L, trackingContext);

        assertEquals(1, lendCount[0]);
        assertEquals(1, withdrawCount[0]);
        assertEquals(1, cashoutCount[0]);
    }
}
