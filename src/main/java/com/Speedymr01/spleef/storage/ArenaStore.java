package com.Speedymr01.spleef.storage;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Stores plugin data (arena definitions, pending arena names and in-progress selections) in
 * {@code arenas.yml}.
 *
 * <p>This data used to live in {@code config.yml}. It is kept in its own file so that the
 * configuration updater can safely manage {@code config.yml} without ever touching saved arenas.
 * {@link #migrateFrom(FileConfiguration)} imports data left behind by older versions.
 */
public final class ArenaStore {

    private static final String ARENAS = "arenas";
    private static final String PENDING_ARENAS = "pending-arenas";
    private static final String SELECTION = "selection";

    private final File file;
    private final Logger logger;
    private FileConfiguration config;

    public ArenaStore(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public File file() {
        return file;
    }

    /** The backing configuration. Changes are only written by {@link #save()}. */
    public FileConfiguration get() {
        return config;
    }

    public void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            config.save(file);
        } catch (IOException e) {
            logger.warning("Could not save " + file.getName() + ": " + e.getMessage());
        }
    }

    /**
     * Imports arena data that older Spleef versions kept in {@code config.yml}.
     *
     * <p>Existing data in {@code arenas.yml} always wins, so this is safe to run on every start.
     *
     * @return {@code true} when something was imported
     */
    public boolean migrateFrom(FileConfiguration legacy) {
        if (legacy == null) {
            return false;
        }

        boolean changed = false;

        ConfigurationSection legacyArenas = legacy.getConfigurationSection(ARENAS);
        if (legacyArenas != null) {
            ConfigurationSection target = section(ARENAS);
            for (String name : legacyArenas.getKeys(false)) {
                if (target.isConfigurationSection(name)) {
                    // Already present in arenas.yml - never overwrite.
                    continue;
                }
                ConfigurationSection source = legacyArenas.getConfigurationSection(name);
                if (source == null) {
                    target.set(name, legacyArenas.get(name));
                } else {
                    copySection(source, target.createSection(name));
                }
                changed = true;
            }
        }

        ConfigurationSection legacySelection = legacy.getConfigurationSection(SELECTION);
        if (legacySelection != null) {
            ConfigurationSection target = section(SELECTION);
            for (String name : legacySelection.getKeys(false)) {
                if (target.isConfigurationSection(name)) {
                    continue;
                }
                ConfigurationSection source = legacySelection.getConfigurationSection(name);
                if (source == null) {
                    target.set(name, legacySelection.get(name));
                } else {
                    copySection(source, target.createSection(name));
                }
                changed = true;
            }
        }

        List<String> legacyPending = legacy.getStringList(PENDING_ARENAS);
        if (!legacyPending.isEmpty()) {
            List<String> merged = new ArrayList<>(config.getStringList(PENDING_ARENAS));
            for (String name : legacyPending) {
                if (!merged.contains(name)) {
                    merged.add(name);
                }
            }
            if (!merged.equals(config.getStringList(PENDING_ARENAS))) {
                config.set(PENDING_ARENAS, merged);
                changed = true;
            }
        }

        if (changed) {
            save();
        }
        return changed;
    }

    private ConfigurationSection section(String path) {
        ConfigurationSection section = config.getConfigurationSection(path);
        return section != null ? section : config.createSection(path);
    }

    private static void copySection(ConfigurationSection source, ConfigurationSection target) {
        for (String key : source.getKeys(false)) {
            if (source.isConfigurationSection(key)) {
                copySection(source.getConfigurationSection(key), target.createSection(key));
            } else {
                target.set(key, source.get(key));
            }
        }
    }
}
