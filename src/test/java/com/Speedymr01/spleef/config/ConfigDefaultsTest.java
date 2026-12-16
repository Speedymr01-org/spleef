package com.Speedymr01.spleef.config;

import com.Speedymr01.spleef.update.UpdateChecker;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigDefaultsTest {

    private static String bundledConfig() throws IOException {
        try (InputStream stream = ConfigDefaultsTest.class.getResourceAsStream("/config.yml")) {
            assertNotNull(stream, "bundled config.yml should be on the classpath");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void bundledConfig_containsNewKeysWithDefaults() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(bundledConfig());

        assertEquals(5, config.getInt("countdown-seconds"));
        assertTrue(config.getBoolean("sounds"));
        assertFalse(config.getBoolean("verbose-logging"), "verbose logging should be off by default");
        assertEquals(UpdateChecker.DEFAULT_INTERVAL_MINUTES,
                config.getInt("update-checking.interval-minutes"),
                "the bundled polling interval should match UpdateChecker's default");
        assertTrue(config.getBoolean("arena-preview.enabled"), "arena bounds preview should be on by default");
        assertEquals(10, config.getInt("arena-preview.show-seconds"));
        assertEquals("END_ROD", config.getString("arena-preview.particle"));
        assertEquals(1.0, config.getDouble("arena-preview.spacing"), 1e-9);
        assertEquals(2, config.getInt("config-version"), "the bundled config should be at version 2");
    }

    @Test
    void merge_addsNewKeysAndKeepsExistingValues() throws Exception {
        String template = bundledConfig();

        // Simulate an older config that predates the new keys.
        MemoryConfiguration old = new MemoryConfiguration();
        old.set("verbose-logging", true);
        old.set("tournament-link", false);

        ConfigUpdater.SyncResult result = ConfigUpdater.merge(template, old, null);

        YamlConfiguration merged = new YamlConfiguration();
        merged.loadFromString(result.text());

        assertEquals(5, merged.getInt("countdown-seconds"), "new key should get the bundled default");
        assertTrue(merged.getBoolean("sounds"), "new key should get the bundled default");
        assertTrue(merged.getBoolean("verbose-logging"), "owner's existing value should be kept");
        assertFalse(merged.getBoolean("tournament-link"), "owner's existing value should be kept");
        assertTrue(result.added().contains("countdown-seconds"));
        assertTrue(result.added().contains("sounds"));
        assertTrue(result.added().contains("arena-preview.enabled"),
                "an older config should gain the arena preview keys");
        assertEquals("END_ROD", merged.getString("arena-preview.particle"));
    }
}
