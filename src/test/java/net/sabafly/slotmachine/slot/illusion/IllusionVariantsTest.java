// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.sound.SlotSound;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class IllusionVariantsTest {

    private static final class RecordingContext implements MachineContext {
        final List<SlotSound> sounds = new ArrayList<>();
        final List<SlotSound> bgms = new ArrayList<>();
        final List<Integer> bgmBarDelays = new ArrayList<>();

        @Override
        public void playSound(SlotSound sound) {
            sounds.add(sound);
        }

        @Override
        public void playSound(SlotSound sound, int delayTicks, Runnable onComplete) {
            sounds.add(sound);
            if (onComplete != null) {
                onComplete.run();
            }
        }

        @Override
        public void playPlayerSound(net.kyori.adventure.key.Key soundKey, float volume, float pitch) {
        }

        @Override
        public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, SlotSound endSound) {
            bgms.add(loopSound);
            bgmBarDelays.add(barDelayTicks);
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
    }

    @Test
    void registrySupportsClassicMyIllusionVAndFunkyIllusion2() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        registry.register(new IllusionMachineType());
        registry.register(new IllusionMachineType(IllusionVariant.MY_ILLUSION_V));
        registry.register(new IllusionMachineType(IllusionVariant.FUNKY_ILLUSION_2));

        assertNotNull(registry.get(IllusionMachineType.ID));
        assertNotNull(registry.get(IllusionMachineType.MY_ILLUSION_V_ID));
        assertNotNull(registry.get(IllusionMachineType.FUNKY_ILLUSION_2_ID));
        assertEquals("MY ILLUSION V", registry.get(IllusionMachineType.MY_ILLUSION_V_ID).displayName());
        assertEquals("FUNKY ILLUSION 2", registry.get(IllusionMachineType.FUNKY_ILLUSION_2_ID).displayName());
    }

    @Test
    void settingTablesMatchRealMachineProbabilitiesAndCharacteristics() {
        // My Illusion V Setting 6: BIG = 286/65536 (~1/229.1), REG = 286/65536 (~1/229.1) -> exact 1:1
        Setting my6 = SettingSet.MY_ILLUSION_V.get(6);
        int my6Big = my6.big() + my6.bigCherry();
        int my6Reg = my6.reg() + my6.regCherry();
        assertEquals(286, my6Big);
        assertEquals(286, my6Reg);
        assertEquals(11579, my6.grape());

        // Funky Illusion 2 Setting 6: BIG = 298/65536 (~1/219.9) > REG = 250/65536 (~1/262.1) -> BIG-heavy
        Setting fk6 = SettingSet.FUNKY_ILLUSION_2.get(6);
        int fk6Big = fk6.big() + fk6.bigCherry();
        int fk6Reg = fk6.reg() + fk6.regCherry();
        assertEquals(298, fk6Big);
        assertEquals(250, fk6Reg);
        assertTrue(fk6Big > fk6Reg);

        // Setting 1..6 bonus total strictly increases
        for (SettingSet set : List.of(SettingSet.MY_ILLUSION_V, SettingSet.FUNKY_ILLUSION_2)) {
            int prev = 0;
            for (int s = 1; s <= SettingSet.MAX_SETTING; s++) {
                Setting st = set.get(s);
                int total = st.big() + st.bigCherry() + st.reg() + st.regCherry();
                assertTrue(total > prev, set + " setting " + s + " should have higher bonus rate than setting " + (s - 1));
                prev = total;
            }
        }
    }

    @Test
    void bigBonusMaxCoinsDifferBetweenClassicAnd6thGenVariants() {
        assertEquals(294, IllusionVariant.CLASSIC.bigBonusMaxCoins());
        assertEquals(280, IllusionVariant.MY_ILLUSION_V.bigBonusMaxCoins());
        assertEquals(280, IllusionVariant.FUNKY_ILLUSION_2.bigBonusMaxCoins());
        assertEquals(112, IllusionVariant.MY_ILLUSION_V.regularBonusMaxCoins());
        assertEquals(112, IllusionVariant.FUNKY_ILLUSION_2.regularBonusMaxCoins());

        // Verify MY_ILLUSION_V finishes BIG at 280 coins paid out
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 20;
        ram.bonusFlag = Flag.F_BB;
        ram.bonusCoinCount = 279;
        ram.payOut = 1;
        ram.premiumEffect = IllusionPremiumEffect.MY_RAINBOW;
        IllusionEngine engine = new IllusionEngine(IllusionVariant.MY_ILLUSION_V, 6, ram, new SlotStats());

        assertTrue(engine.processPayoutTick(0));
        assertFalse(engine.isBonusNow());
        assertEquals(IllusionPremiumEffect.NONE, engine.getActivePremiumEffect());
    }

    @Test
    void premiumEffectsSelectDedicatedSoundsAndSpecialBgms() {
        // Classic normal BIG -> Can-Can; 100G chain BIG -> Turkish March
        assertEquals(
                SlotSound.BIG_BGM,
                IllusionVariant.CLASSIC.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, false)
        );
        assertEquals(
                SlotSound.CLASSIC_SPECIAL_BGM,
                IllusionVariant.CLASSIC.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, true)
        );

        // My Illusion V Torappi -> Toy Soldiers special BGM
        assertEquals(
                SlotSound.MY_ILLUSION_SPECIAL_BGM,
                IllusionVariant.MY_ILLUSION_V.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.MY_TORAPPI, false)
        );
        assertEquals(
                SlotSound.MY_ILLUSION_BIG_BGM,
                IllusionVariant.MY_ILLUSION_V.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, false)
        );
        assertEquals(
                SlotSound.MY_ILLUSION_SPECIAL_BGM,
                IllusionVariant.MY_ILLUSION_V.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, true)
        );

        // Funky Illusion 2 Marokichi -> Waltz BGM; Gako Machinegun or 100G chain -> Gunkan BGM
        assertEquals(
                SlotSound.FUNKY_WALTZ_BGM,
                IllusionVariant.FUNKY_ILLUSION_2.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.FUNKY_MAROKICHI, false)
        );
        assertEquals(
                SlotSound.FUNKY_GUNKAN_BGM,
                IllusionVariant.FUNKY_ILLUSION_2.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.FUNKY_GAKO_MACHINEGUN, false)
        );
        assertEquals(
                SlotSound.FUNKY_GUNKAN_BGM,
                IllusionVariant.FUNKY_ILLUSION_2.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, true)
        );
        assertEquals(
                SlotSound.FUNKY_BIG_BGM,
                IllusionVariant.FUNKY_ILLUSION_2.bonusBgmSound(Flag.F_BB, IllusionPremiumEffect.NONE, false)
        );

        // onLoad starts variant BGM
        IllusionRamData ram = new IllusionRamData();
        ram.bonusFlag = Flag.F_BB;
        ram.premiumEffect = IllusionPremiumEffect.FUNKY_MAROKICHI;
        IllusionEngine funky = new IllusionEngine(IllusionVariant.FUNKY_ILLUSION_2, 6, ram, new SlotStats());
        RecordingContext ctx = new RecordingContext();
        funky.onLoad(ctx);
        assertEquals(List.of(SlotSound.FUNKY_WALTZ_BGM), ctx.bgms);
    }

    @Test
    void premiumEffectsOnlyRollOnBigNeverOnReg() {
        Random rng = new Random(2026L);
        int myPremiums = 0;
        int funkyPremiums = 0;
        for (int i = 0; i < 500; i++) {
            if (IllusionVariant.MY_ILLUSION_V.rollPremiumForBig(rng).isActive()) myPremiums++;
            if (IllusionVariant.FUNKY_ILLUSION_2.rollPremiumForBig(rng).isActive()) funkyPremiums++;
            assertEquals(IllusionPremiumEffect.NONE, IllusionVariant.CLASSIC.rollPremiumForBig(rng));
        }
        assertTrue(myPremiums >= 100 && myPremiums <= 210, "MyIllusion V premium rate ~30%, got " + myPremiums);
        assertTrue(funkyPremiums >= 120 && funkyPremiums <= 230, "Funky 2 premium rate ~35%, got " + funkyPremiums);
    }

    @Test
    void ramPersistenceSupportsPremiumStateAndLegacyJsonCompat() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 35;
        ram.bonusAnnounced = true;
        ram.premiumEffect = IllusionPremiumEffect.MY_RAINBOW;
        ram.gamesSinceLastBonus = 42;
        ram.bonusChainSpecial = true;

        IllusionMachineType type = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V);
        IllusionEngine engine = new IllusionEngine(IllusionVariant.MY_ILLUSION_V, 6, ram, new SlotStats());
        MachineSnapshot snap = engine.snapshot();
        IllusionEngine restored = (IllusionEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());

        assertEquals(IllusionVariant.MY_ILLUSION_V, restored.getVariant());
        assertEquals(IllusionPremiumEffect.MY_RAINBOW, restored.getActivePremiumEffect());
        assertEquals(42, restored.getRamSnapshot().gamesSinceLastBonus);
        assertTrue(restored.getRamSnapshot().bonusChainSpecial);

        // Legacy JSON without premiumEffect / gamesSinceLastBonus / bonusChainSpecial
        String legacyJson = "{\"bonusCoinCount\":0,\"bonusAnnounced\":true,\"replay\":false,\"currentBet\":3,\"lastBet\":3}";
        IllusionRamData legacy = IllusionRamData.fromState(20, 0, 0, 100, legacyJson);
        assertEquals(IllusionPremiumEffect.NONE, legacy.premiumEffect);
        assertEquals(0, legacy.gamesSinceLastBonus);
        assertFalse(legacy.bonusChainSpecial);
    }

    @Test
    void rendererProducesDistinctFramesForVariantsAndAllPremiumEffects() {
        IllusionScreenRenderer renderer = new IllusionScreenRenderer();

        IllusionEngine classic = new IllusionEngine(IllusionVariant.CLASSIC, 2);
        IllusionEngine myJug = new IllusionEngine(IllusionVariant.MY_ILLUSION_V, 6);
        IllusionEngine funky = new IllusionEngine(IllusionVariant.FUNKY_ILLUSION_2, 6);

        byte[] classicBytes = renderer.render(classic, 10L, -1, -1);
        byte[] myBytes = renderer.render(myJug, 10L, -1, -1);
        byte[] funkyBytes = renderer.render(funky, 10L, -1, -1);

        assertEquals(128 * 128, classicBytes.length);
        assertEquals(128 * 128, myBytes.length);
        assertEquals(128 * 128, funkyBytes.length);
        assertFalse(Arrays.equals(classicBytes, myBytes));
        assertFalse(Arrays.equals(classicBytes, funkyBytes));
        assertFalse(Arrays.equals(myBytes, funkyBytes));

        // Render every premium effect cleanly
        for (IllusionPremiumEffect effect : IllusionPremiumEffect.values()) {
            IllusionRamData ram = new IllusionRamData();
            ram.bonusAnnounced = true;
            ram.premiumEffect = effect;
            IllusionVariant v = effect.name().startsWith("FUNKY_")
                    ? IllusionVariant.FUNKY_ILLUSION_2
                    : (effect.name().startsWith("MY_") ? IllusionVariant.MY_ILLUSION_V : IllusionVariant.CLASSIC);
            IllusionEngine eng = new IllusionEngine(v, 6, ram, new SlotStats());
            byte[] frame = renderer.render(eng, 12L, -1, -1);
            assertEquals(128 * 128, frame.length);
        }

        // Button hitboxes remain non-overlapping
        IllusionScreenRenderer.ButtonAction[] actions = IllusionScreenRenderer.ButtonAction.values();
        for (int i = 0; i < actions.length; i++) {
            for (int j = i + 1; j < actions.length; j++) {
                IllusionScreenRenderer.ButtonAction a = actions[i];
                IllusionScreenRenderer.ButtonAction b = actions[j];
                boolean overlaps = a.x < b.x + b.width && a.x + a.width > b.x
                        && a.y < b.y + b.height && a.y + a.height > b.y;
                assertFalse(overlaps, "Overlap between " + a + " and " + b);
            }
        }
    }

    @Test
    void funkyHeaderTitleMatchesBrandNameAndResetClearsVariantState() {
        assertEquals("MY ILLUSION V", IllusionVariant.MY_ILLUSION_V.headerTitle());
        assertEquals("FUNKY ILLUSION 2", IllusionVariant.FUNKY_ILLUSION_2.headerTitle());

        IllusionRamData ram = new IllusionRamData(50, 0, 0, null, 42, 0, null, false, false);
        ram.premiumEffect = IllusionPremiumEffect.MY_RAINBOW;
        ram.gamesSinceLastBonus = 37;
        ram.bonusChainSpecial = true;
        ram.hasBonusHistory = true;
        IllusionEngine engine = new IllusionEngine(IllusionVariant.MY_ILLUSION_V, 6, ram, new SlotStats());

        engine.resetRam();
        IllusionRamData reset = engine.getRamSnapshot();
        assertEquals(IllusionPremiumEffect.NONE, reset.premiumEffect);
        assertEquals(0, reset.gamesSinceLastBonus);
        assertFalse(reset.bonusChainSpecial);
        assertFalse(reset.hasBonusHistory);
        assertEquals(IllusionPremiumEffect.NONE, engine.getActivePremiumEffect());
    }

    private static void spinUntilBigStartsViaClick(IllusionEngine engine, RecordingContext ctx) {
        var lever = IllusionScreenRenderer.ButtonAction.START_LEVER;
        var stops = List.of(
                IllusionScreenRenderer.ButtonAction.STOP_LEFT,
                IllusionScreenRenderer.ButtonAction.STOP_CENTER,
                IllusionScreenRenderer.ButtonAction.STOP_RIGHT
        );
        long t = 10_000L;
        for (int attempt = 0; attempt < 15 && engine.getRamSnapshot().bonusFlag == null; attempt++) {
            if (engine.getCurrentBet() < engine.getMaxBet() && !engine.getRamSnapshot().replay) {
                engine.betMax();
            }
            t += 5_000L; // clear 4.1s spin wait
            engine.handleClick(lever.x + 1, lever.y + 1, false, t, ctx);
            ReelPosition[] positions = ReelPosition.values();
            for (int i = 0; i < 3; i++) {
                Reel reel = engine.getReel(positions[i]);
                for (int step = 0; step < 120; step++) {
                    t += 30L;
                    engine.advanceReels(t);
                    if (reel.getPattern(1) == WheelPattern.SEVEN) {
                        break;
                    }
                }
                var btn = stops.get(i);
                engine.handleClick(btn.x + 1, btn.y + 1, false, t, ctx);
            }
            // Drain any small-role payout before next attempt
            while (engine.getRamSnapshot().payOut > 0) {
                t += 100L;
                engine.processPayoutTick(t);
            }
        }
    }

    @Test
    void firstBonusWithin100GamesIsNotTreatedAsChainAndBigLoopUsesVariantDelay() {
        // 1. First bonus at 10 games (hasBonusHistory == false) must NOT trigger bonusChainSpecial
        IllusionRamData firstRam = new IllusionRamData(50, 0, 0, new SpinOutcome(Flag.F_BB, false, true), 10, 0, null, true, false);
        firstRam.gamesSinceLastBonus = 10;
        firstRam.hasBonusHistory = false;
        IllusionEngine myEngine = new IllusionEngine(IllusionVariant.MY_ILLUSION_V, 6, firstRam, new SlotStats());
        RecordingContext ctx = new RecordingContext();

        assertEquals(IllusionEngine.BetResult.ACCEPTED, myEngine.betMax());
        spinUntilBigStartsViaClick(myEngine, ctx);

        IllusionRamData afterFirst = myEngine.getRamSnapshot();
        assertTrue(afterFirst.hasBonusHistory);
        assertFalse(afterFirst.bonusChainSpecial, "First bonus must not trigger chain BGM");
        assertEquals(List.of(0), ctx.bgmBarDelays);

        // 2. Classic variant BIG start now uses seamless exact-loop classical arrangement (barDelayTicks = 0)
        IllusionRamData classicRam = new IllusionRamData(50, 0, 0, new SpinOutcome(Flag.F_BB, false, true), 10, 0, null, true, false);
        IllusionEngine classicEngine = new IllusionEngine(IllusionVariant.CLASSIC, 2, classicRam, new SlotStats());
        RecordingContext classicCtx = new RecordingContext();
        assertEquals(IllusionEngine.BetResult.ACCEPTED, classicEngine.betMax());
        spinUntilBigStartsViaClick(classicEngine, classicCtx);
        assertEquals(List.of(0), classicCtx.bgmBarDelays);
    }

    @Test
    void classicBaseAndLightingMatchReelWindowDimensions() throws Exception {
        int expectedW = IllusionScreenRenderer.REEL_ICON_WIDTH * 3 + 2;  // 95
        int expectedH = IllusionScreenRenderer.REEL_ICON_HEIGHT * 3 + 2; // 44

        BufferedImage base;
        BufferedImage lighting;
        try (var bs = IllusionScreenRenderer.class.getResourceAsStream("/assets/illusion/classic/base.png");
             var ls = IllusionScreenRenderer.class.getResourceAsStream("/assets/illusion/classic/lighting.png")) {
            assertNotNull(bs);
            assertNotNull(ls);
            base = ImageIO.read(bs);
            lighting = ImageIO.read(ls);
        }

        // White reel window in classic/base.png must span exact y=16..59 (height 44) and x=16..110 (width 95)
        int minY = 128, maxY = -1;
        for (int y = 0; y < 128; y++) {
            int rgb = base.getRGB(64, y) & 0xFFFFFF;
            if (rgb == 0xF8F8F8) {
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
        }
        assertEquals(16, minY, "Classic base.png reel window top must start at y=16");
        assertEquals(16 + expectedH - 1, maxY, "Classic base.png reel window height must match reels (44px)");

        int minX = 128, maxX = -1;
        for (int x = 0; x < 128; x++) {
            int rgb = base.getRGB(x, 30) & 0xFFFFFF;
            if (rgb == 0xF8F8F8) {
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
            }
        }
        assertEquals(16, minX);
        assertEquals(16 + expectedW - 1, maxX);

        // classic/lighting.png non-transparent bounds must also match 95x44 at (16,16)
        int lMinX = 128, lMaxX = -1, lMinY = 128, lMaxY = -1;
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                if (((lighting.getRGB(x, y) >>> 24) & 0xFF) > 0) {
                    lMinX = Math.min(lMinX, x);
                    lMaxX = Math.max(lMaxX, x);
                    lMinY = Math.min(lMinY, y);
                    lMaxY = Math.max(lMaxY, y);
                }
            }
        }
        assertEquals(16, lMinX);
        assertEquals(16 + expectedW - 1, lMaxX);
        assertEquals(16, lMinY);
        assertEquals(16 + expectedH - 1, lMaxY);
    }

    @Test
    void highlightKeepsNonWinningCellsDimmedAndBlinksWinningCells() {
        IllusionScreenRenderer renderer = new IllusionScreenRenderer();
        IllusionEngine engine = new IllusionEngine(IllusionVariant.CLASSIC, 6);
        // Set highlight on CENTER line (row i=1, index=1) with 3-reel flag (e.g., GRAPE)
        try {
            var flagField = IllusionEngine.class.getDeclaredField("highlightFlag");
            var lineField = IllusionEngine.class.getDeclaredField("highlightLine");
            flagField.setAccessible(true);
            lineField.setAccessible(true);
            flagField.set(engine, Flag.F_GRAPE);
            lineField.set(engine, PayLine.CENTER);
        } catch (ReflectiveOperationException e) {
            fail("Failed to set highlight fields: " + e.getMessage());
        }

        // tick=0 -> winning cells LIT, non-winning cells DIMMED
        // tick=5 -> winning cells DIMMED (blinking), non-winning cells STILL DIMMED
        byte[] litFrame = renderer.render(engine, 0L, -1, -1);
        byte[] dimFrame = renderer.render(engine, 5L, -1, -1);

        // Top row (i=0, y=16..29) is non-winning for PayLine.CENTER -> must be identical on both ticks
        boolean topRowDiffers = false;
        for (int y = 17; y <= 28; y++) {
            for (int x = 18; x <= 44; x++) {
                if (litFrame[y * 128 + x] != dimFrame[y * 128 + x]) {
                    topRowDiffers = true;
                    break;
                }
            }
        }
        assertFalse(topRowDiffers, "Non-winning cells must stay steadily dimmed across blink ticks");

        // Center row (i=1, y=31..44) is winning for PayLine.CENTER -> must blink (differ between tick=0 and tick=5)
        boolean centerRowDiffers = false;
        for (int y = 32; y <= 43; y++) {
            for (int x = 18; x <= 44; x++) {
                if (litFrame[y * 128 + x] != dimFrame[y * 128 + x]) {
                    centerRowDiffers = true;
                    break;
                }
            }
        }
        assertTrue(centerRowDiffers, "Winning cells must blink between lit and dimmed frames");
    }

    @Test
    void waitDimsAllNonWinningCellsAndKeepsWinningCellsSteadilyLit() {
        IllusionScreenRenderer renderer = new IllusionScreenRenderer();
        IllusionEngine engine = new IllusionEngine(IllusionVariant.CLASSIC, 6);

        byte[] idleFrame = renderer.render(engine, 0L, -1, -1);
        byte[] waitMissFrame;
        byte[] waitWinTick0;
        byte[] waitWinTick5;
        try {
            var statusField = IllusionEngine.class.getDeclaredField("status");
            var flagField = IllusionEngine.class.getDeclaredField("highlightFlag");
            var lineField = IllusionEngine.class.getDeclaredField("highlightLine");
            statusField.setAccessible(true);
            flagField.setAccessible(true);
            lineField.setAccessible(true);

            statusField.set(engine, SlotStatus.WAITING);
            waitMissFrame = renderer.render(engine, 0L, -1, -1);

            flagField.set(engine, Flag.F_GRAPE);
            lineField.set(engine, PayLine.CENTER);
            waitWinTick0 = renderer.render(engine, 0L, -1, -1);
            waitWinTick5 = renderer.render(engine, 5L, -1, -1);
        } catch (ReflectiveOperationException e) {
            fail("Failed to configure IllusionEngine wait test state: " + e.getMessage());
            return;
        }

        // 1. On WAIT after a miss, all cells (including center row) are dimmed compared to normal IDLE
        boolean centerDimmedOnMissWait = false;
        for (int y = 32; y <= 43; y++) {
            for (int x = 18; x <= 44; x++) {
                if (idleFrame[y * 128 + x] != waitMissFrame[y * 128 + x]) {
                    centerDimmedOnMissWait = true;
                    break;
                }
            }
        }
        assertTrue(centerDimmedOnMissWait, "WAIT after a miss must dim all reel cells");

        // 2. On WAIT with winning line (CENTER), winning cells stay steadily lit (identical to normal IDLE and unchanging between tick 0 and tick 5)
        for (int y = 32; y <= 43; y++) {
            for (int x = 18; x <= 44; x++) {
                assertEquals(idleFrame[y * 128 + x], waitWinTick0[y * 128 + x],
                        "Winning cell must remain lit during WAIT");
                assertEquals(waitWinTick0[y * 128 + x], waitWinTick5[y * 128 + x],
                        "Winning cell must remain steadily lit (no blink) during WAIT");
            }
        }

        // 3. On WAIT with winning line (CENTER), non-winning top row is dimmed (matches miss-WAIT dimmed top row)
        for (int y = 17; y <= 28; y++) {
            for (int x = 18; x <= 44; x++) {
                assertEquals(waitMissFrame[y * 128 + x], waitWinTick0[y * 128 + x],
                        "Non-winning cell must be dimmed during WAIT");
            }
        }
    }
}
