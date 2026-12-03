package uz.shox.auth;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ShoxAuth extends JavaPlugin implements CommandExecutor {

    private final Set<String> authed = ConcurrentHashMap.newKeySet();
    private final Map<String, BukkitTask> tasks = new HashMap<>();
    private final Map<String, BossBar> bars = new HashMap<>();
    private final Map<String, Integer> fails = new HashMap<>();
    private File dataFile;
    private YamlConfiguration data;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "players.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        Bukkit.getPluginManager().registerEvents(new AuthListener(this), this);
        for (String c : new String[]{"login", "register", "shoxauth"}) {
            getCommand(c).setExecutor(this);
        }
        for (Player p : Bukkit.getOnlinePlayers()) startAuth(p);
    }

    @Override
    public void onDisable() {
        for (BossBar b : bars.values()) b.removeAll();
    }

    // ---------- yordamchilar ----------
    public String key(Player p) { return p.getName().toLowerCase(); }
    public boolean isAuthed(Player p) { return authed.contains(key(p)); }
    private boolean isRegistered(String k) { return data.contains("players." + k + ".hash"); }

    public String c(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    public String raw(String key) { return getConfig().getString("messages." + key, key); }
    public String msg(String key) { return c(raw("prefix") + raw(key)); }

    private void saveData() {
        try { data.save(dataFile); } catch (IOException e) { getLogger().warning("players.yml saqlanmadi: " + e); }
    }

    private String hash(String pw, byte[] salt) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] h = f.generateSecret(new PBEKeySpec(pw.toCharArray(), salt, 50000, 256)).getEncoded();
        return Base64.getEncoder().encodeToString(h);
    }

    // ---------- joylashuvlar ----------
    public Location loc(String path) {
        String w = getConfig().getString(path + ".world");
        if (w == null || Bukkit.getWorld(w) == null) return null;
        return new Location(Bukkit.getWorld(w),
                getConfig().getDouble(path + ".x"), getConfig().getDouble(path + ".y"), getConfig().getDouble(path + ".z"),
                (float) getConfig().getDouble(path + ".yaw"), (float) getConfig().getDouble(path + ".pitch"));
    }

    public void setLoc(String path, Location l) {
        getConfig().set(path + ".world", l.getWorld().getName());
        getConfig().set(path + ".x", l.getX());
        getConfig().set(path + ".y", l.getY());
        getConfig().set(path + ".z", l.getZ());
        getConfig().set(path + ".yaw", l.getYaw());
        getConfig().set(path + ".pitch", l.getPitch());
        saveConfig();
    }

    // ---------- auth oqimi ----------
    public void startAuth(Player p) {
        String k = key(p);
        cleanup(k);
        authed.remove(k);
        fails.remove(k);

        Location room = loc("room");
        if (room != null) p.teleport(room);

        boolean reg = isRegistered(k);
        p.sendMessage(msg(reg ? "login-prompt" : "register-prompt"));
        int total = getConfig().getInt("timeout", 60);
        p.sendTitle(c(raw(reg ? "title-login" : "title-register")), c(raw(reg ? "subtitle-login" : "subtitle-register")),
                5, total * 20, 10);

        BossBar bar = Bukkit.createBossBar("", BarColor.PURPLE, BarStyle.SOLID);
        bar.addPlayer(p);
        bars.put(k, bar);
        int[] left = {total};
        updateBar(bar, isRegistered(k), left[0], total);

        tasks.put(k, Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!p.isOnline()) { cleanup(k); return; }
            left[0]--;
            if (left[0] <= 0) {
                cleanup(k);
                p.kickPlayer(c(raw("kick-timeout")));
                return;
            }
            updateBar(bar, isRegistered(k), left[0], total);
        }, 20L, 20L));
    }

    private void updateBar(BossBar bar, boolean reg, int left, int total) {
        bar.setTitle(c(raw("bossbar").replace("%action", reg ? "/login" : "/register").replace("%s", String.valueOf(left))));
        bar.setProgress(Math.max(0, Math.min(1, left / (double) total)));
    }

    public void cleanup(String k) {
        BukkitTask t = tasks.remove(k);
        if (t != null) t.cancel();
        BossBar b = bars.remove(k);
        if (b != null) b.removeAll();
    }

    public void logout(Player p) {
        String k = key(p);
        cleanup(k);
        authed.remove(k);
        fails.remove(k);
    }

    private void finish(Player p, boolean registered) {
        String k = key(p);
        cleanup(k);
        authed.add(k);
        fails.remove(k);
        p.resetTitle();
        p.sendMessage(msg(registered ? "register-ok" : "login-ok"));
        Bukkit.getScheduler().runTaskLater(this, () -> sendToSpawn(p), getConfig().getLong("spawn.delay-ticks", 5));
    }

    private void sendToSpawn(Player p) {
        if (!p.isOnline()) return;
        String cmd = getConfig().getString("spawn.command", "spawn");
        boolean ok = false;
        if (cmd != null && !cmd.isBlank()) {
            if (getConfig().getString("spawn.run-as", "player").equalsIgnoreCase("console")) {
                ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            } else {
                ok = p.performCommand(cmd);
            }
        }
        if (!ok) {
            Location s = loc("spawn");
            if (s == null) s = Bukkit.getWorlds().get(0).getSpawnLocation();
            p.teleport(s);
        }
    }

    // ---------- buyruqlar ----------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        if (n.equals("shoxauth")) return admin(sender, a);
        if (!(sender instanceof Player p)) { sender.sendMessage("Faqat o'yinchilar uchun."); return true; }

        String k = key(p);
        if (authed.contains(k)) { p.sendMessage(msg("already-authed")); return true; }
        boolean reg = isRegistered(k);

        if (n.equals("register")) {
            if (reg) { p.sendMessage(msg("already-registered")); return true; }
            if (a.length != 2) { p.sendMessage(msg("usage-register")); return true; }
            if (!a[0].equals(a[1])) { p.sendMessage(msg("mismatch")); return true; }
            int min = getConfig().getInt("min-password-length", 6);
            if (a[0].length() < min) { p.sendMessage(msg("password-short").replace("%min%", String.valueOf(min))); return true; }
            String pw = a[0];
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                try {
                    byte[] salt = new byte[16];
                    new SecureRandom().nextBytes(salt);
                    String h = hash(pw, salt);
                    String s = Base64.getEncoder().encodeToString(salt);
                    Bukkit.getScheduler().runTask(this, () -> {
                        if (!p.isOnline() || isRegistered(k)) return;
                        data.set("players." + k + ".salt", s);
                        data.set("players." + k + ".hash", h);
                        saveData();
                        finish(p, true);
                    });
                } catch (Exception e) {
                    p.sendMessage(msg("error"));
                }
            });
            return true;
        }

        // login
        if (!reg) { p.sendMessage(msg("not-registered")); return true; }
        if (a.length != 1) { p.sendMessage(msg("usage-login")); return true; }
        String pw = a[0];
        String saltB64 = data.getString("players." + k + ".salt");
        String hashB64 = data.getString("players." + k + ".hash");
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                String h = hash(pw, Base64.getDecoder().decode(saltB64));
                boolean ok = MessageDigest.isEqual(h.getBytes(), hashB64.getBytes());
                Bukkit.getScheduler().runTask(this, () -> {
                    if (!p.isOnline()) return;
                    if (ok) { finish(p, false); return; }
                    int max = getConfig().getInt("max-login-attempts", 3);
                    int f = fails.merge(k, 1, Integer::sum);
                    if (f >= max) {
                        cleanup(k);
                        p.kickPlayer(c(raw("kick-wrong")));
                    } else {
                        p.sendMessage(msg("wrong-password").replace("%left%", String.valueOf(max - f)));
                    }
                });
            } catch (Exception e) {
                p.sendMessage(msg("error"));
            }
        });
        return true;
    }

    private boolean admin(CommandSender s, String[] a) {
        if (!s.hasPermission("shoxauth.admin")) { s.sendMessage(ChatColor.RED + "Ruxsat yo'q."); return true; }
        if (a.length == 0) {
            s.sendMessage(ChatColor.LIGHT_PURPLE + "/shoxauth <reload|setroom|setspawn|buildroom|unregister <nik>>");
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "reload" -> {
                reloadConfig();
                data = YamlConfiguration.loadConfiguration(dataFile);
                s.sendMessage(ChatColor.GREEN + "Qayta yuklandi.");
            }
            case "setroom" -> {
                if (!(s instanceof Player p)) return true;
                setLoc("room", p.getLocation());
                s.sendMessage(ChatColor.GREEN + "Kutish xonasi joyi saqlandi.");
            }
            case "setspawn" -> {
                if (!(s instanceof Player p)) return true;
                setLoc("spawn", p.getLocation());
                s.sendMessage(ChatColor.GREEN + "Zaxira spawn joyi saqlandi.");
            }
            case "buildroom" -> {
                if (!(s instanceof Player p)) return true;
                Location spawn = RoomBuilder.build(p.getLocation());
                setLoc("room", spawn);
                s.sendMessage(ChatColor.GREEN + "Kosmik stansiya qurildi va kutish xonasi qilib belgilandi!");
            }
            case "unregister" -> {
                if (a.length < 2) { s.sendMessage(ChatColor.RED + "/shoxauth unregister <nik>"); return true; }
                data.set("players." + a[1].toLowerCase(), null);
                saveData();
                s.sendMessage(ChatColor.GREEN + a[1] + " o'chirildi.");
            }
            default -> s.sendMessage(ChatColor.RED + "Noma'lum buyruq.");
        }
        return true;
    }
}
