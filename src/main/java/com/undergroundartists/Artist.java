package com.undergroundartists;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Particle;

public enum Artist {
    CHE("Che", ChatColor.GOLD, Color.fromRGB(255, 140, 0), Particle.FLAME,
        "Rage Fuel: permanent Speed I.",
        new String[]{"Rest In Bass", "Sayso Dash", "Rage Drop"},
        new String[]{
            "Bass shockwave that blasts everyone around you away.",
            "Dash forward leaving a flaming trail, hurting everyone you pass through.",
            "Leap up then SLAM down, detonating a huge rage shockwave."},
        new int[]{22, 32, 55},
        new String[]{"K.SK.KS.", "KHKHSHKs", "KKSKKKSSDD"}),

    NINE_VICIOUS("Nine Vicious", ChatColor.DARK_GRAY, Color.fromRGB(70, 70, 70), Particle.SMOKE,
        "Vicious Mode: Strength + Resistance while under 40% health.",
        new String[]{"Menace Shot", "Vicious Cycle", "Opps Beware"},
        new String[]{
            "Fire a dark shot that withers the first target it hits.",
            "Enter a vicious cycle: Strength, Speed and Resistance.",
            "Blind, darken and slow every opp around you. Chance to turn your sword into a Pizza Sword."},
        new int[]{20, 38, 60},
        new String[]{"B.S.B.S.", "BBSBBSsH", "DB.BDS.S"}),

    PRETTI_FUN("Pretti Fun", ChatColor.LIGHT_PURPLE, Color.fromRGB(255, 105, 180), Particle.FIREWORK,
        "Hyperpop Bounce: +2 extra hearts and no fall damage.",
        new String[]{"Confetti Pop", "Fun Mode", "Party Crash"},
        new String[]{
            "Confetti explosion that slows and glows enemies.",
            "Random hyperpop buff for you and your trusted friends.",
            "Launch enemies into the air with levitation and nausea."},
        new int[]{24, 36, 52},
        new String[]{"PLPLpl..", "XIXIMXMI", "PLPLKSKS"}),

    NETTSPEND("Nettspend", ChatColor.AQUA, Color.fromRGB(120, 220, 255), Particle.CLOUD,
        "Weightless: permanent Weaving and no fall damage.",
        new String[]{"Drift", "Cloud Rap", "Plug Overdose"},
        new String[]{
            "Drift forward through the air (short teleport).",
            "Drop a cloud zone that slows enemies and speeds allies.",
            "Blast out a smoke burst, blink far and turn invisible."},
        new int[]{20, 40, 55},
        new String[]{"F.F.IiI.", "FIFIL.LI", "FfIiLlPp"}),

    OSAMASON("Osamason", ChatColor.DARK_PURPLE, Color.fromRGB(140, 0, 255), Particle.WITCH,
        "Rage Born: permanent Fire Resistance.",
        new String[]{"Rage Scream", "Mosh Pit", "Laser Eyes"},
        new String[]{
            "Scream in a cone, knocking back and hurting everything in front.",
            "Open a mosh pit that drags enemies in and shreds them.",
            "Laser Eyes: fire piercing lasers from your eyes that burn everything you look at."},
        new int[]{24, 38, 65},
        new String[]{"KKSKKKS.", "DKDKSSSS", "KSKSKSKS"}),

    XAVIERSOBASED("xaviersobased", ChatColor.YELLOW, Color.fromRGB(255, 230, 120), Particle.END_ROD,
        "Based Vision: +1 extra heart and Haste I.",
        new String[]{"Based Beam", "Based Shield", "Sobased Aura"},
        new String[]{
            "Piercing beam of light that hits everything in a line.",
            "Absorption hearts and Resistance wrapped in a glowing aura.",
            "Heal you and trusted allies, weaken enemies, and for a few seconds 50% of hits on you whiff like you're in creative."},
        new int[]{24, 36, 65},
        new String[]{"LiLiPl..", "LPLP.B.B", "IiLlPpFf"}),

    GLOKK40("Glokk40", ChatColor.GREEN, Color.fromRGB(50, 255, 50), Particle.ELECTRIC_SPARK,
        "Spaz: permanent Saturation (never go hungry).",
        new String[]{"Spaz Out", "Glock Spray", "Frenzy"},
        new String[]{
            "Rapid-fire burst of tracer shots.",
            "Spray a cone of arrows in front of you.",
            "Total frenzy: Haste, Speed, Jump and Strength."},
        new int[]{22, 34, 55},
        new String[]{"HHKHHSHH", "KSKSKSKH", "HHHHSSSS"}),

    BLEOOD("Bleood", ChatColor.DARK_RED, Color.fromRGB(190, 0, 30), Particle.CRIMSON_SPORE,
        "Bloodlust: heal 8% of damage dealt (25% in Blood Pact). At night your hit reach is 3.2 blocks instead of 3.",
        new String[]{"Blood Drain", "Crimson Rain", "Blood Pact"},
        new String[]{
            "Drain life from the target you're looking at.",
            "Rain blood over an area, damaging everyone inside.",
            "Sacrifice 3 hearts for massive power and stronger lifesteal."},
        new int[]{20, 38, 60},
        new String[]{"B..S.B.S", "DBDBS.S.", "BBBDDDSS"});

    public final String display;
    public final ChatColor color;
    public final Color dust;
    public final Particle ambient;
    public final String passive;
    public final String[] names;
    public final String[] descs;
    public final int[] cds;
    public final String[] beats;

    Artist(String display, ChatColor color, Color dust, Particle ambient, String passive,
           String[] names, String[] descs, int[] cds, String[] beats) {
        this.display = display;
        this.color = color;
        this.dust = dust;
        this.ambient = ambient;
        this.passive = passive;
        this.names = names;
        this.descs = descs;
        this.cds = cds;
        this.beats = beats;
    }

    /** Used for resource pack model names, e.g. ability_che_1 */
    public String key() {
        return name().toLowerCase();
    }

    private static String norm(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    public static Artist fromString(String s) {
        String n = norm(s);
        if (n.isEmpty()) return null;
        for (Artist a : values()) {
            if (norm(a.display).startsWith(n) || norm(a.name()).startsWith(n)) return a;
        }
        return null;
    }
}
