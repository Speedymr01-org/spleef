package com.Speedymr01.spleef.update;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the update folder scan: applied jars are removed, the newest newer jar is reported,
 * and unrelated files are left alone.
 */
class UpdateFolderTest {

    @Test
    void readsVersionFromSpleefJarNames() {
        assertEquals("0.6.0", UpdateFolder.versionFromFileName("spleef-0.6.0.jar"));
        assertEquals("0.6.0", UpdateFolder.versionFromFileName("Spleef-0.6.0.JAR"));
        assertNull(UpdateFolder.versionFromFileName("original-spleef-0.2.0.jar"));
        assertNull(UpdateFolder.versionFromFileName("spleef.jar"));
        assertNull(UpdateFolder.versionFromFileName("spleef-.jar"));
        assertNull(UpdateFolder.versionFromFileName("notes.txt"));
        assertNull(UpdateFolder.versionFromFileName(null));
    }

    @Test
    void removesAppliedJarsAndKeepsTheNewest(@TempDir Path dir) throws Exception {
        Path folder = dir.resolve("update");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("spleef-0.4.0.jar"), "old");
        Files.writeString(folder.resolve("spleef-0.5.0.jar"), "current");
        Files.writeString(folder.resolve("spleef-0.6.0.jar"), "older-new");
        Files.writeString(folder.resolve("spleef-0.7.0.jar"), "newest");
        Files.writeString(folder.resolve("notes.txt"), "keep me");
        Files.writeString(folder.resolve("other.jar"), "not spleef");

        UpdateFolder.Scan scan = new UpdateFolder(folder).scan("0.5.0");

        assertEquals("0.7.0", scan.pendingVersion());
        assertEquals("spleef-0.7.0.jar", scan.pendingJar().getFileName().toString());
        assertTrue(scan.removed().contains("spleef-0.4.0.jar"), scan.removed().toString());
        assertTrue(scan.removed().contains("spleef-0.5.0.jar"), scan.removed().toString());

        assertFalse(Files.exists(folder.resolve("spleef-0.4.0.jar")));
        assertFalse(Files.exists(folder.resolve("spleef-0.5.0.jar")));
        assertTrue(Files.exists(folder.resolve("spleef-0.6.0.jar")));
        assertTrue(Files.exists(folder.resolve("spleef-0.7.0.jar")));
        assertTrue(Files.exists(folder.resolve("notes.txt")), "unrelated files must be left alone");
        assertTrue(Files.exists(folder.resolve("other.jar")), "unrelated jars must be left alone");
    }

    @Test
    void noPendingJarWhenEverythingIsApplied(@TempDir Path dir) throws Exception {
        Path folder = dir.resolve("update");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("spleef-0.5.0.jar"), "applied");
        Files.writeString(folder.resolve("spleef-0.6.0.jar"), "applied");

        UpdateFolder.Scan scan = new UpdateFolder(folder).scan("0.6.0");

        assertFalse(scan.hasPending());
        assertNull(scan.pendingVersion());
        assertTrue(scan.removed().contains("spleef-0.5.0.jar"));
        assertTrue(scan.removed().contains("spleef-0.6.0.jar"));
        assertFalse(Files.exists(folder.resolve("spleef-0.5.0.jar")));
        assertFalse(Files.exists(folder.resolve("spleef-0.6.0.jar")));
    }

    @Test
    void createsMissingFolder(@TempDir Path dir) throws Exception {
        Path folder = dir.resolve("nested").resolve("update");

        UpdateFolder.Scan scan = new UpdateFolder(folder).scan("0.5.0");

        assertTrue(Files.isDirectory(folder), "the update folder should be created");
        assertFalse(scan.hasPending());
    }
}
