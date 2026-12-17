package com.undergroundartists;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/**
 * All 24 abilities. "l" is the player's Hype Level (1-5): higher = stronger.
 * Cooldown shrinking per level is handled in UndergroundArtists#cooldownSeconds.
 */
public class Abilities {
    private final UndergroundArtists pl;
    private final Random rng = new Random();

    public Abilities(UndergroundArtists pl) {
        this.pl = pl;
    }

    public boolean cast(Player p, Artist a, int slot, int l) {
        return switch (a) {
            case CHE -> che(p, slot, l);
            case NINE_VICIOUS -> nine(p, slot, l);
            case PRETTI_FUN -> pretti(p, slot, l);
            case NETTSPEND -> nett(p, slot, l);
            case OSAMASON -> osama(p, slot, l);
            case XAVIERSOBASED -> xavier(p, slot, l);
            case GLOKK40 -> glokk(p, slot, l);
            case BLEOOD -> bleood(p, slot, l);
        };
    }

    // ================================================================ helpers

    private void later(Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(pl, r, ticks);
    }

    private void sp(Location l, Particle pt, int n, double spread) {
        l.getWorld().spawnParticle(pt, l, n, spread, spread, spread, 0.02);
    }

    private void dust(Location l, Color c, float size, int n, double spread) {
        l.getWorld().spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0, new Particle.DustOptions(c, size));
    }

    private void dust(Location l, Color c, float size) {
        dust(l, c, size, 1, 0);
    }

    private void eff(LivingEntity t, PotionEffectType type, double seconds, int amp) {
        t.addPotionEffect(new PotionEffect(type, (int) (seconds * 20), amp, false, true, true));
    }

    private void ring(Location c, double r, int pts, Consumer<Location> fx) {
        for (int i = 0; i < pts; i++) {
            double ang = 2 * Math.PI * i / pts;
            fx.accept(c.clone().add(Math.cos(ang) * r, 0.2, Math.sin(ang) * r));
        }
    }

    private Vector flat(Player p) {
        Vector v = p.getLocation().getDirection().setY(0);
        if (v.lengthSquared() < 1e-4) return new Vector(1, 0, 0);
        return v.normalize();
    }

    private List<LivingEntity> enemies(Player p, Location c, double r) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : c.getWorld().getNearbyEntities(c, r, r, r)) {
            if (!(e instanceof LivingEntity le) || e == p || e instanceof ArmorStand || le.isDead()) continue;
            if (e instanceof Player t) {
                if (pl.isTrusted(p, t)) continue;
                if (t.getGameMode() == GameMode.SPECTATOR || t.getGameMode() == GameMode.CREATIVE) continue;
            }
            Location mid = le.getLocation().add(0, le.getHeight() / 2, 0);
            if (mid.distanceSquared(c) <= r * r) out.add(le);
        }
        return out;
    }

    private List<Player> allies(Player p, Location c, double r) {
        List<Player> out = new ArrayList<>();
        out.add(p);
        for (Player o : c.getWorld().getPlayers()) {
            if (o != p && !o.isDead() && pl.isTrusted(p, o) && o.getLocation().distanceSquared(c) <= r * r) out.add(o);
        }
        return out;
    }

    private void hit(Player p, LivingEntity t, double dmg) {
        pl.abilityDamage(p, t, dmg);
    }

    private void knock(LivingEntity t, Location from, double power, double up) {
        Vector v = t.getLocation().toVector().subtract(from.toVector());
        v.setY(0);
        if (v.lengthSquared() < 0.01) v = new Vector(rng.nextDouble() - 0.5, 0, rng.nextDouble() - 0.5);
        v.normalize().multiply(power).setY(up);
        t.setVelocity(v);
    }

    private void beam(Player p, Vector dir, double range, double dmg, boolean pierce,
                      Consumer<Location> fx, Consumer<LivingEntity> onHit) {
        Location s = p.getEyeLocation();
        Set<UUID> hit = new HashSet<>();
        Vector d = dir.clone().normalize();
        for (double dist = 0.5; dist <= range; dist += 0.5) {
            Location l = s.clone().add(d.clone().multiply(dist));
            if (!l.getBlock().isPassable()) break;
            fx.accept(l);
            boolean stop = false;
            for (LivingEntity t : enemies(p, l, 1.2)) {
                if (hit.add(t.getUniqueId())) {
                    if (dmg > 0) pl.abilityDamage(p, t, dmg);
                    if (onHit != null) onHit.accept(t);
                    if (!pierce) stop = true;
                }
            }
            if (stop) break;
        }
    }

    private void aura(Player p, int ticks, Color col, Particle extra) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= ticks || !p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                t += 2;
                Location b = p.getLocation();
                for (int i = 0; i < 2; i++) {
                    double ang = t * 0.5 + i * Math.PI;
                    Location x = b.clone().add(Math.cos(ang) * 0.9, 0.2 + (t % 20) * 0.09, Math.sin(ang) * 0.9);
                    dust(x, col, 1.2f);
                    sp(x, extra, 1, 0.05);
                }
            }
        }.runTaskTimer(pl, 0, 2);
    }

    private boolean blink(Player p, double dist, Particle trail) {
        Location start = p.getLocation();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        for (double d = dist; d >= 1; d -= 0.5) {
            Location t = start.clone().add(dir.clone().multiply(d));
            if (!t.getBlock().isPassable() || !t.clone().add(0, 1, 0).getBlock().isPassable()) continue;
            if (p.getWorld().rayTraceBlocks(eye, dir, d, FluidCollisionMode.NEVER, true) != null) continue;
            for (double k = 0; k <= d; k += 0.5) {
                Location x = start.clone().add(dir.clone().multiply(k)).add(0, 1, 0);
                sp(x, trail, 2, 0.15);
                dust(x, Artist.NETTSPEND.dust, 1.3f);
            }
            p.teleport(t);
            p.setFallDistance(0);
            return true;
        }
        pl.bar(p, ChatColor.RED + "No room to move there.");
        return false;
    }

    // ==================================================================== CHE

    private boolean che(Player p, int s, int l) {
        Color col = Artist.CHE.dust;
        Location c = p.getLocation();
        switch (s) {
            case 0 -> { // Rest In Bass
                double R = 4 + l;
                for (int i = 1; i <= R; i++) {
                    final int r = i;
                    later(() -> ring(c, r, Math.max(10, r * 8), x -> {
                        sp(x, Particle.NOTE, 1, 0.1);
                        dust(x, col, 1.4f);
                    }), i);
                }
                sp(c, Particle.SONIC_BOOM, 1, 0);
                for (LivingEntity t : enemies(p, c, R)) {
                    hit(p, t, 3 + l);
                    knock(t, c, 1.1 + 0.2 * l, 0.5);
                }
            }
            case 1 -> { // Sayso Dash
                Vector dir = flat(p).setY(0.15).normalize().multiply(1.6 + 0.2 * l);
                p.setVelocity(dir);
                Set<UUID> done = new HashSet<>();
                new BukkitRunnable() {
                    int t = 0;

                    @Override
                    public void run() {
                        if (t++ >= 10 || !p.isOnline()) {
                            cancel();
                            return;
                        }
                        Location at = p.getLocation().add(0, 1, 0);
                        sp(at, Particle.FLAME, 6, 0.3);
                        dust(at, col, 1.5f, 8, 0.4);
                        sp(at, Particle.NOTE, 1, 0.3);
                        for (LivingEntity e : enemies(p, at, 2.2)) {
                            if (done.add(e.getUniqueId())) {
                                hit(p, e, 4 + l);
                                knock(e, p.getLocation(), 0.8, 0.4);
                            }
                        }
                    }
                }.runTaskTimer(pl, 0, 1);
            }
            case 2 -> { // Rage Drop
                p.setVelocity(new Vector(0, 1.3, 0));
                new BukkitRunnable() {
                    int t = 0;

                    @Override
                    public void run() {
                        if (!p.isOnline() || t++ > 70) {
                            cancel();
                            return;
                        }
                        Location at = p.getLocation();
                        p.setFallDistance(0);
                        dust(at, col, 1.6f, 6, 0.3);
                        sp(at, Particle.FLAME, 3, 0.2);
                        if (t == 12) p.setVelocity(new Vector(0, -3, 0));
                        if (t > 14 && p.isOnGround()) {
                            double R = 5 + l;
                            sp(at, Particle.EXPLOSION, 2, 0.3);
                            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.8f);
                            for (int i = 1; i <= R; i++) {
                                final int r = i;
                                later(() -> ring(at, r, Math.max(10, r * 8), x -> {
                                    sp(x, Particle.FLAME, 1, 0.1);
                                    dust(x, col, 1.8f);
                                }), i);
                            }
                            for (LivingEntity e : enemies(p, at, R)) {
                                hit(p, e, 7 + 2 * l);
                                knock(e, at, 1.4 + 0.2 * l, 0.7);
                            }
                            cancel();
                        }
                    }
                }.runTaskTimer(pl, 0, 1);
            }
        }
        return true;
    }

    // ============================================================ NINE VICIOUS

    private boolean nine(Player p, int s, int l) {
        Color col = Artist.NINE_VICIOUS.dust;
        Location c = p.getLocation();
        switch (s) {
            case 0 -> beam(p, p.getEyeLocation().getDirection(), 25 + 3 * l, 4 + 1.5 * l, false,
                x -> {
                    sp(x, Particle.SMOKE, 2, 0.05);
                    dust(x, col, 1.3f, 1, 0.03);
                    dust(x, Color.RED, 0.8f);
                },
                t -> {
                    eff(t, PotionEffectType.WITHER, 2 + l, 0);
                    eff(t, PotionEffectType.WEAKNESS, 4, 0);
                });
            case 1 -> {
                double dur = 8 + 2 * l;
                eff(p, PotionEffectType.STRENGTH, dur, l >= 3 ? 1 : 0);
                eff(p, PotionEffectType.SPEED, dur, 1);
                eff(p, PotionEffectType.RESISTANCE, dur, 0);
                sp(p.getLocation().add(0, 1, 0), Particle.SOUL_FIRE_FLAME, 40, 0.6);
                aura(p, (int) (dur * 20), col, Particle.SOUL_FIRE_FLAME);
            }
            case 2 -> {
                double R = 8 + l;
                for (int i = 1; i <= R; i++) {
                    final int r = i;
                    later(() -> ring(c, r, Math.max(10, r * 8), x -> {
                        sp(x, Particle.SOUL, 1, 0.2);
                        sp(x, Particle.SQUID_INK, 1, 0.2);
                    }), i);
                }
                for (LivingEntity t : enemies(p, c, R)) {
                    eff(t, PotionEffectType.BLINDNESS, 2 + 0.5 * l, 0);
                    eff(t, PotionEffectType.DARKNESS, 4 + l, 0);
                    eff(t, PotionEffectType.SLOWNESS, 3 + l, 1);
                    hit(p, t, 2 + l);
                }
                eff(p, PotionEffectType.SPEED, 5 + l, 1);
                if (rng.nextDouble() < pl.getConfig().getDouble("pizza-sword-chance", 0.25)) pizzaSword(p);
            }
        }
        return true;
    }

    /** Temporarily turns the held sword (or the first sword in the inventory) into a Pizza Sword. */
    private void pizzaSword(Player p) {
        if (pl.pizzaActive(p)) return;
        PlayerInventory inv = p.getInventory();
        int slot = -1;
        if (inv.getItemInMainHand().getType().name().endsWith("_SWORD")) {
            slot = inv.getHeldItemSlot();
        } else {
            for (int i = 0; i < 36; i++) {
                ItemStack it = inv.getItem(i);
                if (it != null && it.getType().name().endsWith("_SWORD")) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) {
            p.sendMessage(ChatColor.DARK_GRAY + "[Nine Vicious] " + ChatColor.GRAY + "You got no sword to pizza-fy.");
            return;
        }
        pl.startPizza(p, slot);
        Location at = p.getLocation().add(0, 1.2, 0);
        sp(at, Particle.FLAME, 30, 0.6);
        dust(at, Color.fromRGB(255, 180, 40), 1.6f, 25, 0.6);
        dust(at, Color.fromRGB(220, 40, 30), 1.4f, 15, 0.6);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 1f, 0.8f);
        p.sendMessage(ChatColor.DARK_GRAY + "[Nine Vicious] " + ChatColor.GOLD + "Your sword is now a PIZZA SWORD for "
            + pl.getConfig().getInt("pizza-sword-seconds", 20) + " seconds.");
    }

    // ============================================================ PRETTI FUN

    private Color randColor() {
        return Color.fromRGB(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256));
    }

    private boolean pretti(Player p, int s, int l) {
        Location c = p.getLocation();
        switch (s) {
            case 0 -> { // Confetti Pop
                double R = 5 + l;
                Location mid = c.clone().add(0, 1, 0);
                sp(mid, Particle.FIREWORK, 60, 1.5);
                for (int i = 0; i < 12; i++) dust(mid, randColor(), 1.6f, 8, R * 0.4);
                for (LivingEntity t : enemies(p, c, R)) {
                    hit(p, t, 2 + l);
                    eff(t, PotionEffectType.SLOWNESS, 3 + l, 1);
                    eff(t, PotionEffectType.GLOWING, 6, 0);
                }
            }
            case 1 -> { // Fun Mode
                PotionEffectType[] pool = {PotionEffectType.SPEED, PotionEffectType.RESISTANCE,
                    PotionEffectType.REGENERATION, PotionEffectType.ABSORPTION, PotionEffectType.STRENGTH};
                for (Player a : allies(p, c, 8)) {
                    PotionEffectType t = pool[rng.nextInt(pool.length)];
                    eff(a, t, 6 + 2 * l, l >= 4 ? 1 : 0);
                    Location m = a.getLocation().add(0, 1, 0);
                    sp(m, Particle.HEART, 6, 0.5);
                    sp(m, Particle.NOTE, 8, 0.6);
                    dust(m, randColor(), 1.5f, 10, 0.6);
                }
            }
            case 2 -> { // Party Crash
                double R = 10;
                for (int i = 1; i <= R; i += 2) {
                    final int r = i;
                    later(() -> ring(c, r, Math.max(10, r * 6), x -> {
                        sp(x, Particle.FIREWORK, 1, 0.1);
                        dust(x, randColor(), 1.5f);
                    }), i / 2);
                }
                for (LivingEntity t : enemies(p, c, R)) {
                    eff(t, PotionEffectType.LEVITATION, 1.5 + 0.5 * l, 1);
                    eff(t, PotionEffectType.NAUSEA, 5, 0);
                    eff(t, PotionEffectType.GLOWING, 6, 0);
                    hit(p, t, 2 + l);
                }
            }
        }
        return true;
    }

    // =============================================================== NETTSPEND

    private boolean nett(Player p, int s, int l) {
        Color col = Artist.NETTSPEND.dust;
        switch (s) {
            case 0 -> {
                return blink(p, 6 + l, Particle.END_ROD);
            }
            case 1 -> { // Cloud Rap
                Location zone = p.getLocation().clone();
                int total = (int) ((5 + l / 2.0) * 20);
                new BukkitRunnable() {
                    int t = 0;

                    @Override
                    public void run() {
                        if (t >= total) {
                            cancel();
                            return;
                        }
                        ring(zone, 4.5, 24, x -> {
                            sp(x, Particle.CLOUD, 1, 0.2);
                            dust(x, col, 1.4f);
                        });
                        sp(zone.clone().add(0, 0.5, 0), Particle.CLOUD, 10, 1.8);
                        if (t % 10 == 0) {
                            for (LivingEntity e : enemies(p, zone, 4.5)) {
                                eff(e, PotionEffectType.SLOWNESS, 2, 2);
                                eff(e, PotionEffectType.WEAKNESS, 2, 0);
                                hit(p, e, 1 + 0.3 * l);
                            }
                            for (Player a : allies(p, zone, 4.5)) eff(a, PotionEffectType.SPEED, 2, 1);
                        }
                        t += 5;
                    }
                }.runTaskTimer(pl, 0, 5);
            }
            case 2 -> { // Plug Overdose
                Location start = p.getLocation().clone();
                if (!blink(p, 10 + 2 * l, Particle.CLOUD)) return false;
                sp(start.clone().add(0, 1, 0), Particle.CLOUD, 80, 1.2);
                for (LivingEntity t : enemies(p, start, 5)) {
                    hit(p, t, 3 + l);
                    eff(t, PotionEffectType.SLOWNESS, 3, 1);
                }
                eff(p, PotionEffectType.INVISIBILITY, 4 + l, 0);
                eff(p, PotionEffectType.SPEED, 4, 2);
            }
        }
        return true;
    }

    // ================================================================ OSAMASON

    private boolean osama(Player p, int s, int l) {
        Color col = Artist.OSAMASON.dust;
        switch (s) {
            case 0 -> { // Rage Scream
                Vector dir = p.getEyeLocation().getDirection().normalize();
                double range = 8 + l;
                Location eye = p.getEyeLocation();
                for (double d = 1; d <= range; d += 1) {
                    Location at = eye.clone().add(dir.clone().multiply(d));
                    dust(at, col, 1.6f, 6, d * 0.25);
                    sp(at, Particle.WITCH, 2, d * 0.2);
                    if (d == 2 || d == 5) sp(at, Particle.SONIC_BOOM, 1, 0);
                }
                for (LivingEntity t : enemies(p, p.getLocation(), range)) {
                    Vector to = t.getLocation().add(0, t.getHeight() / 2, 0).toVector().subtract(eye.toVector());
                    if (to.lengthSquared() < 0.01) continue;
                    if (dir.dot(to.clone().normalize()) > 0.6) {
                        hit(p, t, 4 + 1.5 * l);
                        t.setVelocity(dir.clone().multiply(1.4 + 0.2 * l).setY(0.4));
                    }
                }
            }
            case 1 -> { // Mosh Pit
                Location center = p.getLocation().add(flat(p).multiply(5));
                new BukkitRunnable() {
                    int t = 0;

                    @Override
                    public void run() {
                        if (t >= 60) {
                            cancel();
                            return;
                        }
                        double rot = t * 0.4;
                        for (int i = 0; i < 3; i++) {
                            double ang = rot + i * (2 * Math.PI / 3);
                            for (double r = 1; r <= 6; r += 1.5) {
                                Location x = center.clone().add(Math.cos(ang + r * 0.5) * r, 0.3, Math.sin(ang + r * 0.5) * r);
                                dust(x, col, 1.4f);
                                sp(x, Particle.WITCH, 1, 0.1);
                            }
                        }
                        for (LivingEntity e : enemies(p, center, 7)) {
                            Vector pull = center.toVector().subtract(e.getLocation().toVector());
                            pull.setY(0);
                            if (pull.lengthSquared() > 0.25) e.setVelocity(pull.normalize().multiply(0.35).setY(0.05));
                            if (t % 10 == 0) hit(p, e, 1 + 0.5 * l);
                        }
                        t++;
                    }
                }.runTaskTimer(pl, 0, 1);
            }
            case 2 -> { // Laser Eyes
                int total = (int) ((3 + l) * 20);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.8f);
                new BukkitRunnable() {
                    int tick = 0;

                    @Override
                    public void run() {
                        if (tick >= total || !p.isOnline() || p.isDead()) {
                            cancel();
                            return;
                        }
                        boolean dmgTick = tick % 10 == 0;
                        Vector d = p.getEyeLocation().getDirection();
                        beam(p, d, 25, dmgTick ? 2 + 0.7 * l : 0, true,
                            x -> {
                                dust(x, Color.RED, 0.8f);
                                dust(x, col, 1.0f);
                            },
                            e -> e.setFireTicks(60));
                        Location eyes = p.getEyeLocation().add(d.clone().multiply(0.5));
                        sp(eyes, Particle.FLAME, 3, 0.05);
                        dust(eyes, Color.RED, 1.4f, 4, 0.1);
                        tick += 2;
                    }
                }.runTaskTimer(pl, 0, 2);
            }
        }
        return true;
    }

    // =========================================================== XAVIERSOBASED

    private boolean xavier(Player p, int s, int l) {
        Color col = Artist.XAVIERSOBASED.dust;
        Location c = p.getLocation();
        switch (s) {
            case 0 -> beam(p, p.getEyeLocation().getDirection(), 30, 3.5 + 1.2 * l, true,
                x -> {
                    sp(x, Particle.END_ROD, 1, 0.02);
                    sp(x, Particle.ELECTRIC_SPARK, 1, 0.05);
                    dust(x, col, 1.2f);
                }, null);
            case 1 -> {
                double dur = 12 + 2 * l;
                eff(p, PotionEffectType.ABSORPTION, dur, l / 2);
                eff(p, PotionEffectType.RESISTANCE, dur, 0);
                sp(p.getLocation().add(0, 1, 0), Particle.ENCHANT, 60, 0.8);
                aura(p, (int) (dur * 20), col, Particle.ENCHANT);
            }
            case 2 -> {
                for (Player a : allies(p, c, 8 + l)) {
                    pl.heal(a, 4 + 2 * l);
                    eff(a, PotionEffectType.REGENERATION, 5 + l, 1);
                    sp(a.getLocation().add(0, 1, 0), Particle.HEART, 8, 0.5);
                    dust(a.getLocation().add(0, 1, 0), col, 1.5f, 12, 0.6);
                }
                for (LivingEntity t : enemies(p, c, 8 + l)) eff(t, PotionEffectType.WEAKNESS, 5, 0);
                for (int i = 1; i <= 8 + l; i += 2) {
                    final int r = i;
                    later(() -> ring(c, r, Math.max(10, r * 6), x -> sp(x, Particle.END_ROD, 1, 0.05)), i / 2);
                }
                double phase = 6 + l;
                pl.startPhase(p, phase);
                aura(p, (int) (phase * 20), col, Particle.END_ROD);
                pl.bar(p, ChatColor.YELLOW + "Sobased: 50% of hits on you will whiff for " + (int) phase + "s");
            }
        }
        return true;
    }

    // ================================================================= GLOKK40

    private boolean glokk(Player p, int s, int l) {
        Color col = Artist.GLOKK40.dust;
        switch (s) {
            case 0 -> { // Spaz Out
                int shots = 4 + l;
                new BukkitRunnable() {
                    int n = 0;

                    @Override
                    public void run() {
                        if (n++ >= shots || !p.isOnline()) {
                            cancel();
                            return;
                        }
                        Vector d = p.getEyeLocation().getDirection().add(
                            new Vector(rng.nextDouble() - 0.5, rng.nextDouble() - 0.5, rng.nextDouble() - 0.5).multiply(0.12));
                        beam(p, d, 20, 2 + 0.6 * l, false, x -> {
                            sp(x, Particle.CRIT, 1, 0.02);
                            dust(x, col, 0.9f);
                        }, null);
                        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 0.6f, 1.6f);
                    }
                }.runTaskTimer(pl, 0, 2);
            }
            case 1 -> { // Glock Spray
                int n = 6 + 2 * l;
                Location eye = p.getEyeLocation();
                Vector dir = eye.getDirection();
                sp(eye.clone().add(dir), Particle.ELECTRIC_SPARK, 20, 0.3);
                for (int i = 0; i < n; i++) {
                    Vector d = dir.clone().add(new Vector(rng.nextDouble() - 0.5, rng.nextDouble() - 0.3, rng.nextDouble() - 0.5).multiply(0.45));
                    Arrow ar = p.getWorld().spawnArrow(eye.clone().add(dir), d, 1.8f, 0f);
                    ar.setShooter(p);
                    ar.setDamage(1.5 + 0.3 * l);
                    ar.setCritical(true);
                    ar.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    later(ar::remove, 60);
                }
            }
            case 2 -> { // Frenzy
                double dur = 8 + 2 * l;
                eff(p, PotionEffectType.HASTE, dur, 2);
                eff(p, PotionEffectType.SPEED, dur, 1);
                eff(p, PotionEffectType.JUMP_BOOST, dur, 1);
                eff(p, PotionEffectType.STRENGTH, dur, 0);
                sp(p.getLocation().add(0, 1, 0), Particle.ELECTRIC_SPARK, 60, 0.8);
                aura(p, (int) (dur * 20), col, Particle.ELECTRIC_SPARK);
            }
        }
        return true;
    }

    // ================================================================= BLEOOD

    private boolean bleood(Player p, int s, int l) {
        Color col = Artist.BLEOOD.dust;
        switch (s) {
            case 0 -> { // Blood Drain
                Location eye = p.getEyeLocation();
                RayTraceResult r = p.getWorld().rayTraceEntities(eye, eye.getDirection(), 14, 0.8,
                    e -> e instanceof LivingEntity && e != p && !(e instanceof ArmorStand)
                        && !(e instanceof Player t && pl.isTrusted(p, t)));
                if (r == null || !(r.getHitEntity() instanceof LivingEntity t)) {
                    pl.bar(p, ChatColor.RED + "No target in range.");
                    return false;
                }
                double dmg = 3 + l;
                hit(p, t, dmg);
                pl.heal(p, dmg);
                Location from = t.getLocation().add(0, t.getHeight() / 2, 0);
                Vector to = eye.clone().subtract(0, 0.3, 0).toVector().subtract(from.toVector());
                double len = to.length();
                to.normalize();
                for (double d = 0; d < len; d += 0.4) {
                    Location x = from.clone().add(to.clone().multiply(d));
                    dust(x, col, 1.4f);
                    if (d % 1.2 < 0.4) sp(x, Particle.HEART, 1, 0.05);
                }
            }
            case 1 -> { // Crimson Rain
                Location center = p.getLocation().add(flat(p).multiply(5));
                double R = 5 + l / 2.0;
                new BukkitRunnable() {
                    int t = 0;

                    @Override
                    public void run() {
                        if (t >= 100) {
                            cancel();
                            return;
                        }
                        for (int i = 0; i < 12; i++) {
                            double ang = rng.nextDouble() * 2 * Math.PI;
                            double rad = Math.sqrt(rng.nextDouble()) * R;
                            Location x = center.clone().add(Math.cos(ang) * rad, 1 + rng.nextDouble() * 3, Math.sin(ang) * rad);
                            dust(x, col, 1.3f);
                        }
                        if (t % 3 == 0) ring(center, R, 24, x -> sp(x, Particle.CRIMSON_SPORE, 1, 0.1));
                        if (t % 10 == 0) {
                            for (LivingEntity e : enemies(p, center, R)) hit(p, e, 1 + 0.4 * l);
                        }
                        t += 1;
                    }
                }.runTaskTimer(pl, 0, 1);
            }
            case 2 -> { // Blood Pact
                if (p.getHealth() <= 8) {
                    pl.bar(p, ChatColor.RED + "Not enough blood. You need more than 4 hearts.");
                    return false;
                }
                p.setHealth(p.getHealth() - 6);
                double dur = 8 + 2 * l;
                pl.pactUntil.put(p.getUniqueId(), System.currentTimeMillis() + (long) (dur * 1000));
                eff(p, PotionEffectType.STRENGTH, dur, l >= 4 ? 2 : 1);
                eff(p, PotionEffectType.SPEED, dur, 0);
                eff(p, PotionEffectType.RESISTANCE, dur, 0);
                Location c = p.getLocation();
                for (int i = 1; i <= 5; i++) {
                    final int r = i;
                    later(() -> ring(c, r, Math.max(10, r * 8), x -> dust(x, col, 1.8f)), i);
                }
                aura(p, (int) (dur * 20), col, Particle.CRIMSON_SPORE);
            }
        }
        return true;
    }
}
