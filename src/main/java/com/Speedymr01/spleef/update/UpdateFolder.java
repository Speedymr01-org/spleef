package com.Speedymr01.spleef.update;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The folder downloaded Spleef jars are placed in ({@code plugins/Spleef/update}).
 *
 * <p>Nothing in this folder is installed automatically. The plugin only downloads into it and
 * tells the server owner about it. On every startup the folder is scanned: jars that are not
 * newer than the running version are deleted (the update was applied), and the newest remaining
 * jar becomes the pending update that keeps being announced until it is installed.
 */
public final class UpdateFolder {

    /** Result of a folder scan. */
    public record Scan(String pendingVersion, Path pendingJar, List<String> removed, List<String> failures) {
        public boolean hasPending() {
            return pendingJar != null;
        }
    }

    private final Path directory;

    public UpdateFolder(Path directory) {
        this.directory = directory;
    }

    public Path directory() {
        return directory;
    }

    public void create() throws IOException {
        Files.createDirectories(directory);
    }

    /**
     * Deletes jars that are not newer than {@code currentVersion} and finds the newest jar that is.
     *
     * @param currentVersion version of the plugin that is running
     */
    public Scan scan(String currentVersion) throws IOException {
        create();

        String pendingVersion = null;
        Path pendingJar = null;
        List<String> removed = new ArrayList<>();
        List<String> failures = new ArrayList<>();

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path jar : stream) {
                if (!Files.isRegularFile(jar)) {
                    continue;
                }
                String version = versionFromFileName(jar.getFileName().toString());
                if (version == null) {
                    // Not a Spleef jar - leave it alone.
                    continue;
                }

                if (UpdateChecker.compareVersions(version, currentVersion) <= 0) {
                    // Already applied (or older than the running version) - clean it up.
                    try {
                        Files.delete(jar);
                        removed.add(jar.getFileName().toString());
                    } catch (IOException e) {
                        failures.add(jar.getFileName().toString() + ": " + e.getMessage());
                    }
                    continue;
                }

                if (pendingVersion == null || UpdateChecker.compareVersions(version, pendingVersion) > 0) {
                    pendingVersion = UpdateChecker.normalize(version);
                    pendingJar = jar;
                }
            }
        }

        return new Scan(pendingVersion, pendingJar, List.copyOf(removed), List.copyOf(failures));
    }

    /**
     * @return {@code true} when a jar for exactly {@code version} already sits in the folder
     */
    public boolean containsVersion(String version) throws IOException {
        create();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path jar : stream) {
                if (!Files.isRegularFile(jar)) {
                    continue;
                }
                String found = versionFromFileName(jar.getFileName().toString());
                if (found != null && UpdateChecker.compareVersions(found, version) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Download target for a version, e.g. {@code spleef-0.6.0.jar}. */
    public Path targetFor(String version) {
        return directory.resolve("spleef-" + safeName(version) + ".jar");
    }

    /** Temporary file used while downloading. */
    public Path partialFor(String version) {
        return directory.resolve("spleef-" + safeName(version) + ".jar.part");
    }

    /**
     * Reads the version out of a jar file name.
     *
     * @return the version for {@code spleef-<version>.jar}, or {@code null} for anything else
     */
    public static String versionFromFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("spleef-") || !lower.endsWith(".jar")) {
            return null;
        }
        String version = fileName.substring("spleef-".length(), fileName.length() - ".jar".length()).trim();
        return version.isEmpty() ? null : version;
    }

    static String safeName(String version) {
        String safe = version == null ? "" : version.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "unknown" : safe;
    }
}
