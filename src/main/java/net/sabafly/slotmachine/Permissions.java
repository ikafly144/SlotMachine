// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine;

import org.bukkit.permissions.Permissible;

public final class Permissions {
    private Permissions() {}

    public static final String PLAY = "slotmachine.play";
    public static final String PURCHASE = "slotmachine.purchase";

    public static final String ADMIN = "slotmachine.admin";
    public static final String WAND = "slotmachine.wand";
    public static final String SETTING = "slotmachine.setting";
    public static final String PLACE = "slotmachine.place";
    public static final String RELOAD = "slotmachine.reload";
    public static final String GIVE = "slotmachine.give";
    public static final String COMMAND_PRIZE_MENU = "slotmachine.command.prize_menu";
    public static final String COMMAND_EXCHANGE = "slotmachine.command.exchange";
    public static final String PRIZE_MENU_OTHERS = "slotmachine.prize_menu.others";
    public static final String EXCHANGE_OTHERS = "slotmachine.exchange.others";

    public static final String MEDAL = "slotmachine.medal";
    public static final String MEDAL_LIST = "slotmachine.medal.list";
    public static final String MEDAL_GET = "slotmachine.medal.get";
    public static final String MEDAL_ADD = "slotmachine.medal.add";
    public static final String MEDAL_REMOVE = "slotmachine.medal.remove";
    public static final String MEDAL_SET = "slotmachine.medal.set";

    public static final String BALL = "slotmachine.ball";
    public static final String BALL_LIST = "slotmachine.ball.list";
    public static final String BALL_GET = "slotmachine.ball.get";
    public static final String BALL_ADD = "slotmachine.ball.add";
    public static final String BALL_REMOVE = "slotmachine.ball.remove";
    public static final String BALL_SET = "slotmachine.ball.set";

    public static final String MACHINE = "slotmachine.machine";
    public static final String MACHINE_LIST = "slotmachine.machine.list";
    public static final String MACHINE_REMOVE = "slotmachine.machine.remove";

    public static boolean hasAnyMedalPermission(Permissible permissible) {
        return permissible.hasPermission(MEDAL_LIST)
                || permissible.hasPermission(MEDAL_GET)
                || permissible.hasPermission(MEDAL_ADD)
                || permissible.hasPermission(MEDAL_REMOVE)
                || permissible.hasPermission(MEDAL_SET);
    }

    public static boolean hasAnyBallPermission(Permissible permissible) {
        return permissible.hasPermission(BALL_LIST)
                || permissible.hasPermission(BALL_GET)
                || permissible.hasPermission(BALL_ADD)
                || permissible.hasPermission(BALL_REMOVE)
                || permissible.hasPermission(BALL_SET);
    }

    public static boolean hasAnyMachinePermission(Permissible permissible) {
        return permissible.hasPermission(MACHINE_LIST)
                || permissible.hasPermission(MACHINE_REMOVE);
    }
}
