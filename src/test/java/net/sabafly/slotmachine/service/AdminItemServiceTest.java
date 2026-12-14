// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdminItemServiceTest {

    @Test
    void nextSettingModeCyclesThroughOneToSixThenRandomThenOne() {
        assertEquals(2, AdminItemService.nextSettingMode(1));
        assertEquals(3, AdminItemService.nextSettingMode(2));
        assertEquals(4, AdminItemService.nextSettingMode(3));
        assertEquals(5, AdminItemService.nextSettingMode(4));
        assertEquals(6, AdminItemService.nextSettingMode(5));
        assertEquals(AdminItemService.SETTING_RANDOM, AdminItemService.nextSettingMode(6));
        assertEquals(1, AdminItemService.nextSettingMode(AdminItemService.SETTING_RANDOM));
        assertEquals(1, AdminItemService.nextSettingMode(-5));
        assertEquals(1, AdminItemService.nextSettingMode(99));
    }

    @Test
    void normalizeSettingValuePreservesRandomAndClampsOutOfRange() {
        assertEquals(AdminItemService.SETTING_RANDOM, AdminItemService.normalizeSettingValue(0));
        assertEquals(1, AdminItemService.normalizeSettingValue(-3));
        assertEquals(1, AdminItemService.normalizeSettingValue(1));
        assertEquals(6, AdminItemService.normalizeSettingValue(6));
        assertEquals(6, AdminItemService.normalizeSettingValue(12));
    }

    @Test
    void formatSettingLabelFormatsRandomAndNumericSettings() {
        assertEquals("RANDOM", AdminItemService.formatSettingLabel(AdminItemService.SETTING_RANDOM));
        assertEquals("1", AdminItemService.formatSettingLabel(1));
        assertEquals("6", AdminItemService.formatSettingLabel(6));
    }

    @Test
    void adminItemTypeFromIdMatchesCaseInsensitivelyAndExposesPermissions() {
        assertEquals(AdminItemService.AdminItemType.ADMIN_WAND, AdminItemService.AdminItemType.fromId("admin_wand"));
        assertEquals(AdminItemService.AdminItemType.SETTING_WAND, AdminItemService.AdminItemType.fromId("SETTING_WAND"));
        assertEquals(AdminItemService.AdminItemType.PLACER, AdminItemService.AdminItemType.fromId("placer"));
        assertNull(AdminItemService.AdminItemType.fromId("unknown"));
        assertNull(AdminItemService.AdminItemType.fromId(null));

        assertEquals("slotmachine.wand", AdminItemService.AdminItemType.ADMIN_WAND.permission());
        assertEquals("slotmachine.setting", AdminItemService.AdminItemType.SETTING_WAND.permission());
        assertEquals("slotmachine.place", AdminItemService.AdminItemType.PLACER.permission());
    }
}
