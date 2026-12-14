// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Defines model-specific specs, announcement rates, premium effects, and sounds for Illusion variants.
 */
public enum IllusionVariant {
    CLASSIC(
            Key.key("slotmachine", "illusion"),
            "ILLUSION",
            "ILLUSION",
            WheelSet.ILLUSION,
            SettingSet.ILLUSION,
            2,
            IllusionEngine.BIG_BONUS_MAX_COINS,
            IllusionEngine.REGULAR_BONUS_MAX_COINS,
            25,   // 1/4 early announce
            100,  // classic always plays announce SE
            0,    // no variant premium effects
            List.of(),
            SlotSound.BIG_WIN,
            SlotSound.BIG_BGM,
            SlotSound.CLASSIC_SPECIAL_BGM,
            SlotSound.BIG_END
    ),
    MY_ILLUSION_V(
            Key.key("slotmachine", "my_illusion_v"),
            "MY ILLUSION V",
            "MY ILLUSION V",
            WheelSet.ILLUSION,
            SettingSet.MY_ILLUSION_V,
            2,
            280,  // 6th-gen MyIllusion V: 20G x 14 = 280 payout (net +240)
            112,  // 8G x 14 = 112 payout (net +96)
            25,   // 1/4 early announce, 3/4 late announce
            10,   // MyIllusion V is primarily silent lamp glow (rare chime)
            30,   // 30% of BIGs trigger a MyIllusion V premium lamp effect
            List.of(
                    IllusionPremiumEffect.MY_RAINBOW,
                    IllusionPremiumEffect.MY_COLOR_GREEN,
                    IllusionPremiumEffect.MY_COLOR_BLUE,
                    IllusionPremiumEffect.MY_COLOR_RED,
                    IllusionPremiumEffect.MY_STEP_UP,
                    IllusionPremiumEffect.MY_TORAPPI
            ),
            SlotSound.MY_ILLUSION_BIG_WIN,
            SlotSound.MY_ILLUSION_BIG_BGM,
            SlotSound.MY_ILLUSION_SPECIAL_BGM,
            SlotSound.MY_ILLUSION_BIG_END
    ),
    FUNKY_ILLUSION_2(
            Key.key("slotmachine", "funky_illusion_2"),
            "FUNKY ILLUSION 2",
            "FUNKY ILLUSION 2",
            WheelSet.ILLUSION,
            SettingSet.FUNKY_ILLUSION_2,
            2,
            280,  // 6th-gen Funky Illusion 2: 20G x 14 = 280 payout (net +240)
            112,  // 8G x 14 = 112 payout (net +96)
            25,   // 1/4 early announce, 3/4 late announce
            50,   // 1/2 of late announcements play GAKO! sound
            35,   // 35% of BIGs trigger a flashy Funky premium effect
            List.of(
                    IllusionPremiumEffect.FUNKY_GAKO_MACHINEGUN,
                    IllusionPremiumEffect.FUNKY_ELEKI,
                    IllusionPremiumEffect.FUNKY_DRIFT,
                    IllusionPremiumEffect.FUNKY_SEVEN_SEG,
                    IllusionPremiumEffect.FUNKY_TENPAI_LETS_GO,
                    IllusionPremiumEffect.FUNKY_MAROKICHI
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
    private final List<IllusionPremiumEffect> premiumEffects;
    private final SlotSound bigWinSound;
    private final SlotSound bigBgmSound;
    private final SlotSound specialBigBgmSound;
    private final SlotSound bonusEndSound;

    IllusionVariant(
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
            List<IllusionPremiumEffect> premiumEffects,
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

    public List<IllusionPremiumEffect> premiumEffects() {
        return premiumEffects;
    }

    public IllusionPremiumEffect rollPremiumForBig(RandomGenerator rng) {
        if (premiumEffects.isEmpty() || bigPremiumPercent <= 0) {
            return IllusionPremiumEffect.NONE;
        }
        if (Math.floorMod(rng.nextInt(100), 100) >= bigPremiumPercent) {
            return IllusionPremiumEffect.NONE;
        }
        return premiumEffects.get(Math.floorMod(rng.nextInt(premiumEffects.size()), premiumEffects.size()));
    }

    public SlotSound bigWinSound() {
        return bigWinSound;
    }

    public SlotSound bonusBgmSound(Flag bonusFlag, IllusionPremiumEffect premium, boolean isChainWithin100G) {
        if (bonusFlag != Flag.F_BB) {
            return bigBgmSound;
        }
        if (this == FUNKY_ILLUSION_2 && premium == IllusionPremiumEffect.FUNKY_MAROKICHI) {
            return SlotSound.FUNKY_WALTZ_BGM;
        }
        if (this == MY_ILLUSION_V && (isChainWithin100G || premium == IllusionPremiumEffect.MY_TORAPPI || premium == IllusionPremiumEffect.MY_RAINBOW)) {
            return specialBigBgmSound;
        }
        if (this == FUNKY_ILLUSION_2 && (isChainWithin100G || premium == IllusionPremiumEffect.FUNKY_GAKO_MACHINEGUN)) {
            return specialBigBgmSound;
        }
        if (this == CLASSIC && isChainWithin100G) {
            return specialBigBgmSound;
        }
        return bigBgmSound;
    }

    public SlotSound bonusEndSound() {
        return bonusEndSound;
    }

    public static IllusionVariant fromTypeId(@Nullable Key typeId) {
        if (typeId == null) {
            return CLASSIC;
        }
        for (IllusionVariant v : values()) {
            if (v.typeId.equals(typeId)) {
                return v;
            }
        }
        return CLASSIC;
    }
}
