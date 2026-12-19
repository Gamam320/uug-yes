package com.undergroundartists;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Artist menu + trust menu.
 *
 * With the resource pack loaded, the inventory title is a custom font glyph that paints a full
 * 176x222 themed background (see tools/generate_pack.py) and icons use item_model components.
 * Without the pack it falls back to a plain titled chest with vanilla items.
 */
public class Gui implements Listener {

    public enum Kind { MAIN, TRUST }

    public static class Holder implements InventoryHolder {
        final Kind kind;
        Inventory inv;
        final List<UUID> trustSlots = new ArrayList<>();

        Holder(Kind kind) {
            this.kind = kind;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final Key FONT = Key.key("undergroundartists", "gui");
    private static final int CARD = 4;
    private static final int[] ABILITY = {20, 22, 24};
    private static final int[] CHIP = {29, 31, 33};
    private static final int BTN_TRUST = 47, BTN_HYPE = 49, BTN_SHUFFLE = 51;
    private static final int TRUST_BACK = 49;

    private final UndergroundArtists pl;
    private final Map<UUID, Long> shuffleConfirm = new HashMap<>();

    public Gui(UndergroundArtists pl) {
        this.pl = pl;
    }

    // ------------------------------------------------------------- helpers

    private static Component comp(String legacy) {
        return LegacyComponentSerializer.legacySection().deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    private static List<String> wrap(String color, String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() + word.length() + 1 > width && line.length() > 0) {
                out.add(color + line);
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(color + line);
        return out;
    }

    private Component title(Player p, Kind kind, Artist a) {
        if (pl.packLoaded(p)) {
            char glyph = kind == Kind.MAIN ? (char) (0xE010 + a.ordinal()) : (char) 0xE020;
            // \uF808 = -8px space so the 176px panel lines up with the container's left edge
            return Component.text("\uF808" + glyph).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
        }
        return kind == Kind.MAIN
            ? Component.text(a.display + " - Artist Menu", NamedTextColor.GOLD)
            : Component.text("Trusted Players", NamedTextColor.AQUA);
    }

    private ItemStack icon(boolean pack, String model, Material fallback, String name, List<String> lore, boolean glint) {
        ItemStack it = new ItemStack(pack ? Material.PAPER : fallback);
        ItemMeta m = it.getItemMeta();
        m.displayName(comp(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(comp(s));
        m.lore(l);
        if (pack) {
            NamespacedKey k = NamespacedKey.fromString("undergroundartists:" + model);
            if (k != null) m.setItemModel(k);
        }
        if (glint) m.setEnchantmentGlintOverride(true);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        it.setItemMeta(m);
        return it;
    }

    private static String secs(double s) {
        return String.format("%.0fs", Math.ceil(s));
    }

    // ------------------------------------------------------------ main menu

    public void openMain(Player p) {
        Artist a = pl.getArtist(p.getUniqueId());
        if (a == null) {
            p.sendMessage(ChatColor.RED + "You don't have an artist yet. Rejoin the server.");
            return;
        }
        Holder h = new Holder(Kind.MAIN);
        h.inv = Bukkit.createInventory(h, 54, title(p, Kind.MAIN, a));
        fillMain(p, h.inv);
        p.openInventory(h.inv);
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.5f, 1.4f);
    }

    private void fillMain(Player p, Inventory inv) {
        UUID id = p.getUniqueId();
        Artist a = pl.getArtist(id);
        if (a == null) return;
        boolean pack = pl.packLoaded(p);
        int max = pl.getConfig().getInt("max-level", 5);
        int per = Math.max(1, pl.getConfig().getInt("kills-per-level", 3));
        int lvl = pl.level(id);
        int kills = pl.getKills(id);
        boolean flow = pl.inFlow(p);
        int bonus = flow ? pl.getConfig().getInt("flow-ability-bonus", 2) : 0;
        int eff = lvl + bonus;
        inv.clear();

        // ---- artist card
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + "Passive");
        lore.addAll(wrap(a.color.toString(), a.passive, 38));
        lore.add("");
        lore.add(ChatColor.GRAY + "Hype Level: " + ChatColor.GOLD + lvl + ChatColor.GRAY + "/" + max);
        lore.add(ChatColor.DARK_GRAY + "" + kills + " kills - "
            + (lvl >= max ? "max level" : (per - kills % per) + " kills to next level"));
        lore.add("");
        if (flow) {
            lore.add(ChatColor.GOLD + "" + ChatColor.BOLD + "FLOW STATE " + ChatColor.GOLD + pl.flowSecondsLeft(p) + "s");
            lore.add(ChatColor.GRAY + "Strength II, abilities +" + bonus + " levels");
        } else {
            lore.add(ChatColor.GRAY + "Flow State: " + ChatColor.YELLOW + "5 melee hits in a row");
        }
        inv.setItem(CARD, icon(pack, "artist_" + a.key(), Material.NOTE_BLOCK,
            a.color + "" + ChatColor.BOLD + a.display, lore, flow));

        // ---- abilities + status chips
        String[] keyHint = {"Press F", "Sneak + press F", "Sprint + press F"};
        Material[] fallback = {Material.BLAZE_POWDER, Material.FEATHER, Material.NETHER_STAR};
        for (int i = 0; i < 3; i++) {
            boolean unlocked = pl.isUnlocked(id, i);
            List<String> l = new ArrayList<>(wrap(ChatColor.GRAY.toString(), a.descs[i], 38));
            l.add("");
            if (unlocked) {
                long remMs = pl.cooldownRemainingMs(id, i);
                l.add(ChatColor.GRAY + "Cooldown: " + ChatColor.WHITE + secs(pl.cooldownSeconds(a, i, eff)));
                l.add(remMs > 0
                    ? ChatColor.RED + "Cooling down: " + secs(remMs / 1000.0)
                    : ChatColor.GREEN + "" + ChatColor.BOLD + "READY");
                l.add("");
                l.add(ChatColor.DARK_GRAY + "Cast: " + keyHint[i] + " (or /ability " + (i + 1) + ")");
                l.add(ChatColor.YELLOW + "Click to cast now");
                inv.setItem(ABILITY[i], icon(pack, "ability_" + a.key() + "_" + (i + 1), fallback[i],
                    a.color + "" + ChatColor.BOLD + a.names[i], l, remMs <= 0));
                List<String> cl = new ArrayList<>();
                cl.add(ChatColor.GRAY + "Hype Lv " + eff + " power" + (bonus > 0 ? ChatColor.GOLD + " (Flow +" + bonus + ")" : ""));
                inv.setItem(CHIP[i], icon(pack, "chip_unlocked", Material.LIME_DYE, ChatColor.GREEN + "Unlocked", cl, false));
            } else {
                int cost = pl.unlockCost(i);
                int have = pl.countItems(p, pl.NOTE_KEY);
                l.add(ChatColor.LIGHT_PURPLE + "Unlock cost: " + cost + " Music Notes");
                l.add(ChatColor.GRAY + "You have: " + (have >= cost ? ChatColor.GREEN : ChatColor.RED) + have);
                l.add("");
                l.add(i == 2 && !pl.isUnlocked(id, 1)
                    ? ChatColor.RED + "Unlock " + a.names[1] + " first"
                    : ChatColor.YELLOW + "Click to unlock");
                inv.setItem(ABILITY[i], icon(pack, "lock", Material.BARRIER,
                    ChatColor.RED + a.names[i] + ChatColor.DARK_GRAY + " (Locked)", l, false));
                List<String> cl = new ArrayList<>();
                cl.add(ChatColor.LIGHT_PURPLE + "" + cost + " Music Notes");
                cl.add(ChatColor.GRAY + "Craft them or kill players (50% drop).");
                cl.add(ChatColor.YELLOW + "Click to unlock");
                inv.setItem(CHIP[i], icon(pack, "chip_locked", Material.RED_DYE, ChatColor.RED + "Locked", cl, false));
            }
        }

        // ---- buttons
        List<String> tl = new ArrayList<>(wrap(ChatColor.GRAY.toString(), "Trusted players are never hurt by your abilities or attacks.", 38));
        tl.add("");
        tl.add(ChatColor.GRAY + "Trusted: " + ChatColor.AQUA + pl.trustedList(id).size());
        tl.add(ChatColor.YELLOW + "Click to manage");
        inv.setItem(BTN_TRUST, icon(pack, "btn_trust", Material.PLAYER_HEAD, ChatColor.AQUA + "" + ChatColor.BOLD + "Trusted Players", tl, false));

        List<String> hl = new ArrayList<>();
        hl.addAll(wrap(ChatColor.GRAY.toString(), "Kill players to raise your Hype Level. Higher levels make abilities stronger.", 38));
        hl.add("");
        hl.addAll(wrap(ChatColor.GRAY.toString(), "Land 5 melee hits in a row (max 2.5s between hits) for Flow State: Strength II and abilities +"
            + pl.getConfig().getInt("flow-ability-bonus", 2) + " levels for 15s.", 38));
        hl.add("");
        hl.add(ChatColor.LIGHT_PURPLE + "Music Notes: " + ChatColor.WHITE + pl.countItems(p, pl.NOTE_KEY));
        inv.setItem(BTN_HYPE, icon(pack, "btn_hype", Material.BLAZE_POWDER, ChatColor.GOLD + "" + ChatColor.BOLD + "Hype & Flow", hl, flow));

        boolean pending = shuffleConfirm.getOrDefault(id, 0L) > System.currentTimeMillis();
        List<String> sl = new ArrayList<>(wrap(ChatColor.GRAY.toString(), "Reroll into a different artist. This locks abilities 2 and 3 again.", 38));
        sl.add("");
        sl.add(ChatColor.GRAY + "Shufflers: " + ChatColor.WHITE + pl.countItems(p, pl.SHUFFLER_KEY));
        sl.add(pending ? ChatColor.RED + "" + ChatColor.BOLD + "Click again to confirm!" : ChatColor.YELLOW + "Click twice to reroll");
        inv.setItem(BTN_SHUFFLE, icon(pack, "btn_shuffle", Material.ECHO_SHARD, ChatColor.AQUA + "" + ChatColor.BOLD + "Artist Shuffler", sl, pending));
    }

    /** Called every few ticks so cooldown timers in an open menu keep counting down. */
    public void tickOpenMenus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Inventory top = p.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof Holder h && h.kind == Kind.MAIN) fillMain(p, top);
        }
    }

    // ----------------------------------------------------------- trust menu

    public void openTrust(Player p) {
        Holder h = new Holder(Kind.TRUST);
        h.inv = Bukkit.createInventory(h, 54, title(p, Kind.TRUST, null));
        fillTrust(p, h);
        p.openInventory(h.inv);
    }

    private void fillTrust(Player p, Holder h) {
        boolean pack = pl.packLoaded(p);
        UUID me = p.getUniqueId();
        Inventory inv = h.inv;
        inv.clear();
        h.trustSlots.clear();
        List<UUID> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.getUniqueId().equals(me)) list.add(o.getUniqueId());
        }
        for (String s : pl.trustedList(me)) {
            UUID u = UUID.fromString(s);
            if (!list.contains(u)) list.add(u);
        }
        for (int i = 0; i < Math.min(45, list.size()); i++) {
            UUID u = list.get(i);
            h.trustSlots.add(u);
            OfflinePlayer op = Bukkit.getOfflinePlayer(u);
            boolean mine = pl.trusts(me, u);
            boolean theirs = pl.trusts(u, me);
            String name = op.getName() != null ? op.getName() : u.toString().substring(0, 8);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setOwningPlayer(op);
            sm.displayName(comp((mine ? ChatColor.GREEN : ChatColor.WHITE) + "" + ChatColor.BOLD + name));
            List<Component> lore = new ArrayList<>();
            lore.add(comp(op.isOnline() ? ChatColor.GREEN + "Online" : ChatColor.DARK_GRAY + "Offline"));
            lore.add(comp(mine ? ChatColor.AQUA + "You trust them" : ChatColor.GRAY + "Not trusted"));
            if (theirs) lore.add(comp(ChatColor.AQUA + "They trust you"));
            lore.add(Component.empty());
            lore.add(comp(mine ? ChatColor.RED + "Click to untrust" : ChatColor.YELLOW + "Click to trust"));
            sm.lore(lore);
            if (mine) sm.setEnchantmentGlintOverride(true);
            head.setItemMeta(sm);
            inv.setItem(i, head);
        }
        inv.setItem(TRUST_BACK, icon(pack, "btn_back", Material.ARROW, ChatColor.GRAY + "" + ChatColor.BOLD + "Back",
            List.of(ChatColor.GRAY + "Return to the artist menu"), false));
    }

    // ---------------------------------------------------------------- clicks

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(top)) return;
        int slot = e.getRawSlot();
        if (h.kind == Kind.MAIN) mainClick(p, h, slot);
        else trustClick(p, h, slot);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    private void mainClick(Player p, Holder h, int slot) {
        UUID id = p.getUniqueId();
        for (int i = 0; i < 3; i++) {
            if (slot == ABILITY[i] || slot == CHIP[i]) {
                click(p);
                if (!pl.isUnlocked(id, i)) {
                    if (pl.unlockSlot(p, i)) fillMain(p, h.inv);
                } else {
                    p.closeInventory();
                    pl.tryCast(p, i);
                }
                return;
            }
        }
        if (slot == BTN_TRUST) {
            click(p);
            openTrust(p);
        } else if (slot == BTN_SHUFFLE) {
            click(p);
            long now = System.currentTimeMillis();
            if (shuffleConfirm.getOrDefault(id, 0L) > now) {
                ItemStack shuffler = pl.findItem(p, pl.SHUFFLER_KEY);
                shuffleConfirm.remove(id);
                if (shuffler == null) {
                    pl.bar(p, ChatColor.RED + "You don't have an Artist Shuffler. Craft one!");
                    fillMain(p, h.inv);
                    return;
                }
                p.closeInventory();
                pl.useShuffler(p, shuffler);
            } else {
                shuffleConfirm.put(id, now + 5000);
                pl.bar(p, ChatColor.YELLOW + "Click the Shuffler again within 5 seconds to reroll.");
                fillMain(p, h.inv);
            }
        }
    }

    private void trustClick(Player p, Holder h, int slot) {
        if (slot == TRUST_BACK) {
            click(p);
            openMain(p);
            return;
        }
        if (slot < 0 || slot >= h.trustSlots.size()) return;
        click(p);
        UUID me = p.getUniqueId();
        UUID target = h.trustSlots.get(slot);
        Player online = Bukkit.getPlayer(target);
        if (pl.trusts(me, target)) {
            pl.removeTrust(me, target);
            pl.bar(p, ChatColor.YELLOW + "You no longer trust " + (online != null ? online.getName() : "them") + ".");
        } else {
            pl.addTrust(me, target);
            pl.bar(p, ChatColor.GREEN + "You now trust " + (online != null ? online.getName() : "them") + ".");
            if (online != null) online.sendMessage(ChatColor.GREEN + p.getName() + " trusts you now. Their abilities and attacks won't hurt you.");
        }
        fillTrust(p, h);
    }
}
