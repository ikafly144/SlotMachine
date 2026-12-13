package net.sabafly.slotmachine.slot.juggler;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Defines model-specific specs, announcement rates, premium effects, and sounds for Juggler variants.
 */
public enum JugglerVariant {
    CLASSIC(
            Key.key("slotmachine", "juggler"),
            "JUGGLER",
            "JUGGLER",
            WheelSet.JUGGLER,
            SettingSet.JUGGLER,
            2,
            JugglerEngine.BIG_BONUS_MAX_COINS,
            JugglerEngine.REGULAR_BONUS_MAX_COINS,
            25,   // 1/4 early announce
            100,  // classic always plays announce SE
            0,    // no variant premium effects
            List.of(),
            SlotSound.BIG_WIN,
            SlotSound.BIG_BGM,
            SlotSound.BIG_BGM,
            SlotSound.BIG_END
    ),
    MY_JUGGLER_V(
            Key.key("slotmachine", "my_juggler_v"),
            "MY JUGGLER V",
            "MY JUGGLER V",
            WheelSet.JUGGLER,
            SettingSet.MY_JUGGLER_V,
            2,
            280,  // 6th-gen MyJuggler V: 20G x 14 = 280 payout (net +240)
            112,  // 8G x 14 = 112 payout (net +96)
            25,   // 1/4 early announce, 3/4 late announce
            10,   // MyJuggler V is primarily silent lamp glow (rare chime)
            30,   // 30% of BIGs trigger a MyJuggler V premium lamp effect
            List.of(
                    JugglerPremiumEffect.MY_RAINBOW,
                    JugglerPremiumEffect.MY_COLOR_GREEN,
                    JugglerPremiumEffect.MY_COLOR_BLUE,
                    JugglerPremiumEffect.MY_COLOR_RED,
                    JugglerPremiumEffect.MY_STEP_UP,
                    JugglerPremiumEffect.MY_TORAPPI
            ),
            SlotSound.MY_JUGGLER_BIG_WIN,
            SlotSound.MY_JUGGLER_BIG_BGM,
            SlotSound.MY_JUGGLER_SPECIAL_BGM,
            SlotSound.MY_JUGGLER_BIG_END
    ),
    FUNKY_JUGGLER_2(
            Key.key("slotmachine", "funky_juggler_2"),
            "FUNKY JUGGLER 2",
            "FUNKY JUG 2",
            WheelSet.JUGGLER,
            SettingSet.FUNKY_JUGGLER_2,
            2,
            280,  // 6th-gen Funky Juggler 2: 20G x 14 = 280 payout (net +240)
            112,  // 8G x 14 = 112 payout (net +96)
            25,   // 1/4 early announce, 3/4 late announce
            50,   // 1/2 of late announcements play GAKO! sound
            35,   // 35% of BIGs trigger a flashy Funky premium effect
            List.of(
                    JugglerPremiumEffect.FUNKY_GAKO_MACHINEGUN,
                    JugglerPremiumEffect.FUNKY_ELEKI,
                    JugglerPremiumEffect.FUNKY_DRIFT,
                    JugglerPremiumEffect.FUNKY_SEVEN_SEG,
                    JugglerPremiumEffect.FUNKY_TENPAI_LETS_GO,
                    JugglerPremiumEffect.FUNKY_MAROKICHI
            ),
            SlotSound.FUNKY_BIG_WIN,
            SlotSound.FUNKY_BIG_BGM,
            SlotSound.FUNKY_GUNKAN_BGM,
            SlotSound.FUNKY_BIG_END
    );

    private final Key typeId;
    private final String displayName;
    private final String headerTitle;
    private final WheelSet wheelSet;
    private final SettingSet settingSet;
    private final int defaultSetting;
    private final int bigBonusMaxCoins;
    private final int regularBonusMaxCoins;
    private final int earlyAnnouncePercent;
    private final int lateAnnounceSoundPercent;
    private final int bigPremiumPercent;
    private final List<JugglerPremiumEffect> premiumEffects;
    private final SlotSound bigWinSound;
    private final SlotSound bigBgmSound;
    private final SlotSound specialBigBgmSound;
    private final SlotSound bonusEndSound;

    JugglerVariant(
            Key typeId,
            String displayName,
            String headerTitle,
            WheelSet wheelSet,
            SettingSet settingSet,
            int defaultSetting,
            int bigBonusMaxCoins,
            int regularBonusMaxCoins,
            int earlyAnnouncePercent,
            int lateAnnounceSoundPercent,
            int bigPremiumPercent,
            List<JugglerPremiumEffect> premiumEffects,
            SlotSound bigWinSound,
            SlotSound bigBgmSound,
            SlotSound specialBigBgmSound,
            SlotSound bonusEndSound
    ) {
        this.typeId = typeId;
        this.displayName = displayName;
        this.headerTitle = headerTitle;
        this.wheelSet = wheelSet;
        this.settingSet = settingSet;
        this.defaultSetting = defaultSetting;
        this.bigBonusMaxCoins = bigBonusMaxCoins;
        this.regularBonusMaxCoins = regularBonusMaxCoins;
        this.earlyAnnouncePercent = earlyAnnouncePercent;
        this.lateAnnounceSoundPercent = lateAnnounceSoundPercent;
        this.bigPremiumPercent = bigPremiumPercent;
        this.premiumEffects = premiumEffects;
        this.bigWinSound = bigWinSound;
        this.bigBgmSound = bigBgmSound;
        this.specialBigBgmSound = specialBigBgmSound;
        this.bonusEndSound = bonusEndSound;
    }

    public Key typeId() {
        return typeId;
    }

    public String displayName() {
        return displayName;
    }

    public String headerTitle() {
        return headerTitle;
    }

    public WheelSet wheelSet() {
        return wheelSet;
    }

    public SettingSet settingSet() {
        return settingSet;
    }

    public int defaultSetting() {
        return defaultSetting;
    }

    public int bigBonusMaxCoins() {
        return bigBonusMaxCoins;
    }

    public int regularBonusMaxCoins() {
        return regularBonusMaxCoins;
    }

    public int earlyAnnouncePercent() {
        return earlyAnnouncePercent;
    }

    public int lateAnnounceSoundPercent() {
        return lateAnnounceSoundPercent;
    }

    public List<JugglerPremiumEffect> premiumEffects() {
        return premiumEffects;
    }

    public JugglerPremiumEffect rollPremiumForBig(RandomGenerator rng) {
        if (premiumEffects.isEmpty() || bigPremiumPercent <= 0) {
            return JugglerPremiumEffect.NONE;
        }
        if (Math.floorMod(rng.nextInt(100), 100) >= bigPremiumPercent) {
            return JugglerPremiumEffect.NONE;
        }
        return premiumEffects.get(Math.floorMod(rng.nextInt(premiumEffects.size()), premiumEffects.size()));
    }

    public SlotSound bigWinSound() {
        return bigWinSound;
    }

    public SlotSound bonusBgmSound(Flag bonusFlag, JugglerPremiumEffect premium, boolean isChainWithin100G) {
        if (bonusFlag != Flag.F_BB) {
            return bigBgmSound;
        }
        if (this == FUNKY_JUGGLER_2 && premium == JugglerPremiumEffect.FUNKY_MAROKICHI) {
            return SlotSound.FUNKY_WALTZ_BGM;
        }
        if (this == MY_JUGGLER_V && (isChainWithin100G || premium == JugglerPremiumEffect.MY_TORAPPI || premium == JugglerPremiumEffect.MY_RAINBOW)) {
            return specialBigBgmSound;
        }
        if (this == FUNKY_JUGGLER_2 && (isChainWithin100G || premium == JugglerPremiumEffect.FUNKY_GAKO_MACHINEGUN)) {
            return specialBigBgmSound;
        }
        return bigBgmSound;
    }

    public SlotSound bonusEndSound() {
        return bonusEndSound;
    }

    public static JugglerVariant fromTypeId(@Nullable Key typeId) {
        if (typeId == null) {
            return CLASSIC;
        }
        for (JugglerVariant v : values()) {
            if (v.typeId.equals(typeId)) {
                return v;
            }
        }
        return CLASSIC;
    }
}
