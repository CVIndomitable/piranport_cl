package com.piranport.npc.shipgirl;

import net.minecraft.util.RandomSource;

import java.util.Arrays;
import java.util.List;

public enum ShipGirlRoster {
    TAIHOU(4, Hull.LARGE), CHANGCHUN(5, Hull.SMALL), DANYANG(6, Hull.SMALL),
    FUBUKI(8, Hull.SMALL), KUMANO(10, Hull.MEDIUM), NURNBERG(12, Hull.MEDIUM),
    SHIRAYUKI(13, Hull.SMALL), YIXIAN(14, Hull.MEDIUM), PACHINA(16, Hull.LARGE),
    U1405(17, Hull.SUBMARINE), UNICORN(18, Hull.LARGE), DE_RUYTER(19, Hull.SMALL),
    HANCOCK(20, Hull.LARGE), GEARING(21, Hull.SMALL), GLOWWORM(22, Hull.SMALL),
    HOOD(23, Hull.LARGE), HORNET(24, Hull.LARGE);

    private static final List<ShipGirlRoster> COMMON = Arrays.stream(values())
            .filter(character -> character != PACHINA).toList();
    private final int skin;
    private final Hull hull;

    ShipGirlRoster(int skin, Hull hull) {
        this.skin = skin;
        this.hull = hull;
    }

    public int alternative() {
        return switch (this) {
            case CHANGCHUN -> 15;
            case DANYANG -> 7;
            case FUBUKI -> 9;
            case KUMANO -> 11;
            default -> 0;
        };
    }

    public int skin() { return skin; }
    public String id() { return "shipgirl_" + skin; }
    public Hull hull() { return hull; }
    public String shipClass() {
        return switch (this) {
            case TAIHOU, HANCOCK, HORNET -> "cv";
            case UNICORN -> "cvl";
            case KUMANO -> "ca";
            case NURNBERG, YIXIAN -> "cl";
            case HOOD -> "bc";
            case PACHINA -> "fortress";
            case U1405 -> "ss";
            default -> "dd";
        };
    }

    public static ShipGirlRoster byId(String id) {
        for (ShipGirlRoster character : values()) {
            if (character.id().equals(id)) return character;
        }
        return null;
    }

    public static ShipGirlRoster bySkin(int skin) {
        for (ShipGirlRoster character : values()) {
            if (character.skin == skin) return character;
        }
        return null;
    }

    public static ShipGirlRoster roll(RandomSource random) {
        return COMMON.get(random.nextInt(COMMON.size()));
    }

    public enum Hull {
        SMALL(16, 10, 8, 4, 2, 2, 60, 12, 64, 32), MEDIUM(24, 14, 12, 8, 3, 3, 120, 8, 76, 36),
        LARGE(32, 18, 16, 12, 4, 3, 180, 6, 80, 50), SUBMARINE(10, 5, 4, 0, 2, 2, 60, 12, 56, 32);

        private final int health;
        private final double growth;
        private final int armor;
        private final int toughness;
        private final int weapons;
        private final int enhancements;
        private final int fuel;
        private final int distancePerFuel;
        private final int baseLoad;
        private final int loadGrowth;

        Hull(int health, double growth, int armor, int toughness, int weapons, int enhancements,
             int fuel, int distancePerFuel, int baseLoad, int loadGrowth) {
            this.health = health;
            this.growth = growth;
            this.armor = armor;
            this.toughness = toughness;
            this.weapons = weapons;
            this.enhancements = enhancements;
            this.fuel = fuel;
            this.distancePerFuel = distancePerFuel;
            this.baseLoad = baseLoad;
            this.loadGrowth = loadGrowth;
        }

        public double health(int level) { return health + growth * (Math.clamp(level, 1, 100) - 1) / 99; }
        public static double speedScale(int level) {
            return 0.82 + 0.18 * (Math.clamp(level, 1, 100) - 1) / 99;
        }
        public int armor() { return armor; }
        public int toughness() { return toughness; }
        public int weaponSlots() { return weapons; }
        public int enhancementSlots() { return enhancements; }
        public int fuelCapacity() { return fuel; }
        public int distancePerFuel() { return distancePerFuel; }
        public int maxLoad(int level) { return baseLoad + loadGrowth * (level - 1) / 99; }
    }
}
