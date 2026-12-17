package com.undergroundartists;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Commands implements CommandExecutor, TabCompleter {
    private final UndergroundArtists pl;

    public Commands(UndergroundArtists pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase()) {
            case "ability" -> ability(s, args);
            case "trust" -> trust(s, args);
            case "untrust" -> untrust(s, args);
            default -> artist(s, args);
        }
        return true;
    }

    private void ability(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) return;
        if (args.length < 1 || !args[0].matches("[1-3]")) {
            p.sendMessage(ChatColor.RED + "Usage: /ability <1|2|3>");
            return;
        }
        pl.tryCast(p, Integer.parseInt(args[0]) - 1);
    }

    private void trust(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) return;
        if (args.length == 0) {
            p.sendMessage(ChatColor.YELLOW + "Usage: /trust <player> | /trust remove <player> | /trust list");
            return;
        }
        if (args[0].equalsIgnoreCase("list")) {
            List<String> names = new ArrayList<>();
            for (String id : pl.trustedList(p.getUniqueId())) {
                OfflinePlayer o = Bukkit.getOfflinePlayer(UUID.fromString(id));
                names.add(o.getName() == null ? id : o.getName());
            }
            p.sendMessage(ChatColor.AQUA + "Trusted: " + ChatColor.WHITE + (names.isEmpty() ? "nobody" : String.join(", ", names)));
            return;
        }
        if (args[0].equalsIgnoreCase("remove") && args.length >= 2) {
            untrust(s, new String[]{args[1]});
            return;
        }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) {
            p.sendMessage(ChatColor.RED + "That player must be online.");
            return;
        }
        if (t.equals(p)) {
            p.sendMessage(ChatColor.RED + "You already trust yourself.");
            return;
        }
        pl.addTrust(p.getUniqueId(), t.getUniqueId());
        p.sendMessage(ChatColor.GREEN + "You now trust " + t.getName() + ". Your abilities won't hurt them and they can't be hit by you.");
        t.sendMessage(ChatColor.GREEN + p.getName() + " trusts you. Their abilities and attacks won't hurt you.");
    }

    private void untrust(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) return;
        if (args.length < 1) {
            p.sendMessage(ChatColor.YELLOW + "Usage: /untrust <player>");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer o = Bukkit.getOfflinePlayer(args[0]);
        if (!pl.trusts(p.getUniqueId(), o.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You don't trust " + args[0] + ".");
            return;
        }
        pl.removeTrust(p.getUniqueId(), o.getUniqueId());
        p.sendMessage(ChatColor.YELLOW + "You no longer trust " + args[0] + ".");
    }

    private void artist(CommandSender s, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
            if (s instanceof Player p) pl.gui().openMain(p);
            return;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            s.sendMessage(ChatColor.GOLD + "Artists:");
            for (Artist a : Artist.values()) s.sendMessage(a.color + " - " + a.display + ChatColor.GRAY + " : " + a.passive);
            return;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("give"))) {
            if (!s.hasPermission("undergroundartists.admin")) {
                s.sendMessage(ChatColor.RED + "No permission.");
                return;
            }
            admin(s, args);
            return;
        }
        if (!(s instanceof Player p)) return;
        Artist a = pl.getArtist(p.getUniqueId());
        if (a == null) {
            p.sendMessage(ChatColor.RED + "No artist yet. Rejoin the server.");
            return;
        }
        int lvl = pl.level(p.getUniqueId());
        p.sendMessage(a.color + "" + ChatColor.BOLD + a.display + ChatColor.GRAY + "  Hype Lv " + lvl
            + "  (" + pl.getKills(p.getUniqueId()) + " kills)");
        p.sendMessage(ChatColor.GRAY + "Passive: " + a.color + a.passive);
        for (int i = 0; i < 3; i++) {
            boolean un = pl.isUnlocked(p.getUniqueId(), i);
            p.sendMessage((un ? ChatColor.GREEN : ChatColor.RED) + " " + (i + 1) + ". " + a.names[i]
                + ChatColor.GRAY + " - " + a.descs[i]
                + ChatColor.DARK_GRAY + " (cd " + String.format("%.1f", pl.cooldownSeconds(a, i, lvl)) + "s)"
                + (un ? "" : ChatColor.RED + " [LOCKED]"));
        }
    }

    private void admin(CommandSender s, String[] args) {
        if (args[0].equalsIgnoreCase("set")) {
            if (args.length < 3) {
                s.sendMessage(ChatColor.YELLOW + "Usage: /artist set <player> <artist>");
                return;
            }
            Player t = Bukkit.getPlayerExact(args[1]);
            Artist a = Artist.fromString(args[2]);
            if (t == null || a == null) {
                s.sendMessage(ChatColor.RED + "Unknown player or artist.");
                return;
            }
            pl.setArtist(t.getUniqueId(), a);
            pl.announce(t, a);
            return;
        }
        // give
        if (args.length < 2) {
            s.sendMessage(ChatColor.YELLOW + "Usage: /artist give <note|shuffler|mic> [player] [amount]");
            return;
        }
        Player t = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : (s instanceof Player pp ? pp : null);
        if (t == null) {
            s.sendMessage(ChatColor.RED + "Player not found.");
            return;
        }
        int amt = 1;
        if (args.length >= 4) {
            try {
                amt = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {
            }
        }
        switch (args[1].toLowerCase()) {
            case "note" -> t.getInventory().addItem(pl.noteItem(amt));
            case "shuffler" -> t.getInventory().addItem(pl.shufflerItem());
            case "mic" -> t.getInventory().addItem(pl.micItem());
            case "pizza" -> t.getInventory().addItem(pl.pizzaSwordItem());
            default -> {
                s.sendMessage(ChatColor.RED + "Choose note, shuffler, mic or pizza.");
                return;
            }
        }
        s.sendMessage(ChatColor.GREEN + "Gave " + args[1] + " to " + t.getName() + ".");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName().toLowerCase();
        if (name.equals("trust") || name.equals("untrust")) {
            if (args.length == 1) {
                if (name.equals("trust")) {
                    out.add("list");
                    out.add("remove");
                }
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            }
        } else if (name.equals("ability")) {
            if (args.length == 1) out.addAll(List.of("1", "2", "3"));
        } else if (args.length == 1) {
            out.addAll(List.of("menu", "info", "list", "set", "give"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            for (Artist a : Artist.values()) out.add(a.name().toLowerCase());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            out.addAll(List.of("note", "shuffler", "mic", "pizza"));
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}
