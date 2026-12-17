package com.undergroundartists;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plays "beats" built from note block sounds (no copyrighted songs needed).
 * K=kick S=snare H=hat B=bass P=pling L=bell G=guitar F=flute C=cowbell
 * X=iron xylophone D=didgeridoo T=banjo I=chime M=xylophone  .=rest
 * lowercase = same sound, higher pitch. One step = 2 ticks.
 */
public final class Beats {
    private Beats() {}

    public static void play(JavaPlugin pl, Player p, String pattern) {
        for (int i = 0; i < pattern.length(); i++) {
            char raw = pattern.charAt(i);
            char c = Character.toUpperCase(raw);
            float mult = Character.isLowerCase(raw) ? 1.4f : 1.0f;
            Sound s;
            float pitch;
            switch (c) {
                case 'K' -> { s = Sound.BLOCK_NOTE_BLOCK_BASEDRUM; pitch = 0.8f; }
                case 'S' -> { s = Sound.BLOCK_NOTE_BLOCK_SNARE; pitch = 1.0f; }
                case 'H' -> { s = Sound.BLOCK_NOTE_BLOCK_HAT; pitch = 1.3f; }
                case 'B' -> { s = Sound.BLOCK_NOTE_BLOCK_BASS; pitch = 0.6f; }
                case 'P' -> { s = Sound.BLOCK_NOTE_BLOCK_PLING; pitch = 1.0f; }
                case 'L' -> { s = Sound.BLOCK_NOTE_BLOCK_BELL; pitch = 1.0f; }
                case 'G' -> { s = Sound.BLOCK_NOTE_BLOCK_GUITAR; pitch = 0.9f; }
                case 'F' -> { s = Sound.BLOCK_NOTE_BLOCK_FLUTE; pitch = 1.0f; }
                case 'C' -> { s = Sound.BLOCK_NOTE_BLOCK_COW_BELL; pitch = 1.0f; }
                case 'X' -> { s = Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE; pitch = 1.0f; }
                case 'D' -> { s = Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO; pitch = 0.7f; }
                case 'T' -> { s = Sound.BLOCK_NOTE_BLOCK_BANJO; pitch = 1.0f; }
                case 'I' -> { s = Sound.BLOCK_NOTE_BLOCK_CHIME; pitch = 1.0f; }
                case 'M' -> { s = Sound.BLOCK_NOTE_BLOCK_XYLOPHONE; pitch = 1.0f; }
                default -> { continue; }
            }
            final Sound fs = s;
            final float fp = Math.min(2.0f, pitch * mult);
            pl.getServer().getScheduler().runTaskLater(pl, () -> {
                if (!p.isOnline()) return;
                Location l = p.getLocation();
                l.getWorld().playSound(l, fs, SoundCategory.PLAYERS, 1.2f, fp);
            }, i * 2L);
        }
    }
}
