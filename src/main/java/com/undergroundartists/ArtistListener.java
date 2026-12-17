package com.undergroundartists;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class ArtistListener implements Listener {
    private final UndergroundArtists pl;

    public ArtistListener(UndergroundArtists pl) {
        this.pl = pl;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        pl.ensureMic(p);
        pl.sendPack(p);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            Artist a = pl.getArtist(p.getUniqueId());
            if (a == null || pl.getConfig().getBoolean("roll-every-join", false)) {
                pl.roll(p, null);
            } else {
                p.sendMessage(a.color + "Welcome back, " + a.display + "! " + ChatColor.GRAY
                    + "Hold your Mic to cast (right-click / sneak+right-click / F). Type /artist for your menu.");
                if (a == Artist.NINE_VICIOUS) pl.cornball(p);
            }
        }, 20L);
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent e) {
        pl.packStatus(e.getPlayer(), e.getStatus().name());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pl.revertPizza(e.getPlayer());
        pl.forgetPlayer(e.getPlayer());
        pl.save();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action ac = e.getAction();
        if (ac != Action.RIGHT_CLICK_AIR && ac != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        if (it == null) return;
        Player p = e.getPlayer();
        if (pl.isItem(it, pl.MIC_KEY)) {
            e.setCancelled(true);
            pl.tryCast(p, p.isSneaking() ? 1 : 0);
        } else if (pl.isItem(it, pl.NOTE_KEY)) {
            e.setCancelled(true);
            pl.useNote(p, it);
        } else if (pl.isItem(it, pl.SHUFFLER_KEY)) {
            e.setCancelled(true);
            pl.useShuffler(p, it);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        // the item the player was holding ends up in the offhand slot of the event
        if (pl.isItem(e.getOffHandItem(), pl.MIC_KEY)) {
            e.setCancelled(true);
            pl.tryCast(e.getPlayer(), 2);
        }
    }

    // The temporary Pizza Sword can't be dropped or stashed in containers.
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (pl.isTempPizza(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING) return;
        boolean clickedTop = e.getRawSlot() >= 0 && e.getRawSlot() < top.getSize();
        if (pl.isTempPizza(e.getCurrentItem()) && e.isShiftClick() && !clickedTop) e.setCancelled(true);
        if (pl.isTempPizza(e.getCursor()) && clickedTop) e.setCancelled(true);
        if (clickedTop && e.getClick() == ClickType.NUMBER_KEY
            && pl.isTempPizza(e.getWhoClicked().getInventory().getItem(e.getHotbarButton()))) e.setCancelled(true);
        if (clickedTop && e.getClick() == ClickType.SWAP_OFFHAND
            && pl.isTempPizza(e.getWhoClicked().getInventory().getItemInOffHand())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING || !pl.isTempPizza(e.getOldCursor())) return;
        for (int slot : e.getRawSlots()) {
            if (slot < top.getSize()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        pl.handleDeathDrops(victim, e.getDrops());
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        int before = pl.level(killer.getUniqueId());
        pl.addKill(killer.getUniqueId());
        int after = pl.level(killer.getUniqueId());
        if (after > before) {
            killer.sendMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "HYPE LEVEL UP! " + ChatColor.GRAY
                + "Level " + after + ": stronger abilities, shorter cooldowns.");
        }
        if (pl.rng().nextDouble() < pl.getConfig().getDouble("note-drop-chance", 0.5)) {
            victim.getWorld().dropItemNaturally(victim.getLocation(), pl.noteItem(1));
            killer.sendMessage(ChatColor.LIGHT_PURPLE + "A Music Note dropped!");
        } else {
            killer.sendMessage(ChatColor.GRAY + "No Music Note dropped this time.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        Artist a = pl.getArtist(p.getUniqueId());
        if (a == Artist.PRETTI_FUN || a == Artist.NETTSPEND) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Player damager = null;
        if (e.getDamager() instanceof Player p) damager = p;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player shooter) damager = shooter;

        if (damager != null && e.getEntity() instanceof Player victim && !victim.equals(damager)
            && pl.getConfig().getBoolean("trust-blocks-pvp", true) && pl.isTrusted(damager, victim)) {
            e.setCancelled(true);
            return;
        }
        // Sobased Aura: chance for the hit to whiff, like the target is in creative
        if (e.getEntity() instanceof Player xav && pl.phaseActive(xav)
            && pl.rng().nextDouble() < pl.getConfig().getDouble("sobased-dodge-chance", 0.5)) {
            e.setCancelled(true);
            xav.getWorld().spawnParticle(Particle.END_ROD, xav.getLocation().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.05);
            xav.getWorld().playSound(xav.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);
            if (damager != null) pl.bar(damager, ChatColor.YELLOW + "Missed!");
            return;
        }
        // getting hit breaks your flow combo
        if (e.getEntity() instanceof Player hurt) pl.resetCombo(hurt);
        if (damager == null) return;

        // 5-hit melee combo -> Flow State
        if (e.getDamager() instanceof Player melee && e.getEntity() instanceof LivingEntity target
            && (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)) {
            pl.meleeHit(melee, target);
        }

        if (pl.getArtist(damager.getUniqueId()) == Artist.BLEOOD && e.getEntity() instanceof LivingEntity) {
            double pct = pl.pactActive(damager) ? 0.25 : 0.08;
            pl.heal(damager, e.getFinalDamage() * pct);
            damager.getWorld().spawnParticle(Particle.HEART, damager.getLocation().add(0, 1.5, 0), 1, 0.3, 0.2, 0.3, 0);
        }
    }
}
