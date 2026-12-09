package com.Speedymr01.spleef.config;

import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the config-version driven default migration: a value that still holds the default of an
 * older release is upgraded, while a value the owner changed is kept.
 */
class ConfigMigrationTest {

    private static final String PATH = "update-checking.interval-minutes";

    /** Same table {@code SpleefPlugin} hands to the updater: 0 was the default before version 2. */
    private static final Map<Integer, Map<String, Object>> MIGRATIONS = Map.of(2, Map.of(PATH, 0));

    private static String template() throws IOException {
        try (InputStream stream = ConfigMigrationTest.class.getResourceAsStream("/config.yml")) {
            assertNotNull(stream, "bundled config.yml should be on the classpath");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static ConfigUpdater.SyncResult merge(MemoryConfiguration current) throws IOException {
        return ConfigUpdater.merge(template(), current, null, MIGRATIONS);
    }

    private static YamlConfiguration parse(ConfigUpdater.SyncResult result) throws Exception {
        YamlConfiguration parsed = new YamlConfiguration();
        parsed.loadFromString(result.text());
        return parsed;
    }

    @Test
    void oldDefault_isUpgradedAndVersionWritten() throws Exception {
        MemoryConfiguration old = new MemoryConfiguration();
        old.set(PATH, 0);

        ConfigUpdater.SyncResult result = merge(old);
        YamlConfiguration merged = parse(result);

        assertEquals(10, merged.getInt(PATH), "the old default should be replaced by the new one");
        assertEquals(2, merged.getInt("config-version"), "the file should be marked as current");
        assertTrue(result.migrated().stream().anyMatch(entry -> entry.startsWith(PATH)),
                "the migration should be reported for logging");
    }

    @Test
    void customValue_isKept() throws Exception {
        MemoryConfiguration old = new MemoryConfiguration();
        old.set(PATH, 30);

        assertEquals(30, parse(merge(old)).getInt(PATH), "a value the owner changed must survive");
    }

    @Test
    void zero_isKeptWhenFileIsAlreadyCurrent() throws Exception {
        MemoryConfiguration old = new MemoryConfiguration();
        old.set("config-version", 2);
        old.set(PATH, 0);

        assertEquals(0, parse(merge(old)).getInt(PATH),
                "0 chosen on a current file must not be migrated again");
    }

    @Test
    void missingKey_getsBundledDefault() throws Exception {
        MemoryConfiguration old = new MemoryConfiguration();
        old.set("verbose-logging", true);

        YamlConfiguration merged = parse(merge(old));
        assertEquals(10, merged.getInt(PATH), "a file that predates the key should get the default");
        assertTrue(merged.getBoolean("verbose-logging"), "other values stay untouched");
    }

    @Test
    void migrationsDoNotApplyToNewerFiles() throws Exception {
        // A file written by a newer release than this build keeps its version and values.
        MemoryConfiguration old = new MemoryConfiguration();
        old.set("config-version", 5);
        old.set(PATH, 0);

        ConfigUpdater.SyncResult result = merge(old);
        YamlConfiguration merged = parse(result);

        assertEquals(0, merged.getInt(PATH));
        assertEquals(5, merged.getInt("config-version"));
        assertTrue(result.migrated().isEmpty());
    }

    @Test
    void migrationIsIdempotent() throws Exception {
        MemoryConfiguration old = new MemoryConfiguration();
        old.set(PATH, 0);

        ConfigUpdater.SyncResult first = merge(old);
        // Feed the result back in exactly as it was written, the way the next startup would.
        YamlConfiguration written = new YamlConfiguration();
        written.loadFromString(first.text());

        ConfigUpdater.SyncResult second =
                ConfigUpdater.merge(template(), written, first.text(), MIGRATIONS);

        assertFalse(second.changed(), "a second startup must not rewrite the file again");
        assertTrue(second.migrated().isEmpty(), "nothing should migrate twice");
    }
}
