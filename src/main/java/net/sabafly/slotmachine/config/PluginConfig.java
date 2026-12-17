// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.config;

import org.bukkit.Material;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Setting;

import java.util.ArrayList;
import java.util.List;

@ConfigSerializable
public class PluginConfig {
    @Setting("_version")
    public int version = 4;

    @Setting("default-locale")
    public volatile String defaultLocale = "en_US";

    public volatile Database database = new Database();
    public volatile Lend lend = new Lend();
    public volatile Prize prize = new Prize();
    public volatile Pachinko pachinko = new Pachinko();

    @ConfigSerializable
    public static class Database {
        public String type = "h2";
        public String file = "slotmachine";
        public String host = "localhost";
        public int port = 3306;
        public String name = "slotmachine";
        public String username = "root";
        public String password = "";
        @Setting("ssl-mode")
        public String sslMode = "REQUIRED";
        @Setting("allow-public-key-retrieval")
        public boolean allowPublicKeyRetrieval = false;
    }

    @ConfigSerializable
    public static class Lend {
        public int price = 100;
        public long count = 57;
        public long savedMedalMaxUsePerDay = 450;
    }

    @ConfigSerializable
    public static class Prize {
        public Material largeItem = Material.GOLD_INGOT;
        public int largePrice = 1000;
        public int largeSell = 500;
        public Material mediumItem = Material.IRON_INGOT;
        public int mediumPrice = 400;
        public int mediumSell = 200;
        public Material smallItem = Material.IRON_NUGGET;
        public int smallPrice = 100;
        public int smallSell = 50;
        public List<CustomPrize> customPrizes = new ArrayList<>();

        @ConfigSerializable
        public static class CustomPrize {
            public String name = "<gold>Special Diamond</gold>";
            public String lore = "<gray>Special prize from SlotMachine";
            public Material item = Material.DIAMOND;
            public int count = 1;
            public int price = 10000;
            public String playerName = "";
        }
    }

    @ConfigSerializable
    public static class Pachinko {
        public int ballsPerMedal = 5;
        public int lendPrice = 100;
        public long lendBalls = 250;
        public long savedBallMaxUsePerDay = 2500;
    }
}
