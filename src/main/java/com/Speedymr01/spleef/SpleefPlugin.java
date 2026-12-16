package com.Speedymr01.spleef;

import com.Speedymr01.spleef.api.SpleefAPI;
import com.Speedymr01.spleef.arena.BoundaryPreview;
import com.Speedymr01.spleef.command.SpleefCommand;
import com.Speedymr01.spleef.config.ConfigUpdater;
import com.Speedymr01.spleef.game.GameManager;
import com.Speedymr01.spleef.listener.GameListener;
import com.Speedymr01.spleef.storage.ArenaStore;
import com.Speedymr01.spleef.update.UpdateChecker;
import com.Speedymr01.spleef.update.UpdateJoinListener;
import org.bstats.bukkit.Metrics;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;

public class SpleefPlugin extends JavaPlugin {

    private GameManager gameManager;
    private SpleefMinigameProvider provider;
    private ArenaStore arenaStore;
    private UpdateChecker updateChecker;
    private BoundaryPreview boundaryPreview;

    // GUI handlers for config menu
    private final Map<UUID, BiFunction<Player, Integer, Boolean>> guiHandlers = new HashMap<>();

    /**
     * Default values that changed in a newer release, keyed by the {@code config-version} that
     * introduced them. A file from an older version that still holds the old default is migrated
     * on startup; a value the owner changed is kept as it is.
     */
    private static final Map<Integer, Map<String, Object>> CONFIG_MIGRATIONS = Map.of(
            2, Map.of("update-checking.interval-minutes", 0));

    private final Listener guiListener = new Listener() {
        @EventHandler
        public void onInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player)) return;
            Player player = (Player) event.getWhoClicked();
            BiFunction<Player, Integer, Boolean> handler = guiHandlers.get(player.getUniqueId());
            if (handler != null) {
                boolean handled = handler.apply(player, event.getSlot());
                if (handled) {
                    event.setCancelled(true);
                }
            }
        }

        @EventHandler
        public void onInventoryClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player)) return;
            Player player = (Player) event.getPlayer();
            guiHandlers.remove(player.getUniqueId());
        }
    };

    /**
     * Rewrites {@code config.yml} from the bundled template, migrating values whose bundled
     * default changed since the file was written.
     */
    public void syncConfig() {
        ConfigUpdater.sync(this, "config.yml", "config.yml", CONFIG_MIGRATIONS);
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        // Arena data used to be stored in config.yml. Move it to arenas.yml before the config
        // updater rewrites config.yml, otherwise the saved arenas would be dropped as unknown keys.
        this.arenaStore = new ArenaStore(new File(getDataFolder(), "arenas.yml"), getLogger());
        if (this.arenaStore.migrateFrom(getConfig())) {
            getLogger().info("Moved arena data from config.yml to arenas.yml.");
        }

        // Upgrade the owner's settings config in place: keep every edited value, add new keys and
        // drop keys the plugin no longer knows about. Runs before anything reads the config.
        syncConfig();
        reloadConfig();

        // Register GUI click listener for config menus
        getServer().getPluginManager().registerEvents(guiListener, this);

        // bStats
        int pluginId = 32518;
        Metrics metrics = new Metrics(this, pluginId);

        this.gameManager = new GameManager(this, arenaStore);

        // Particle preview of arena bounds while an arena is being created
        this.boundaryPreview = new BoundaryPreview(this);
        this.boundaryPreview.reloadSettings();
        getServer().getPluginManager().registerEvents(boundaryPreview, this);

        getCommand("spleef").setExecutor(new SpleefCommand(this, gameManager));
        getServer().getPluginManager().registerEvents(new GameListener(this, gameManager), this);

        // Register unofficial API for other plugins (e.g. tournament)
        SpleefAPI spleefAPI = new SpleefAPI(this, gameManager);
        getServer().getServicesManager().register(SpleefAPI.class, spleefAPI, this, org.bukkit.plugin.ServicePriority.Normal);
        getLogger().info("Registered SpleefAPI for external plugins");

        // Register TournamentManager MinigameProvider (if TournamentManager is installed)
        if (isTournamentManagerInstalled()) {
            this.provider = new SpleefMinigameProvider(this, spleefAPI);
            this.provider.register();
        }

        // Update checking (Modrinth) - asynchronous, never blocks startup. New versions are only
        // downloaded into plugins/Spleef/update; installing them is left to the server owner.
        this.updateChecker = new UpdateChecker(this);
        getServer().getPluginManager().registerEvents(new UpdateJoinListener(this, updateChecker), this);
        this.updateChecker.start();

        getLogger().info("Spleef v" + getDescription().getVersion() + " enabled!");
        getLogger().info(TournamentLink.consoleMessage());
    }

    private static SpleefPlugin instance;

    public static SpleefPlugin getInstance() {
        return instance;
    }

    @Override
    public void onDisable() {
        if (boundaryPreview != null) {
            boundaryPreview.stopAll();
        }
        if (provider != null) {
            provider.unregister();
        }
        if (gameManager != null) {
            gameManager.stopAllGames();
        }
        getLogger().info("Spleef disabled!");
    }

    private boolean isTournamentManagerInstalled() {
        try {
            Class.forName("com.tdm.tournament.api.MinigameProvider");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    public GameManager getGameManager() {
        return gameManager;
    }

    public ArenaStore getArenaStore() {
        return arenaStore;
    }

    public BoundaryPreview getBoundaryPreview() {
        return boundaryPreview;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    /**
     * Log a verbose diagnostic message (prefixed with [VERBOSE]).
     * Controlled by {@code verbose-logging} in config.yml.
     */
    public void verbose(String message) {
        if (getConfig().getBoolean("verbose-logging", true)) {
            getLogger().info("[VERBOSE] " + message);
        }
    }

    /**
     * Reload all cached config values from config.yml.
     * Ready for future config options.
     */
    public void loadConfigSettings() {
        // Future config values will be loaded here
    }

    /**
     * Set a handler for inventory clicks.
     */
    public void setGuiHandler(UUID playerId, BiFunction<Player, Integer, Boolean> handler) {
        guiHandlers.put(playerId, handler);
    }
}
