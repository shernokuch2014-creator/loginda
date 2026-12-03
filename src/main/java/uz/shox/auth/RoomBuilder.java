package uz.shox.auth;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

/** "Kosmik stansiya" - qora / binafsha / oq rangdagi dumaloq platforma. */
public final class RoomBuilder {

    private RoomBuilder() {}

    public static Location build(Location c) {
        World w = c.getWorld();
        int cx = c.getBlockX(), cy = c.getBlockY() - 1, cz = c.getBlockZ();
        int R = 8;

        // Platforma + tepasini tozalash
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > R + 0.5) continue;

                Material floor;
                if (d <= 1.5) floor = Material.OBSIDIAN;
                else if (d > R - 1) floor = Material.BLACK_CONCRETE;
                else if (d > R - 2.5) floor = Material.PURPLE_CONCRETE;
                else floor = (((dx + dz) & 1) == 0) ? Material.POLISHED_DEEPSLATE : Material.SMOOTH_QUARTZ;

                w.getBlockAt(cx + dx, cy, cz + dz).setType(floor, false);
                w.getBlockAt(cx + dx, cy - 1, cz + dz).setType(Material.DEEPSLATE_TILES, false);
                for (int y = 1; y <= 8; y++) w.getBlockAt(cx + dx, cy + y, cz + dz).setType(Material.AIR, false);
            }
        }

        // Markaz: nur beruvchi mayoq
        w.getBlockAt(cx, cy + 1, cz).setType(Material.BEACON, false);

        // 8 ta ustun: ametist poydevor + binafsha shisha + dengiz fonari
        for (int k = 0; k < 8; k++) {
            double ang = Math.toRadians(k * 45);
            int px = (int) Math.round(cx + (R - 0.5) * Math.cos(ang));
            int pz = (int) Math.round(cz + (R - 0.5) * Math.sin(ang));
            w.getBlockAt(px, cy + 1, pz).setType(Material.AMETHYST_BLOCK, false);
            for (int y = 2; y <= 5; y++) w.getBlockAt(px, cy + y, pz).setType(Material.PURPLE_STAINED_GLASS, false);
            w.getBlockAt(px, cy + 6, pz).setType(Material.SEA_LANTERN, false);
        }

        // Hologram matn
        Location holo = new Location(w, cx + 0.5, cy + 4.5, cz + 0.5);
        w.spawn(holo, TextDisplay.class, t -> {
            t.setText("§d§lSHOX\n§7Hisobingizga kiring");
            t.setBillboard(Display.Billboard.CENTER);
            t.setSeeThrough(false);
        });

        // O'yinchi turadigan joy: markazga qarab (shimol = yaw 180)
        return new Location(w, cx + 0.5, cy + 1, cz + 5.5, 180f, 0f);
    }
}
