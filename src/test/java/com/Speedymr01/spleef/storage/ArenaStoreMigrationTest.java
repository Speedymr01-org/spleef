package com.Speedymr01.spleef.storage;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the move of arena data out of config.yml, which must never lose saved arenas.
 */
class ArenaStoreMigrationTest {

    private static final Logger LOGGER = Logger.getLogger("ArenaStoreMigrationTest");

    private static final String LEGACY_YAML = """
            verbose-logging: false
            tournament-link: true
            arenas:
              Castle:
                world: world
                minX: 1
                minY: 2
                minZ: 3
                maxX: 10
                maxY: 12
                maxZ: 13
                min-players: 2
                game-type: ffa
                spawns:
                  "0":
                    x: 1.5
                    y: 3.0
                    z: 4.5
                    yaw: 90.0
                    pitch: 0.0
            pending-arenas:
            - Lava
            selection:
              Castle:
                pos1: world,1.0,2.0,3.0
            """;

    @Test
    void importsLegacyArenaData(@TempDir Path dir) throws Exception {
        ArenaStore store = new ArenaStore(dir.resolve("arenas.yml").toFile(), LOGGER);
        YamlConfiguration legacy = load(LEGACY_YAML);

        assertTrue(store.migrateFrom(legacy), "legacy data should be imported");

        assertTrue(store.get().isConfigurationSection("arenas.Castle"), "arena section should be copied");
        assertEquals("world", store.get().getString("arenas.Castle.world"));
        assertEquals(1, store.get().getInt("arenas.Castle.minX"));
        assertEquals(13, store.get().getInt("arenas.Castle.maxZ"));
        assertEquals(1.5, store.get().getDouble("arenas.Castle.spawns.0.x"), 0.0001);
        assertEquals(List.of("Lava"), store.get().getStringList("pending-arenas"));
        assertEquals("world,1.0,2.0,3.0", store.get().getString("selection.Castle.pos1"));

        // The data must survive a reload from disk.
        ArenaStore reloaded = new ArenaStore(dir.resolve("arenas.yml").toFile(), LOGGER);
        assertEquals("world", reloaded.get().getString("arenas.Castle.world"));
        assertEquals(List.of("Lava"), reloaded.get().getStringList("pending-arenas"));
        assertEquals("world,1.0,2.0,3.0", reloaded.get().getString("selection.Castle.pos1"));
    }

    @Test
    void existingArenaFileWinsAndMigrationIsIdempotent(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("arenas.yml");
        Files.writeString(file, """
                arenas:
                  Existing:
                    world: world_nether
                pending-arenas:
                - Existing
                """);

        ArenaStore store = new ArenaStore(file.toFile(), LOGGER);
        YamlConfiguration legacy = load(LEGACY_YAML);

        boolean changed = store.migrateFrom(legacy);

        assertTrue(changed, "the missing Castle arena and Lava pending entry should be imported");
        assertEquals("world_nether", store.get().getString("arenas.Existing.world"));
        assertEquals("world", store.get().getString("arenas.Castle.world"));
        assertEquals(2, store.get().getStringList("pending-arenas").size());
        assertTrue(store.get().getStringList("pending-arenas").contains("Existing"));
        assertTrue(store.get().getStringList("pending-arenas").contains("Lava"));

        ArenaStore reloaded = new ArenaStore(file.toFile(), LOGGER);
        assertFalse(reloaded.migrateFrom(legacy), "a second migration should not change anything");
        assertEquals("world_nether", reloaded.get().getString("arenas.Existing.world"));
        assertEquals("world", reloaded.get().getString("arenas.Castle.world"));
    }

    private static YamlConfiguration load(String yaml) throws Exception {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.load(new StringReader(yaml));
        return configuration;
    }
}
