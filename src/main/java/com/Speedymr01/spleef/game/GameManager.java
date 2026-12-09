package com.Speedymr01.spleef.game;

import com.Speedymr01.spleef.SpleefPlugin;
import com.Speedymr01.spleef.arena.Arena;
import com.Speedymr01.spleef.storage.ArenaStore;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.logging.Logger;

/**
 * Manages Spleef games and arenas.
 */
public class GameManager {

    private final SpleefPlugin plugin;
    private final ArenaStore store;
    private final Logger logger;
    private final Map<String, Arena> arenas;
    private final Map<String, SpleefGame> activeGames;
    private final Set<String> pendingArenas;

    public GameManager(SpleefPlugin plugin, ArenaStore store) {
        this(plugin, store, plugin.getLogger());
    }

    GameManager(SpleefPlugin plugin, ArenaStore store, Logger logger) {
        this.plugin = plugin;
        this.store = store;
        this.logger = logger;
        this.arenas = new HashMap<>();
        this.activeGames = new HashMap<>();
        this.pendingArenas = new HashSet<>();
        loadPendingArenas();
        loadArenas();
    }

    private void loadPendingArenas() {
        List<String> pending = store.get().getStringList("pending-arenas");
        pendingArenas.addAll(pending);
    }

    private void savePendingArenas() {
        store.get().set("pending-arenas", new ArrayList<>(pendingArenas));
        store.save();
    }

    /**
     * Creates a pending (unbounded) arena. Bounds must be set later with setarena.
     */
    public boolean createPendingArena(String name) {
        if (arenas.containsKey(name) || pendingArenas.contains(name)) return false;
        pendingArenas.add(name);
        savePendingArenas();
        return true;
    }

    /**
     * Checks if a name is registered as an arena (fully created or pending).
     */
    public boolean isArenaRegistered(String name) {
        return arenas.containsKey(name) || pendingArenas.contains(name);
    }

    /**
     * Removes the pending flag after a full arena is created.
     */
    public void removePending(String name) {
        pendingArenas.remove(name);
        savePendingArenas();
    }

    private void loadArenas() {
        FileConfiguration config = store.get();
        ConfigurationSection arenasSection = config.getConfigurationSection("arenas");
        if (arenasSection != null) {
            for (String key : arenasSection.getKeys(false)) {
                ConfigurationSection section = arenasSection.getConfigurationSection(key);
                if (section != null) {
                    try {
                        Arena arena = Arena.load(section);
                        arenas.put(arena.getName(), arena);
                        logger.info("Loaded arena: " + arena.getName());
                    } catch (Exception e) {
                        logger.warning("Failed to load arena '" + key + "': " + e.getMessage());
                    }
                }
            }
        }
    }

    public void saveArena(Arena arena) {
        arenas.put(arena.getName(), arena);
        ConfigurationSection arenasSection = store.get().getConfigurationSection("arenas");
        if (arenasSection == null) {
            arenasSection = store.get().createSection("arenas");
        }
        arena.save(arenasSection.createSection(arena.getName()));
        store.save();
    }

    /**
     * Removes an arena (or pending arena) and stops any game still running on it.
     *
     * @return {@code true} if an arena or pending entry was removed
     */
    public boolean removeArena(String name) {
        SpleefGame game = activeGames.get(name);
        if (game != null) {
            game.stop();
        }

        boolean removed = arenas.remove(name) != null;
        boolean pendingRemoved = pendingArenas.remove(name);
        if (!removed && !pendingRemoved) {
            return false;
        }

        store.get().set("arenas." + name, null);
        savePendingArenas();
        store.save();
        return true;
    }

    /**
     * Re-reads {@code arenas.yml} from disk. Active games keep the arena objects they started with.
     */
    public void reloadArenas() {
        arenas.clear();
        pendingArenas.clear();
        loadPendingArenas();
        loadArenas();
    }

    public Optional<Arena> getArena(String name) {
        return Optional.ofNullable(arenas.get(name));
    }

    public Collection<Arena> getArenas() {
        return arenas.values();
    }

    public boolean hasArena(String name) {
        return arenas.containsKey(name);
    }

    public Optional<SpleefGame> getGame(String name) {
        return Optional.ofNullable(activeGames.get(name));
    }

    public Collection<SpleefGame> getActiveGames() {
        return activeGames.values();
    }

    public Set<String> getPendingArenas() {
        return Collections.unmodifiableSet(pendingArenas);
    }

    public boolean isPlayerInGame(Player player) {
        return activeGames.values().stream().anyMatch(g -> g.getPlayers().contains(player));
    }

    public Optional<SpleefGame> getPlayerGame(Player player) {
        return activeGames.values().stream()
                .filter(g -> g.getPlayers().contains(player))
                .findFirst();
    }

    public SpleefGame createGame(Arena arena) {
        SpleefGame game = new SpleefGame(plugin, arena);
        activeGames.put(arena.getName(), game);
        return game;
    }

    public void removeGame(SpleefGame game) {
        activeGames.values().remove(game);
    }

    public void stopAllGames() {
        new HashMap<>(activeGames).forEach((name, game) -> game.stop());
    }
}
