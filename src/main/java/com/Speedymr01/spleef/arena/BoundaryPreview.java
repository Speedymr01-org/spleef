package com.Speedymr01.spleef.arena;

import com.Speedymr01.spleef.SpleefPlugin;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Draws the bounds of an arena with particles while the arena is being created, so the admin can
 * see the region they are selecting.
 *
 * <p>Two kinds of preview exist:
 * <ul>
 *   <li>a <b>live selection</b> - after {@code /spleef arena pos1} the box follows the player
 *       until {@code /spleef arena pos2} is set;</li>
 *   <li>a <b>finished box</b> - shown for a few seconds after {@code pos2}, and on demand with
 *       {@code /spleef arena outline}.</li>
 * </ul>
 *
 * <p>All previews are drawn from one repeating task that stops as soon as the last preview is
 * gone, so an idle server never pays for this feature.
 */
public class BoundaryPreview implements Listener {

    /** How often the outlines are redrawn, in ticks (10 = every half second). */
    static final long REFRESH_TICKS = 10L;

    private static final int DEFAULT_SECONDS = 10;
    private static final int MIN_SECONDS = 1;
    private static final int MAX_SECONDS = 300;

    private static final String PATH_ENABLED = "arena-preview.enabled";
    private static final String PATH_SECONDS = "arena-preview.show-seconds";
    private static final String PATH_PARTICLE = "arena-preview.particle";
    private static final String PATH_SPACING = "arena-preview.spacing";

    private final SpleefPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private int taskId = -1;
    private boolean enabled = true;
    private int showSeconds = DEFAULT_SECONDS;
    private double spacing = ArenaOutline.DEFAULT_SPACING;
    private Particle particle = Particle.END_ROD;

    public BoundaryPreview(SpleefPlugin plugin) {
        this.plugin = plugin;
    }

    /** What one player currently sees. */
    private static final class Session {
        private final String arenaName;
        /** First corner of a live selection; {@code null} for a finished box. */
        private final Location corner;
        /** World the box is drawn in. */
        private final World world;
        private final double minX, minY, minZ, maxX, maxY, maxZ;
        /** When the preview disappears (epoch millis); {@code 0} for a live selection. */
        private final long expiresAt;

        private Session(String arenaName, Location corner, World world,
                        double minX, double minY, double minZ,
                        double maxX, double maxY, double maxZ, long expiresAt) {
            this.arenaName = arenaName;
            this.corner = corner;
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.expiresAt = expiresAt;
        }

        static Session live(String arenaName, Location corner) {
            return new Session(arenaName, corner.clone(), corner.getWorld(),
                    0, 0, 0, 0, 0, 0, 0L);
        }

        static Session fixed(String arenaName, Arena arena, long expiresAt) {
            return new Session(arenaName, null, arena.getWorld(),
                    arena.getMinX(), arena.getMinY(), arena.getMinZ(),
                    arena.getMaxX(), arena.getMaxY(), arena.getMaxZ(), expiresAt);
        }

        boolean isLive() {
            return corner != null;
        }
    }

    // ------------------------------------------------------------------ settings

    /** Re-reads the {@code arena-preview} section of {@code config.yml}. */
    public void reloadSettings() {
        enabled = plugin.getConfig().getBoolean(PATH_ENABLED, true);
        showSeconds = clampSeconds(plugin.getConfig().getInt(PATH_SECONDS, DEFAULT_SECONDS));
        spacing = ArenaOutline.clampSpacing(
                plugin.getConfig().getDouble(PATH_SPACING, ArenaOutline.DEFAULT_SPACING));
        particle = resolveParticle(plugin.getConfig().getString(PATH_PARTICLE, "END_ROD"));
        if (!enabled) {
            stopAll();
        }
    }

    /** Keeps a configured duration inside the supported range. */
    public static int clampSeconds(int seconds) {
        return Math.min(MAX_SECONDS, Math.max(MIN_SECONDS, seconds));
    }

    /**
     * Turns a particle name from the config into a particle that can be drawn as a single dot.
     * Unknown names and particles that need extra data (dust colour, block or item stack) fall
     * back to {@link Particle#END_ROD}, so a bad config entry never breaks the preview.
     */
    static Particle resolveParticle(String name) {
        if (name == null || name.isBlank()) {
            return Particle.END_ROD;
        }
        Particle parsed;
        try {
            parsed = Particle.valueOf(name.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));
        } catch (IllegalArgumentException ex) {
            return Particle.END_ROD;
        }
        return parsed.getDataType() == Void.class ? parsed : Particle.END_ROD;
    }

    /** The particle the outline is drawn with. */
    public Particle getParticle() {
        return particle;
    }

    /** How long a finished box stays visible, in seconds. */
    public int getShowSeconds() {
        return showSeconds;
    }

    /** Whether the preview is switched on in the config. */
    public boolean isEnabled() {
        return enabled;
    }

    // ------------------------------------------------------------------ previews

    /**
     * Starts the live selection box that follows the player until the second corner is set.
     */
    public void startSelection(Player player, String arenaName, Location corner) {
        if (!enabled || player == null || corner == null || corner.getWorld() == null) {
            return;
        }
        sessions.put(player.getUniqueId(), Session.live(arenaName, corner));
        ensureTask();
    }

    /** Shows the finished bounds of an arena for the given number of seconds. */
    public void showArena(Player player, Arena arena, int seconds) {
        if (!enabled || player == null || arena == null) {
            return;
        }
        long expiresAt = System.currentTimeMillis() + clampSeconds(seconds) * 1000L;
        sessions.put(player.getUniqueId(), Session.fixed(arena.getName(), arena, expiresAt));
        ensureTask();
    }

    /**
     * Shows the bounds of an arena, or hides them when they are already visible for that player.
     *
     * @return {@code true} when the outline is now visible, {@code false} when it was hidden or
     *         could not be shown
     */
    public boolean toggleOutline(Player player, Arena arena, int seconds) {
        if (player == null || arena == null) {
            return false;
        }
        Session current = sessions.get(player.getUniqueId());
        if (current != null && !current.isLive() && arena.getName().equals(current.arenaName)) {
            stop(player.getUniqueId());
            return false;
        }
        if (!enabled) {
            return false;
        }
        showArena(player, arena, seconds);
        return true;
    }

    /** Whether that player currently sees an outline. */
    public boolean isShowing(UUID playerId) {
        return sessions.containsKey(playerId);
    }

    /** Stops the preview of one player. */
    public void stop(UUID playerId) {
        if (playerId == null) {
            return;
        }
        if (sessions.remove(playerId) != null) {
            cancelTaskIfIdle();
        }
    }

    /** Stops every preview that shows this arena, e.g. after the arena was removed. */
    public void stopArena(String arenaName) {
        if (arenaName == null) {
            return;
        }
        if (sessions.values().removeIf(session -> arenaName.equals(session.arenaName))) {
            cancelTaskIfIdle();
        }
    }

    /** Stops every preview and the drawing task. */
    public void stopAll() {
        sessions.clear();
        cancelTaskIfIdle();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        stop(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ drawing

    private void ensureTask() {
        if (taskId != -1 || sessions.isEmpty()) {
            return;
        }
        taskId = plugin.getServer().getScheduler()
                .scheduleSyncRepeatingTask(plugin, this::tick, REFRESH_TICKS, REFRESH_TICKS);
    }

    private void cancelTaskIfIdle() {
        if (taskId == -1 || !sessions.isEmpty()) {
            return;
        }
        plugin.getServer().getScheduler().cancelTask(taskId);
        taskId = -1;
    }

    /** Redraws every preview and drops the ones that expired or belong to a gone player. */
    private void tick() {
        if (!enabled) {
            stopAll();
            return;
        }

        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Session>> iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Session> entry = iterator.next();
            Session session = entry.getValue();
            if (session.expiresAt > 0 && now >= session.expiresAt) {
                iterator.remove();
                continue;
            }
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                iterator.remove();
                continue;
            }
            draw(player, session);
        }

        cancelTaskIfIdle();
    }

    private void draw(Player player, Session session) {
        World playerWorld = player.getWorld();
        if (playerWorld == null || !playerWorld.equals(session.world)) {
            // Particles are spawned in the player's own world, so a box in another world is
            // skipped instead of being drawn in the wrong place.
            return;
        }

        double minX, minY, minZ, maxX, maxY, maxZ;
        if (session.isLive()) {
            Location here = player.getLocation();
            if (here == null || here.getWorld() == null || !here.getWorld().equals(session.world)) {
                return;
            }
            minX = Math.min(session.corner.getBlockX(), here.getBlockX());
            minY = Math.min(session.corner.getBlockY(), here.getBlockY());
            minZ = Math.min(session.corner.getBlockZ(), here.getBlockZ());
            maxX = Math.max(session.corner.getBlockX(), here.getBlockX());
            maxY = Math.max(session.corner.getBlockY(), here.getBlockY());
            maxZ = Math.max(session.corner.getBlockZ(), here.getBlockZ());
        } else {
            minX = session.minX;
            minY = session.minY;
            minZ = session.minZ;
            maxX = session.maxX;
            maxY = session.maxY;
            maxZ = session.maxZ;
        }

        // One block further on the high side so the outline surrounds the blocks instead of
        // running through the middle of the edge blocks.
        for (ArenaOutline.Point point : ArenaOutline.edges(minX, minY, minZ,
                maxX + 1, maxY + 1, maxZ + 1, spacing)) {
            player.spawnParticle(particle, point.x(), point.y(), point.z(),
                    1, 0.0, 0.0, 0.0, 0.0, null, true);
        }
    }
}
