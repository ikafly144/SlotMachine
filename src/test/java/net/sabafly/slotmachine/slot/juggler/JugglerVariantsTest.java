package net.sabafly.slotmachine.slot.juggler;

import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.sound.SlotSound;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class JugglerVariantsTest {

    private static final class RecordingContext implements MachineContext {
        final List<SlotSound> sounds = new ArrayList<>();
        final List<SlotSound> bgms = new ArrayList<>();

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
    void registrySupportsClassicMyJugglerVAndFunkyJuggler2() {
        SlotMachineRegistry registry = new SlotMachineRegistry();
        registry.register(new JugglerMachineType());
        registry.register(new JugglerMachineType(JugglerVariant.MY_JUGGLER_V));
        registry.register(new JugglerMachineType(JugglerVariant.FUNKY_JUGGLER_2));

        assertNotNull(registry.get(JugglerMachineType.ID));
        assertNotNull(registry.get(JugglerMachineType.MY_JUGGLER_V_ID));
        assertNotNull(registry.get(JugglerMachineType.FUNKY_JUGGLER_2_ID));
        assertEquals("MY JUGGLER V", registry.get(JugglerMachineType.MY_JUGGLER_V_ID).displayName());
        assertEquals("FUNKY JUGGLER 2", registry.get(JugglerMachineType.FUNKY_JUGGLER_2_ID).displayName());
    }

    @Test
    void settingTablesMatchRealMachineProbabilitiesAndCharacteristics() {
        // My Juggler V Setting 6: BIG = 286/65536 (~1/229.1), REG = 286/65536 (~1/229.1) -> exact 1:1
        Setting my6 = SettingSet.MY_JUGGLER_V.get(6);
        int my6Big = my6.big() + my6.bigCherry();
        int my6Reg = my6.reg() + my6.regCherry();
        assertEquals(286, my6Big);
        assertEquals(286, my6Reg);
        assertEquals(11579, my6.grape());

        // Funky Juggler 2 Setting 6: BIG = 298/65536 (~1/219.9) > REG = 250/65536 (~1/262.1) -> BIG-heavy
        Setting fk6 = SettingSet.FUNKY_JUGGLER_2.get(6);
        int fk6Big = fk6.big() + fk6.bigCherry();
        int fk6Reg = fk6.reg() + fk6.regCherry();
        assertEquals(298, fk6Big);
        assertEquals(250, fk6Reg);
        assertTrue(fk6Big > fk6Reg);

        // Setting 1..6 bonus total strictly increases
        for (SettingSet set : List.of(SettingSet.MY_JUGGLER_V, SettingSet.FUNKY_JUGGLER_2)) {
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
        assertEquals(294, JugglerVariant.CLASSIC.bigBonusMaxCoins());
        assertEquals(280, JugglerVariant.MY_JUGGLER_V.bigBonusMaxCoins());
        assertEquals(280, JugglerVariant.FUNKY_JUGGLER_2.bigBonusMaxCoins());
        assertEquals(112, JugglerVariant.MY_JUGGLER_V.regularBonusMaxCoins());
        assertEquals(112, JugglerVariant.FUNKY_JUGGLER_2.regularBonusMaxCoins());

        // Verify MY_JUGGLER_V finishes BIG at 280 coins paid out
        JugglerRamData ram = new JugglerRamData();
        ram.coin = 20;
        ram.bonusFlag = Flag.F_BB;
        ram.bonusCoinCount = 279;
        ram.payOut = 1;
        ram.premiumEffect = JugglerPremiumEffect.MY_RAINBOW;
        JugglerEngine engine = new JugglerEngine(JugglerVariant.MY_JUGGLER_V, 6, ram, new SlotStats());

        assertTrue(engine.processPayoutTick(0));
        assertFalse(engine.isBonusNow());
        assertEquals(JugglerPremiumEffect.NONE, engine.getActivePremiumEffect());
    }

    @Test
    void premiumEffectsSelectDedicatedSoundsAndSpecialBgms() {
        // My Juggler V Torappi -> Toy Soldiers special BGM
        assertEquals(
                SlotSound.MY_JUGGLER_SPECIAL_BGM,
                JugglerVariant.MY_JUGGLER_V.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.MY_TORAPPI, false)
        );
        assertEquals(
                SlotSound.MY_JUGGLER_BIG_BGM,
                JugglerVariant.MY_JUGGLER_V.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.NONE, false)
        );
        assertEquals(
                SlotSound.MY_JUGGLER_SPECIAL_BGM,
                JugglerVariant.MY_JUGGLER_V.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.NONE, true)
        );

        // Funky Juggler 2 Marokichi -> Waltz BGM; Gako Machinegun or 100G chain -> Gunkan BGM
        assertEquals(
                SlotSound.FUNKY_WALTZ_BGM,
                JugglerVariant.FUNKY_JUGGLER_2.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.FUNKY_MAROKICHI, false)
        );
        assertEquals(
                SlotSound.FUNKY_GUNKAN_BGM,
                JugglerVariant.FUNKY_JUGGLER_2.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.FUNKY_GAKO_MACHINEGUN, false)
        );
        assertEquals(
                SlotSound.FUNKY_GUNKAN_BGM,
                JugglerVariant.FUNKY_JUGGLER_2.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.NONE, true)
        );
        assertEquals(
                SlotSound.FUNKY_BIG_BGM,
                JugglerVariant.FUNKY_JUGGLER_2.bonusBgmSound(Flag.F_BB, JugglerPremiumEffect.NONE, false)
        );

        // onLoad starts variant BGM
        JugglerRamData ram = new JugglerRamData();
        ram.bonusFlag = Flag.F_BB;
        ram.premiumEffect = JugglerPremiumEffect.FUNKY_MAROKICHI;
        JugglerEngine funky = new JugglerEngine(JugglerVariant.FUNKY_JUGGLER_2, 6, ram, new SlotStats());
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
            if (JugglerVariant.MY_JUGGLER_V.rollPremiumForBig(rng).isActive()) myPremiums++;
            if (JugglerVariant.FUNKY_JUGGLER_2.rollPremiumForBig(rng).isActive()) funkyPremiums++;
            assertEquals(JugglerPremiumEffect.NONE, JugglerVariant.CLASSIC.rollPremiumForBig(rng));
        }
        assertTrue(myPremiums >= 100 && myPremiums <= 210, "MyJuggler V premium rate ~30%, got " + myPremiums);
        assertTrue(funkyPremiums >= 120 && funkyPremiums <= 230, "Funky 2 premium rate ~35%, got " + funkyPremiums);
    }

    @Test
    void ramPersistenceSupportsPremiumStateAndLegacyJsonCompat() {
        JugglerRamData ram = new JugglerRamData();
        ram.coin = 35;
        ram.bonusAnnounced = true;
        ram.premiumEffect = JugglerPremiumEffect.MY_RAINBOW;
        ram.gamesSinceLastBonus = 42;
        ram.bonusChainSpecial = true;

        JugglerMachineType type = new JugglerMachineType(JugglerVariant.MY_JUGGLER_V);
        JugglerEngine engine = new JugglerEngine(JugglerVariant.MY_JUGGLER_V, 6, ram, new SlotStats());
        MachineSnapshot snap = engine.snapshot();
        JugglerEngine restored = (JugglerEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());

        assertEquals(JugglerVariant.MY_JUGGLER_V, restored.getVariant());
        assertEquals(JugglerPremiumEffect.MY_RAINBOW, restored.getActivePremiumEffect());
        assertEquals(42, restored.getRamSnapshot().gamesSinceLastBonus);
        assertTrue(restored.getRamSnapshot().bonusChainSpecial);

        // Legacy JSON without premiumEffect / gamesSinceLastBonus / bonusChainSpecial
        String legacyJson = "{\"bonusCoinCount\":0,\"bonusAnnounced\":true,\"replay\":false,\"currentBet\":3,\"lastBet\":3}";
        JugglerRamData legacy = JugglerRamData.fromState(20, 0, 0, 100, legacyJson);
        assertEquals(JugglerPremiumEffect.NONE, legacy.premiumEffect);
        assertEquals(0, legacy.gamesSinceLastBonus);
        assertFalse(legacy.bonusChainSpecial);
    }

    @Test
    void rendererProducesDistinctFramesForVariantsAndAllPremiumEffects() {
        JugglerScreenRenderer renderer = new JugglerScreenRenderer();

        JugglerEngine classic = new JugglerEngine(JugglerVariant.CLASSIC, 2);
        JugglerEngine myJug = new JugglerEngine(JugglerVariant.MY_JUGGLER_V, 6);
        JugglerEngine funky = new JugglerEngine(JugglerVariant.FUNKY_JUGGLER_2, 6);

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
        for (JugglerPremiumEffect effect : JugglerPremiumEffect.values()) {
            JugglerRamData ram = new JugglerRamData();
            ram.bonusAnnounced = true;
            ram.premiumEffect = effect;
            JugglerVariant v = effect.name().startsWith("FUNKY_")
                    ? JugglerVariant.FUNKY_JUGGLER_2
                    : (effect.name().startsWith("MY_") ? JugglerVariant.MY_JUGGLER_V : JugglerVariant.CLASSIC);
            JugglerEngine eng = new JugglerEngine(v, 6, ram, new SlotStats());
            byte[] frame = renderer.render(eng, 12L, -1, -1);
            assertEquals(128 * 128, frame.length);
        }

        // Button hitboxes remain non-overlapping
        JugglerScreenRenderer.ButtonAction[] actions = JugglerScreenRenderer.ButtonAction.values();
        for (int i = 0; i < actions.length; i++) {
            for (int j = i + 1; j < actions.length; j++) {
                JugglerScreenRenderer.ButtonAction a = actions[i];
                JugglerScreenRenderer.ButtonAction b = actions[j];
                boolean overlaps = a.x < b.x + b.width && a.x + a.width > b.x
                        && a.y < b.y + b.height && a.y + a.height > b.y;
                assertFalse(overlaps, "Overlap between " + a + " and " + b);
            }
        }
    }
}
