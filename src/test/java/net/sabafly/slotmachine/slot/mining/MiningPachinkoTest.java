package net.sabafly.slotmachine.slot.mining;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.SlotStats;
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
        int spins = 200_000;
        int sakibareTotal = 0;
        int sakibareWins = 0;
        int pseudo3Total = 0;
        int pseudo3Wins = 0;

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
        }

        double sakibareRel = (double) sakibareWins / sakibareTotal;
        double pseudo3Rel = (double) pseudo3Wins / pseudo3Total;
        assertTrue(sakibareRel > 0.37 && sakibareRel < 0.50,
                "Sakibare reliability should be ~43% (actual: " + sakibareRel + ")");
        assertTrue(pseudo3Rel > 0.42 && pseudo3Rel < 0.58,
                "Pseudo-3 reliability should be ~50% (actual: " + pseudo3Rel + ")");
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
        assertTrue(idleMechA.rightOffset() <= -0.45 && idleMechA.upOffset() >= 0.20,
                "Idle pickaxe_mech should sit cleanly near map (1,36)");
        assertEquals("diamond_pickaxe", idleMechA.itemKey(), "Normal mode mech should stay fixed luxury diamond_pickaxe");
        assertEquals("wooden_pickaxe", idleHand.itemKey(), "hand_pickaxe should independently reflect currentPickaxe tier");
        assertTrue(idleHand.rightOffset() > 0.05 && idleHand.rightOffset() < 0.18
                        && idleHand.upOffset() > -0.15 && idleHand.upOffset() < -0.04,
                "3D hand_pickaxe should sit inside LCD bottom-right clear of Denchu");

        // 4. During STRUCTURE_SP swing-down, pickaxe_mech slams toward center with steep roll & zero wobble
        MiningPachinkoState spState = new MiningPachinkoState();
        spState.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
        spState.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
        spState.phaseTicks = 12;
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
        OverlayItem spMech = spEngine.getOverlayItems(15L).stream().filter(i -> i.id().equals("pickaxe_mech")).findFirst().orElseThrow();
        OverlayItem spHandA = spEngine.getOverlayItems(1L).stream().filter(i -> i.id().equals("hand_pickaxe")).findFirst().orElseThrow();
        OverlayItem spHandB = spEngine.getOverlayItems(3L).stream().filter(i -> i.id().equals("hand_pickaxe")).findFirst().orElseThrow();

        assertEquals("netherite_pickaxe", spMech.itemKey(), "RUSH mode mech should be fixed luxury netherite_pickaxe");
        assertTrue(spMech.upOffset() < idleMechA.upOffset() - 0.10, "Swinging pickaxe_mech should slam downward");
        assertTrue(spMech.rightOffset() > idleMechA.rightOffset() + 0.30, "Swinging pickaxe_mech should swing into center");
        assertTrue(spMech.scale() > idleMechA.scale(), "Swinging pickaxe_mech should enlarge");
        assertTrue(spMech.rollRadians() < -0.9f, "Swinging pickaxe_mech should rotate sharply downward");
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
        assertTrue(rushEngine.getStateSnapshot().tunnelAdvanceTicks > 0 || ctx.playedSounds.contains(SlotSound.MINING_DIG_HIT),
                "RUSH round should continuously dig forward");
    }
}
