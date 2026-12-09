package com.Speedymr01.spleef.game;

import com.Speedymr01.spleef.TestStubs;
import com.Speedymr01.spleef.arena.Arena;
import com.Speedymr01.spleef.storage.ArenaStore;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameManagerTest {

    @TempDir
    Path tempDir;

    private ArenaStore store;
    private GameManager manager;
    private World world;

    @BeforeEach
    void setUp() {
        Logger logger = Logger.getAnonymousLogger();
        store = new ArenaStore(tempDir.resolve("arenas.yml").toFile(), logger);
        // No plugin is needed for arena bookkeeping, so null is safe here.
        manager = new GameManager(null, store, logger);
        world = TestStubs.world("world");
    }

    @Test
    void removeArena_removesSavedArena() {
        manager.saveArena(new Arena("alpha", world, 0, 0, 0, 5, 5, 5));
        assertTrue(manager.hasArena("alpha"));

        assertTrue(manager.removeArena("alpha"));

        assertFalse(manager.hasArena("alpha"));
        assertFalse(store.get().isConfigurationSection("arenas.alpha"),
                "removed arena should be wiped from arenas.yml");
    }

    @Test
    void removeArena_removesPendingArena() {
        assertTrue(manager.createPendingArena("beta"));

        assertTrue(manager.removeArena("beta"));
        assertFalse(manager.getPendingArenas().contains("beta"));
        assertFalse(store.get().getStringList("pending-arenas").contains("beta"),
                "removed pending arena should be wiped from arenas.yml");
    }

    @Test
    void removeArena_unknownName_returnsFalse() {
        assertFalse(manager.removeArena("does-not-exist"));
    }

    @Test
    void reloadArenas_clearsRegistryBeforeReadingDisk() {
        manager.saveArena(new Arena("gamma", world, 0, 0, 0, 5, 5, 5));
        assertTrue(manager.hasArena("gamma"));

        // The test environment has no Bukkit worlds, so the reloaded arena cannot be rebuilt,
        // but the stale in-memory entry must still be gone.
        manager.reloadArenas();

        assertFalse(manager.hasArena("gamma"));
    }
}
