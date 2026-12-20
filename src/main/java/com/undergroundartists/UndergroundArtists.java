package com.undergroundartists;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class UndergroundArtists extends JavaPlugin {

    public NamespacedKey NOTE_KEY, SHUFFLER_KEY, MIC_KEY, PIZZA_KEY, PIZZA_TOKEN_KEY;
    public final Map<UUID, Long> pactUntil = new HashMap<>();
    private final Map<UUID, long[]> cooldowns = new HashMap<>();
    private final Random rng = new Random();
    private File dataFile;
    private YamlConfiguration data;
    private Abilities abilities;
    private NamespacedKey heartsKey;
    private Gui gui;
    private final Set<UUID> packLoaded = new HashSet<>();
    private final Map<UUID, Long> hudPause = new HashMap<>();
    private final Map<UUID, long[]> cooldownTotals = new HashMap<>();
    private static final Key HUD_FONT = Key.key("undergroundartists", "hud");
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("UndergroundArtists-pack".getBytes());
    public boolean inAbility = false;
    private final Map<UUID, Integer> comboCount = new HashMap<>();
    private final Map<UUID, Long> comboLast = new HashMap<>();
    private final Map<UUID, Long> flowUntil = new HashMap<>();
    private final Map<UUID, PizzaState> pizza = new HashMap<>();
    private final Map<UUID, Long> phaseUntil = new HashMap<>();

    private static class PizzaState {
        final String token;
        final ItemStack original;
        final BukkitTask task;

        PizzaState(String token, ItemStack original, BukkitTask task) {
            this.token = token;
            this.original = original;
            this.task = task;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        NOTE_KEY = new NamespacedKey(this, "music_note");
        SHUFFLER_KEY = new NamespacedKey(this, "artist_shuffler");
        MIC_KEY = new NamespacedKey(this, "artist_mic");
        PIZZA_KEY = new NamespacedKey(this, "pizza_sword");
        PIZZA_TOKEN_KEY = new NamespacedKey(this, "pizza_token");
        heartsKey = new NamespacedKey(this, "artist_bonus_hearts");
        abilities = new Abilities(this);
        gui = new Gui(this);
        getServer().getPluginManager().registerEvents(gui, this);

        getServer().getPluginManager().registerEvents(new ArtistListener(this), this);
        Commands cmds = new Commands(this);
        for (String name : new String[]{"artist", "ability", "trust", "untrust"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }
        registerRecipes();

        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    Artist a = getArtist(p.getUniqueId());
                    if (a == null || p.isDead()) continue;
                    passives(p, a);
                    ambient(p, a);
                }
            }
        }.runTaskTimer(this, 40L, 20L);

        // live GUI refresh (cooldown timers) + the always-on cooldown HUD
        new BukkitRunnable() {
            @Override
            public void run() {
                gui.tickOpenMenus();
                hudTick();
            }
        }.runTaskTimer(this, 10L, 5L);
    }

    public Gui gui() {
        return gui;
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            revertPizza(p);
            setBonusHearts(p, 0);
            setReach(p, 3.0);
        }
        save();
    }

    // ------------------------------------------------------------------ data

    private String path(UUID id) {
        return "players." + id;
    }

    public void save() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    public Random rng() {
        return rng;
    }

    public Artist getArtist(UUID id) {
        String s = data.getString(path(id) + ".artist");
        if (s == null) return null;
        try {
            return Artist.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setArtist(UUID id, Artist a) {
        data.set(path(id) + ".artist", a.name());
        save();
    }

    public boolean isUnlocked(UUID id, int slot) {
        return slot == 0 || data.getIntegerList(path(id) + ".unlocked").contains(slot);
    }

    public void unlock(UUID id, int slot) {
        List<Integer> l = new ArrayList<>(data.getIntegerList(path(id) + ".unlocked"));
        if (!l.contains(slot)) l.add(slot);
        data.set(path(id) + ".unlocked", l);
        save();
    }

    public void resetUnlocks(UUID id) {
        data.set(path(id) + ".unlocked", new ArrayList<Integer>());
        save();
    }

    public int getKills(UUID id) {
        return data.getInt(path(id) + ".kills", 0);
    }

    public void addKill(UUID id) {
        data.set(path(id) + ".kills", getKills(id) + 1);
        save();
    }

    public int level(UUID id) {
        int per = Math.max(1, getConfig().getInt("kills-per-level", 3));
        return Math.min(getConfig().getInt("max-level", 5), 1 + getKills(id) / per);
    }

    /**
     * Base cooldowns are 20s+ and grow with ability strength (ability 3 is the longest).
     * Hype Level / Flow State shave a small % off, but never below min-cooldown-seconds.
     */
    public double cooldownSeconds(Artist a, int slot, int lvl) {
        double reduction = getConfig().getDouble("cooldown-reduction-per-level", 0.05);
        double min = getConfig().getDouble("min-cooldown-seconds", 20.0);
        return Math.max(min, a.cds[slot] * (1.0 - reduction * (lvl - 1)));
    }

    public long cooldownRemainingMs(UUID id, int slot) {
        long[] cd = cooldowns.get(id);
        if (cd == null) return 0;
        return Math.max(0, cd[slot] - System.currentTimeMillis());
    }

    // ----------------------------------------------------------------- trust

    public List<String> trustedList(UUID owner) {
        return data.getStringList(path(owner) + ".trusted");
    }

    public boolean trusts(UUID owner, UUID other) {
        return trustedList(owner).contains(other.toString());
    }

    public void addTrust(UUID owner, UUID other) {
        List<String> l = new ArrayList<>(trustedList(owner));
        if (!l.contains(other.toString())) l.add(other.toString());
        data.set(path(owner) + ".trusted", l);
        save();
    }

    public void removeTrust(UUID owner, UUID other) {
        List<String> l = new ArrayList<>(trustedList(owner));
        l.remove(other.toString());
        data.set(path(owner) + ".trusted", l);
        save();
    }

    /** Trusted if EITHER player has trusted the other. */
    public boolean isTrusted(Player a, Player b) {
        return a.getUniqueId().equals(b.getUniqueId())
            || trusts(a.getUniqueId(), b.getUniqueId())
            || trusts(b.getUniqueId(), a.getUniqueId());
    }

    // ----------------------------------------------------------------- items

    private ItemStack makeItem(Material m, int amount, String name, List<String> lore, NamespacedKey key, String model) {
        ItemStack it = new ItemStack(m, amount);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        if (packEnabled()) {
            NamespacedKey mk = NamespacedKey.fromString("undergroundartists:" + model);
            if (mk != null) meta.setItemModel(mk);
        }
        it.setItemMeta(meta);
        return it;
    }

    public ItemStack noteItem(int amount) {
        return makeItem(Material.AMETHYST_SHARD, amount, ChatColor.LIGHT_PURPLE + "" + ChatColor.BOLD + "Music Note",
            List.of(ChatColor.GRAY + "Right-click to unlock your next ability.",
                ChatColor.DARK_GRAY + "Ability 2 and 3 need notes.",
                ChatColor.DARK_GRAY + "Craft it or kill players (50% drop)."), NOTE_KEY, "music_note");
    }

    public ItemStack shufflerItem() {
        return makeItem(Material.ECHO_SHARD, 1, ChatColor.AQUA + "" + ChatColor.BOLD + "Artist Shuffler",
            List.of(ChatColor.GRAY + "Right-click to reroll your artist.",
                ChatColor.DARK_GRAY + "You will get a DIFFERENT artist."), SHUFFLER_KEY, "artist_shuffler");
    }

    /** Netherite sword with Sharpness V. A non-null token makes it a temporary Pizza Sword. */
    public ItemStack pizzaSwordItem(String token) {
        int secs = getConfig().getInt("pizza-sword-seconds", 20);
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + "Blessed by Nine Vicious.");
        lore.add(ChatColor.DARK_GRAY + "Netherite sword, Sharpness V.");
        if (token != null) lore.add(ChatColor.RED + "Goes cold after " + secs + " seconds.");
        ItemStack it = makeItem(Material.NETHERITE_SWORD, 1, ChatColor.GOLD + "" + ChatColor.BOLD + "Pizza Sword", lore, PIZZA_KEY, "pizza_sword");
        ItemMeta m = it.getItemMeta();
        m.addEnchant(Enchantment.SHARPNESS, 5, true);
        if (token != null) m.getPersistentDataContainer().set(PIZZA_TOKEN_KEY, PersistentDataType.STRING, token);
        it.setItemMeta(m);
        return it;
    }

    public ItemStack pizzaSwordItem() {
        return pizzaSwordItem(null);
    }

    public boolean isTempPizza(ItemStack it) {
        return it != null && it.hasItemMeta()
            && it.getItemMeta().getPersistentDataContainer().has(PIZZA_TOKEN_KEY, PersistentDataType.STRING);
    }

    private boolean hasToken(ItemStack it, String token) {
        if (!isTempPizza(it)) return false;
        return token.equals(it.getItemMeta().getPersistentDataContainer().get(PIZZA_TOKEN_KEY, PersistentDataType.STRING));
    }

    public boolean pizzaActive(Player p) {
        return pizza.containsKey(p.getUniqueId());
    }

    /** Swaps the sword in the given slot for a temporary Pizza Sword. */
    public void startPizza(Player p, int slot) {
        PlayerInventory inv = p.getInventory();
        ItemStack original = inv.getItem(slot).clone();
        String token = UUID.randomUUID().toString();
        inv.setItem(slot, pizzaSwordItem(token));
        long ticks = getConfig().getInt("pizza-sword-seconds", 20) * 20L;
        BukkitTask task = Bukkit.getScheduler().runTaskLater(this, () -> revertPizza(p), ticks);
        pizza.put(p.getUniqueId(), new PizzaState(token, original, task));
    }

    /** Gives the original sword back. Safe to call any time. */
    public void revertPizza(Player p) {
        PizzaState st = pizza.remove(p.getUniqueId());
        if (st == null) return;
        st.task.cancel();
        PlayerInventory inv = p.getInventory();
        boolean found = false;
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (hasToken(contents[i], st.token)) {
                inv.setItem(i, st.original.clone());
                found = true;
                break;
            }
        }
        if (!found && hasToken(p.getItemOnCursor(), st.token)) {
            p.setItemOnCursor(st.original.clone());
            found = true;
        }
        if (!found) {
            // pizza went missing somehow: never lose the player's real sword
            for (ItemStack left : inv.addItem(st.original.clone()).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), left);
            }
        }
        if (p.isOnline()) {
            p.sendMessage(ChatColor.DARK_GRAY + "[Nine Vicious] " + ChatColor.GRAY + "Your Pizza Sword went cold. Sword's back to normal.");
            Location l = p.getLocation().add(0, 1.2, 0);
            p.getWorld().spawnParticle(Particle.SMOKE, l, 20, 0.5, 0.5, 0.5, 0.02);
            p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f);
        }
    }

    /** On death, make sure a temporary pizza doesn't drop: swap it back for the original sword. */
    public void handleDeathDrops(Player p, List<ItemStack> drops) {
        PizzaState st = pizza.get(p.getUniqueId());
        if (st == null) return;
        boolean replaced = false;
        ListIterator<ItemStack> it = drops.listIterator();
        while (it.hasNext()) {
            if (hasToken(it.next(), st.token)) {
                it.set(st.original.clone());
                replaced = true;
            }
        }
        if (replaced) {
            st.task.cancel();
            pizza.remove(p.getUniqueId());
        }
    }

    public boolean isItem(ItemStack it, NamespacedKey key) {
        if (it == null || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** The Artist Mic was removed: clean any old ones out of inventories. */
    public void removeLegacyMic(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] c = inv.getContents();
        for (int i = 0; i < c.length; i++) {
            if (isItem(c[i], MIC_KEY)) inv.setItem(i, null);
        }
    }

    private void registerRecipes() {
        // Music Note: expensive on purpose
        NamespacedKey nk = new NamespacedKey(this, "music_note_recipe");
        Bukkit.removeRecipe(nk);
        ShapedRecipe note = new ShapedRecipe(nk, noteItem(1));
        note.shape("DND", "GSG", "DND");
        note.setIngredient('D', Material.DIAMOND_BLOCK);
        note.setIngredient('N', Material.NOTE_BLOCK);
        note.setIngredient('G', Material.GOLD_BLOCK);
        note.setIngredient('S', Material.NETHERITE_INGOT);
        Bukkit.addRecipe(note);

        NamespacedKey sk = new NamespacedKey(this, "artist_shuffler_recipe");
        Bukkit.removeRecipe(sk);
        ShapelessRecipe shuf = new ShapelessRecipe(sk, shufflerItem());
        shuf.addIngredient(Material.NOTE_BLOCK);
        shuf.addIngredient(Material.ENDER_EYE);
        shuf.addIngredient(2, Material.DIAMOND_BLOCK);
        shuf.addIngredient(Material.EMERALD_BLOCK);
        Bukkit.addRecipe(shuf);
    }

    // ----------------------------------------------------------- roll / join

    public Artist roll(Player p, Artist exclude) {
        List<Artist> pool = new ArrayList<>(Arrays.asList(Artist.values()));
        if (exclude != null) pool.remove(exclude);
        Artist a = pool.get(rng.nextInt(pool.size()));
        setArtist(p.getUniqueId(), a);
        cooldowns.remove(p.getUniqueId());
        announce(p, a);
        return a;
    }

    public void announce(Player p, Artist a) {
        p.sendTitle(a.color + "" + ChatColor.BOLD + a.display, ChatColor.GRAY + "You rolled your artist", 10, 60, 20);
        p.sendMessage(a.color + "" + ChatColor.BOLD + "You are " + a.display + "!");
        p.sendMessage(ChatColor.GRAY + "Passive: " + a.color + a.passive);
        for (int i = 0; i < 3; i++) {
            p.sendMessage(ChatColor.GRAY + " " + (i + 1) + ". " + a.color + a.names[i]
                + (i == 0 ? ChatColor.GREEN + " (unlocked)" : ChatColor.RED + " (needs Music Notes)"));
        }
        sfx(p, "ui.roll", "KsKHSsKP");
        Location l = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(a.ambient, l, 60, 0.6, 0.9, 0.6, 0.05);
        p.getWorld().spawnParticle(Particle.NOTE, l, 20, 0.8, 0.9, 0.8, 1);
        p.getWorld().spawnParticle(Particle.DUST, l, 40, 0.7, 0.9, 0.7, 0, new Particle.DustOptions(a.dust, 1.5f));
        if (a == Artist.NINE_VICIOUS) cornball(p);
    }

    /** Being Nine Vicious makes YOU the cornball. Shown every single time you join as him. */
    public void cornball(Player p) {
        p.sendTitle(ChatColor.DARK_RED + "" + ChatColor.BOLD + "CORNBALL", ChatColor.GRAY + "you're a cornball for being Nine Vicious", 5, 60, 10);
        p.sendMessage(ChatColor.RED + "You're a cornball for being Nine Vicious.");
        sfx(p, "ui.cornball", "BBbB");
        if (getConfig().getBoolean("cornball-broadcast", false)) {
            Bukkit.broadcastMessage(ChatColor.RED + p.getName() + " is a cornball for being Nine Vicious.");
        }
    }

    // ----------------------------------------------------------------- cast

    private void sendBarComponent(Player p, Component c) {
        p.sendActionBar(c);
    }

    private void sendBar(Player p, String msg) {
        p.sendActionBar(LegacyComponentSerializer.legacySection().deserialize(msg));
    }

    /** Action bar message; pauses the cooldown HUD for a moment so the message stays readable. */
    /**
     * Plays an ability/UI sound: the custom beat from the resource pack for players who have it,
     * otherwise the note block fallback pattern for the caster.
     */
    public void sfx(Player p, String event, String fallbackPattern) {
        Location l = p.getLocation();
        for (Player o : l.getWorld().getPlayers()) {
            if (o.getLocation().distanceSquared(l) > 32 * 32) continue;
            if (packLoaded(o)) o.playSound(l, "undergroundartists:" + event, SoundCategory.PLAYERS, 1.4f, 1.0f);
        }
        if (!packLoaded(p)) Beats.play(this, p, fallbackPattern);
    }

    public void bar(Player p, String msg) {
        hudPause.put(p.getUniqueId(), System.currentTimeMillis() + 1800);
        sendBar(p, msg);
    }

    public boolean pactActive(Player p) {
        return pactUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public void tryCast(Player p, int slot) {
        UUID id = p.getUniqueId();
        Artist a = getArtist(id);
        if (a == null) {
            p.sendMessage(ChatColor.RED + "You don't have an artist yet.");
            return;
        }
        if (!isUnlocked(id, slot)) {
            int cost = getConfig().getInt("ability" + (slot + 1) + "-cost", slot == 1 ? 1 : 2);
            bar(p, ChatColor.RED + a.names[slot] + " is locked! Right-click " + cost + " Music Note(s) to unlock.");
            return;
        }
        long now = System.currentTimeMillis();
        long[] cd = cooldowns.computeIfAbsent(id, k -> new long[3]);
        if (cd[slot] > now) {
            bar(p, ChatColor.RED + a.names[slot] + " cooldown: " + String.format("%.1f", (cd[slot] - now) / 1000.0) + "s");
            return;
        }
        int bonus = inFlow(p) ? getConfig().getInt("flow-ability-bonus", 2) : 0;
        int lvl = level(id) + bonus;
        if (!abilities.cast(p, a, slot, lvl)) return;
        long cdMs = (long) (cooldownSeconds(a, slot, lvl) * 1000);
        cd[slot] = now + cdMs;
        cooldownTotals.computeIfAbsent(id, k -> new long[3])[slot] = cdMs;
        sfx(p, "ability." + a.key() + "_" + (slot + 1), a.beats[slot]);
        if (packLoaded(p)) {
            // the ability bar pops the cooldown sweep over the icon right away
            p.sendActionBar(graphicHud(p, a));
        } else {
            bar(p, a.color + "" + ChatColor.BOLD + a.names[slot] + ChatColor.GRAY + " [Hype Lv " + lvl + "]"
                + (bonus > 0 ? ChatColor.GOLD + " FLOW +" + bonus : ""));
        }
    }

    // ------------------------------------------------- on-screen ability bar

    private static char hudSpace(int advance) {
        return (char) (0xE200 + advance + 64);
    }

    /**
     * Three big ability icons above the hotbar (Infuse/Glitch SMP style) built from the pack's "hud" font.
     * A used ability gets a dark sweep over its icon that shrinks as the cooldown runs out, with the
     * seconds left written on top. Glyph advances: icon = 17px, digit = 6px (see tools/generate_pack.py).
     */
    private Component graphicHud(Player p, Artist a) {
        UUID id = p.getUniqueId();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (i > 0) sb.append(hudSpace(3));
            if (!isUnlocked(id, i)) {
                sb.append((char) (0xE100 + 24 + i));
                continue;
            }
            sb.append((char) (0xE100 + a.ordinal() * 3 + i));
            long rem = cooldownRemainingMs(id, i);
            if (rem <= 0) continue;
            long[] totals = cooldownTotals.get(id);
            long total = totals == null || totals[i] <= 0 ? rem : totals[i];
            int frame = Math.max(1, Math.min(16, (int) Math.ceil(16.0 * rem / total)));
            String digits = Long.toString(Math.min(999, (long) Math.ceil(rem / 1000.0)));
            int n = digits.length();
            int off = (16 - (6 * n - 1)) / 2;
            sb.append(hudSpace(-17)).append((char) (0xE140 + frame - 1));
            sb.append(hudSpace(off - 17));
            for (char ch : digits.toCharArray()) sb.append((char) (0xE160 + (ch - '0')));
            sb.append(hudSpace(17 - off - 6 * n));
        }
        // optional nudge in pixels (positive = right): the client centers the text by its total width,
        // so padding one side by 2*d moves the icons by d
        int dx = Math.max(-30, Math.min(30, getConfig().getInt("hud.offset-x", 0)));
        if (dx > 0) sb.insert(0, hudSpace(2 * dx));
        else if (dx < 0) sb.append(hudSpace(-2 * dx));
        return Component.text(sb.toString()).font(HUD_FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    public void useNote(Player p, ItemStack stack) {
        UUID id = p.getUniqueId();
        Artist a = getArtist(id);
        if (a == null) return;
        int next = !isUnlocked(id, 1) ? 1 : (!isUnlocked(id, 2) ? 2 : -1);
        if (next == -1) {
            bar(p, ChatColor.YELLOW + "All your abilities are already unlocked.");
            return;
        }
        int cost = getConfig().getInt("ability" + (next + 1) + "-cost", next == 1 ? 1 : 2);
        if (stack.getAmount() < cost) {
            bar(p, ChatColor.RED + "You need " + cost + " Music Notes to unlock " + a.names[next] + ".");
            return;
        }
        stack.setAmount(stack.getAmount() - cost);
        finishUnlock(p, a, next);
    }

    private void finishUnlock(Player p, Artist a, int slot) {
        unlock(p.getUniqueId(), slot);
        p.sendMessage(a.color + "" + ChatColor.BOLD + "Unlocked " + a.names[slot] + "! " + ChatColor.GRAY + a.descs[slot]);
        sfx(p, "ui.unlock", "PLPLpl..");
        Location l = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.NOTE, l, 30, 0.8, 0.9, 0.8, 1);
        p.getWorld().spawnParticle(a.ambient, l, 40, 0.6, 0.9, 0.6, 0.05);
    }

    public int unlockCost(int slot) {
        return getConfig().getInt("ability" + (slot + 1) + "-cost", slot == 1 ? 1 : 2);
    }

    public int countItems(Player p, NamespacedKey key) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (isItem(it, key)) n += it.getAmount();
        }
        return n;
    }

    public ItemStack findItem(Player p, NamespacedKey key) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (isItem(it, key)) return it;
        }
        return null;
    }

    private void removeItems(Player p, NamespacedKey key, int amount) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (amount <= 0) return;
            if (!isItem(it, key)) continue;
            int take = Math.min(amount, it.getAmount());
            it.setAmount(it.getAmount() - take);
            amount -= take;
        }
    }

    /** Menu click: spends Music Notes from the inventory to unlock ability slot 1 or 2. */
    public boolean unlockSlot(Player p, int slot) {
        UUID id = p.getUniqueId();
        Artist a = getArtist(id);
        if (a == null || slot < 1 || isUnlocked(id, slot)) return false;
        if (slot == 2 && !isUnlocked(id, 1)) {
            bar(p, ChatColor.RED + "Unlock " + a.names[1] + " first.");
            return false;
        }
        int cost = unlockCost(slot);
        int have = countItems(p, NOTE_KEY);
        if (have < cost) {
            bar(p, ChatColor.RED + "You need " + cost + " Music Notes (you have " + have + ").");
            return false;
        }
        removeItems(p, NOTE_KEY, cost);
        finishUnlock(p, a, slot);
        return true;
    }

    // ------------------------------------------------------ resource pack

    public boolean packEnabled() {
        return getConfig().getBoolean("resource-pack.enabled", true);
    }

    /** True when this player should see the custom textures (GUI backgrounds + custom icons). */
    public boolean packLoaded(Player p) {
        return packEnabled() && (getConfig().getBoolean("resource-pack.assume-loaded", false) || packLoaded.contains(p.getUniqueId()));
    }

    public void packStatus(Player p, String status) {
        if (status.equals("SUCCESSFULLY_LOADED")) packLoaded.add(p.getUniqueId());
        else if (status.equals("DECLINED") || status.startsWith("FAILED") || status.equals("INVALID_URL") || status.equals("DISCARDED"))
            packLoaded.remove(p.getUniqueId());
    }

    public void forgetPlayer(Player p) {
        packLoaded.remove(p.getUniqueId());
        hudPause.remove(p.getUniqueId());
    }

    public void sendPack(Player p) {
        String url = getConfig().getString("resource-pack.url", "");
        if (!packEnabled() || url == null || url.isBlank()) return;
        byte[] hash = null;
        String hex = getConfig().getString("resource-pack.sha1", "").trim();
        if (hex.length() == 40) {
            try {
                hash = new byte[20];
                for (int i = 0; i < 20; i++) hash[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            } catch (NumberFormatException e) {
                hash = null;
            }
        }
        boolean required = getConfig().getBoolean("resource-pack.required", true);
        p.setResourcePack(PACK_ID, url, hash,
            Component.text("Underground Artists: custom menus, ability icons and items"), required);
    }

    // ---------------------------------------------------------- cooldown HUD

    public int comboOf(Player p) {
        Long last = comboLast.get(p.getUniqueId());
        if (last == null || System.currentTimeMillis() - last > 2500) return 0;
        return comboCount.getOrDefault(p.getUniqueId(), 0);
    }

    public int flowSecondsLeft(Player p) {
        long left = flowUntil.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis();
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }

    private void hudTick() {
        if (!getConfig().getBoolean("hud.enabled", true)) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (hudPause.getOrDefault(p.getUniqueId(), 0L) > now) continue;
            UUID id = p.getUniqueId();
            Artist a = getArtist(id);
            if (a == null) continue;
            if (packLoaded(p)) {
                sendBarComponent(p, graphicHud(p, a));
                continue;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 3; i++) {
                if (i > 0) sb.append(ChatColor.DARK_GRAY).append("  |  ");
                String tag = ChatColor.GRAY + "[" + (i + 1) + "] ";
                if (!isUnlocked(id, i)) {
                    sb.append(tag).append(ChatColor.DARK_GRAY).append("LOCKED");
                } else {
                    long rem = cooldownRemainingMs(id, i);
                    if (rem > 0) sb.append(tag).append(ChatColor.GRAY).append(a.names[i]).append(' ')
                        .append(ChatColor.RED).append(String.format("%.0fs", Math.ceil(rem / 1000.0)));
                    else sb.append(tag).append(a.color).append(a.names[i]).append(' ').append(ChatColor.GREEN).append("READY");
                }
            }
            int flow = flowSecondsLeft(p);
            if (flow > 0) sb.append("   ").append(ChatColor.GOLD).append(ChatColor.BOLD).append("FLOW ").append(flow).append("s");
            else if (comboOf(p) > 0) sb.append("   ").append(ChatColor.YELLOW).append("Combo ").append(comboOf(p)).append("/5");
            sendBar(p, sb.toString());
        }
    }

    public void useShuffler(Player p, ItemStack stack) {
        UUID id = p.getUniqueId();
        Artist old = getArtist(id);
        stack.setAmount(stack.getAmount() - 1);
        if (getConfig().getBoolean("reroll-resets-unlocks", true)) resetUnlocks(id);
        roll(p, old);
    }

    public void heal(LivingEntity t, double amt) {
        @SuppressWarnings("deprecation")
        double max = t.getMaxHealth();
        t.setHealth(Math.min(max, t.getHealth() + amt));
    }

    // -------------------------------------------------------- passive tick

    private void pe(Player p, PotionEffectType t, int amp) {
        PotionEffect cur = p.getPotionEffect(t);
        if (cur != null && (cur.getAmplifier() > amp || (cur.getAmplifier() == amp && cur.getDuration() > 60))) return;
        p.addPotionEffect(new PotionEffect(t, 60, amp, true, false, false));
    }

    private boolean isNight(Player p) {
        World w = p.getWorld();
        long t = w.getTime();
        return w.getEnvironment() == World.Environment.NORMAL && t >= 13000 && t < 23000;
    }

    private void setReach(Player p, double v) {
        AttributeInstance inst = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (inst != null && inst.getBaseValue() != v) inst.setBaseValue(v);
    }

    private void setBonusHearts(Player p, double amt) {
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        if (inst == null) return;
        AttributeModifier existing = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(heartsKey)) existing = m;
        }
        if (existing != null && existing.getAmount() == amt) return;
        if (existing == null && amt <= 0) return;
        if (existing != null) inst.removeModifier(existing);
        if (amt > 0) {
            inst.addModifier(new AttributeModifier(heartsKey, amt, AttributeModifier.Operation.ADD_NUMBER));
            if (existing == null) p.setHealth(Math.min(inst.getValue(), p.getHealth() + amt));
        }
        if (p.getHealth() > inst.getValue()) p.setHealth(inst.getValue());
    }

    @SuppressWarnings("deprecation")
    private void passives(Player p, Artist a) {
        setBonusHearts(p, a == Artist.PRETTI_FUN ? 4.0 : (a == Artist.XAVIERSOBASED ? 2.0 : 0.0));
        setReach(p, (a == Artist.BLEOOD && isNight(p)) ? 3.2 : 3.0);
        switch (a) {
            case CHE -> pe(p, PotionEffectType.SPEED, 0);
            case NINE_VICIOUS -> {
                if (p.getHealth() < p.getMaxHealth() * 0.4) {
                    pe(p, PotionEffectType.STRENGTH, 0);
                    pe(p, PotionEffectType.RESISTANCE, 0);
                }
            }
            case NETTSPEND -> pe(p, PotionEffectType.WEAVING, 0);
            case OSAMASON -> pe(p, PotionEffectType.FIRE_RESISTANCE, 0);
            case XAVIERSOBASED -> pe(p, PotionEffectType.HASTE, 0);
            case GLOKK40 -> pe(p, PotionEffectType.SATURATION, 0);
            default -> { }
        }
    }

    // ------------------------------------------------------------ flow state

    public void abilityDamage(Player p, LivingEntity t, double dmg) {
        inAbility = true;
        try {
            t.damage(dmg, p);
        } finally {
            inAbility = false;
        }
    }

    /** Sobased Aura: while active, a chance for hits on this player to do nothing. */
    public void startPhase(Player p, double seconds) {
        phaseUntil.put(p.getUniqueId(), System.currentTimeMillis() + (long) (seconds * 1000));
    }

    public boolean phaseActive(Player p) {
        return phaseUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public boolean inFlow(Player p) {
        return flowUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public void resetCombo(Player p) {
        comboCount.remove(p.getUniqueId());
        comboLast.remove(p.getUniqueId());
    }

    /** Called for every direct melee hit (ability damage does not count). */
    public void meleeHit(Player p, LivingEntity target) {
        if (target instanceof ArmorStand || inAbility) return;
        UUID id = p.getUniqueId();
        Artist a = getArtist(id);
        if (a == null || inFlow(p)) return;
        long now = System.currentTimeMillis();
        Long last = comboLast.get(id);
        int c = (last != null && now - last <= 2500) ? comboCount.getOrDefault(id, 0) : 0;
        c++;
        comboLast.put(id, now);
        if (c >= 5) {
            resetCombo(p);
            startFlow(p, a);
        } else {
            comboCount.put(id, c);
            bar(p, a.color + "Combo " + c + "/5");
        }
    }

    private void startFlow(Player p, Artist a) {
        flowUntil.put(p.getUniqueId(), System.currentTimeMillis() + 15000L);
        p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 15 * 20, 1, false, true, true));
        p.sendTitle("", a.color + "" + ChatColor.BOLD + "FLOW STATE", 5, 30, 10);
        p.sendMessage(a.color + "Flow State: " + ChatColor.GRAY + "Strength II and all your abilities are +"
            + getConfig().getInt("flow-ability-bonus", 2) + " levels stronger with shorter cooldowns for 15s.");
        sfx(p, "ui.flow", "PlPlLIiL");
        Location l = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.NOTE, l, 30, 0.8, 0.9, 0.8, 1);
        p.getWorld().spawnParticle(a.ambient, l, 50, 0.6, 0.9, 0.6, 0.05);
        p.getWorld().spawnParticle(Particle.DUST, l, 50, 0.7, 0.9, 0.7, 0, new Particle.DustOptions(a.dust, 1.6f));
    }

    private void ambient(Player p, Artist a) {
        Location l = p.getLocation().add(0, 1, 0);
        World w = p.getWorld();
        w.spawnParticle(a.ambient, l, 3, 0.5, 0.7, 0.5, 0.01);
        w.spawnParticle(Particle.DUST, l, 4, 0.5, 0.7, 0.5, 0, new Particle.DustOptions(a.dust, 1.0f));
        if (rng.nextBoolean()) w.spawnParticle(Particle.NOTE, l.clone().add(0, 0.8, 0), 1, 0.4, 0.2, 0.4, 1);
    }
}
