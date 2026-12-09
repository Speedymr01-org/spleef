package com.Speedymr01.spleef.update;

import com.Speedymr01.spleef.SpleefPlugin;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Checks Modrinth for newer Spleef releases and downloads them into a folder.
 *
 * <p>The download is never installed while the server is running. It is written to
 * {@code plugins/Spleef/update/} and a notice is printed to the console (and shown to operators
 * when they join) until the running version is no longer older than the downloaded jar. On every
 * startup the folder is scanned, so the notice survives restarts and disappears only once the
 * owner has actually installed the new version.
 */
public final class UpdateChecker {

    /** Modrinth project id of the Paper edition of Spleef. */
    public static final String PROJECT_ID = "pwkptx38";

    /** Public Modrinth page used for manual downloads. */
    public static final String PROJECT_URL = "https://modrinth.com/plugin/spleef-paper";

    private static final String API_URL = "https://api.modrinth.com/v2/project/" + PROJECT_ID + "/version";

    /** Default polling interval, mirrors {@code update-checking.interval-minutes} in config.yml. */
    public static final int DEFAULT_INTERVAL_MINUTES = 10;

    /** Default chat message, mirrors the bundled config.yml. */
    public static final String DEFAULT_NOTICE_MESSAGE =
            "&6[Spleef] &7v%latest% has been downloaded to &f%folder%&7. Replace the old Spleef jar with &f%file%&7 and restart the server. This notice stays until you update.";

    /** Default operator join message, mirrors the bundled config.yml. */
    public static final String DEFAULT_JOIN_MESSAGE =
            "&6[Spleef] &7Update v%latest% is waiting in &f%folder%&7. Install &f%file%&7 and restart to stop this message.";

    private record PendingUpdate(String version, Path jar) {
    }

    private final SpleefPlugin plugin;
    private final HttpClient http;
    private final UpdateFolder folder;

    private final boolean enabled;
    private final int intervalMinutes;
    private final boolean notifyOpsOnJoin;
    private final String noticeMessage;
    private final String joinMessage;

    private final AtomicBoolean downloading = new AtomicBoolean(false);

    private volatile PendingUpdate pending;
    private volatile String announcedVersion;

    public UpdateChecker(SpleefPlugin plugin) {
        this.plugin = plugin;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.folder = new UpdateFolder(new File(plugin.getDataFolder(), "update").toPath());

        this.enabled = plugin.getConfig().getBoolean("update-checking.enabled", true);
        this.intervalMinutes = Math.max(0,
                plugin.getConfig().getInt("update-checking.interval-minutes", DEFAULT_INTERVAL_MINUTES));
        this.notifyOpsOnJoin = plugin.getConfig().getBoolean("update-checking.notify-ops-on-join", true);
        this.noticeMessage = plugin.getConfig().getString("update-checking.notice-message", DEFAULT_NOTICE_MESSAGE);
        this.joinMessage = plugin.getConfig().getString("update-checking.join-message", DEFAULT_JOIN_MESSAGE);
    }

    /**
     * Scans the update folder and runs the start-up check. Safe to call only from {@code onEnable()}.
     */
    public void start() {
        if (!enabled) {
            plugin.getLogger().info("Update checking is disabled in config.yml.");
            return;
        }

        // The launch check: a jar downloaded before the last restart may still be waiting.
        scanFolder(true);

        checkAsync(true);

        if (intervalMinutes > 0) {
            long ticks = intervalTicks(intervalMinutes);
            Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> checkAsync(false), ticks, ticks);
            plugin.getLogger().info("Update checking every " + intervalMinutes + " minute(s).");
        }
    }

    /**
     * Converts a polling interval to server ticks ({@code minutes * 60 * 20}).
     *
     * @param minutes configured interval, values below one mean "no polling"
     * @return the interval in ticks, or 0 when polling is off
     */
    static long intervalTicks(int minutes) {
        if (minutes <= 0) {
            return 0L;
        }
        return minutes * 60L * 20L;
    }

    // ------------------------------------------------------------------
    // Update folder
    // ------------------------------------------------------------------

    /**
     * Removes already-applied jars from the update folder and remembers the newest pending one.
     *
     * @param announce print the console banner (and message online operators) when a jar is waiting
     */
    private void scanFolder(boolean announce) {
        UpdateFolder.Scan scan;
        try {
            scan = folder.scan(getCurrentVersion());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read the update folder: " + e.getMessage());
            return;
        }

        if (!scan.removed().isEmpty()) {
            plugin.getLogger().info("Cleaned up already-applied update jar(s): "
                    + String.join(", ", scan.removed()));
        }
        for (String failure : scan.failures()) {
            plugin.getLogger().warning("Could not remove update jar " + failure);
        }

        if (scan.hasPending()) {
            pending = new PendingUpdate(scan.pendingVersion(), scan.pendingJar());
            if (announce) {
                announce();
            }
        } else {
            pending = null;
        }
    }

    // ------------------------------------------------------------------
    // Modrinth check
    // ------------------------------------------------------------------

    /**
     * Fetches the newest release from Modrinth asynchronously.
     *
     * @param initial {@code true} for the start-up check (logs "up to date"), {@code false} for
     *                repeating checks (silent when nothing changed)
     */
    public void checkAsync(boolean initial) {
        if (!enabled) {
            return;
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", userAgent())
                .GET()
                .build();

        http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        checkFailed(initial, "HTTP " + response.statusCode());
                        return;
                    }

                    UpdateInfo info;
                    try {
                        info = parse(response.body());
                    } catch (Exception e) {
                        checkFailed(initial, "could not read the response (" + e.getMessage() + ")");
                        return;
                    }

                    if (info == null) {
                        checkFailed(initial, "the response contained no release");
                        return;
                    }

                    if (!isNewer(info.version(), getCurrentVersion())) {
                        // A jar left in the folder may still be waiting; keep its notice.
                        scanFolder(false);
                        if (initial && !hasPending()) {
                            plugin.getLogger().info("Spleef is up to date (v" + getCurrentVersion() + ").");
                        }
                        return;
                    }

                    download(info);
                })
                .exceptionally(ex -> {
                    checkFailed(initial, rootCause(ex));
                    return null;
                });
    }

    private void checkFailed(boolean initial, String reason) {
        if (initial) {
            plugin.getLogger().warning("Update check failed: " + reason
                    + " - check https://modrinth.com/plugin/spleef-paper manually if this persists.");
        } else {
            plugin.getLogger().log(Level.FINE, "Update check failed: " + reason);
        }
    }

    // ------------------------------------------------------------------
    // Download
    // ------------------------------------------------------------------

    private void download(UpdateInfo info) {
        if (!downloading.compareAndSet(false, true)) {
            return;
        }

        try {
            if (folder.containsVersion(info.version())) {
                // Already downloaded during an earlier session.
                downloading.set(false);
                runOnMainThread(() -> scanFolder(true));
                return;
            }
            folder.create();
        } catch (IOException e) {
            downloading.set(false);
            plugin.getLogger().warning("Could not prepare the update folder: " + e.getMessage());
            return;
        }

        Path target = folder.targetFor(info.version());
        Path partial = folder.partialFor(info.version());

        plugin.getLogger().info("Downloading Spleef v" + info.version() + " to " + target + " ...");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(info.downloadUrl()))
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", userAgent() + " (download)")
                .GET()
                .build();

        http.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        downloadFailed(partial, "HTTP " + response.statusCode());
                        return;
                    }

                    try (InputStream in = response.body()) {
                        Files.copy(in, partial, StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        downloadFailed(partial, e.getMessage());
                        return;
                    }

                    if (info.sha512() != null && !info.sha512().isEmpty()) {
                        String actual;
                        try {
                            actual = sha512(partial);
                        } catch (Exception e) {
                            downloadFailed(partial, "could not verify the download: " + e.getMessage());
                            return;
                        }
                        if (!info.sha512().equalsIgnoreCase(actual)) {
                            downloadFailed(partial, "checksum mismatch");
                            return;
                        }
                    }

                    try {
                        Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        downloadFailed(partial, "could not move the download into place: " + e.getMessage());
                        return;
                    }

                    downloading.set(false);
                    plugin.getLogger().info("Spleef v" + info.version() + " downloaded to " + target);
                    runOnMainThread(() -> scanFolder(true));
                })
                .exceptionally(ex -> {
                    downloadFailed(partial, rootCause(ex));
                    return null;
                });
    }

    private void downloadFailed(Path partial, String reason) {
        downloading.set(false);
        try {
            Files.deleteIfExists(partial);
        } catch (IOException ignored) {
            // Nothing more to do.
        }
        plugin.getLogger().warning("Could not download the Spleef update: " + reason
                + " - download it manually from " + PROJECT_URL + ".");
    }

    // ------------------------------------------------------------------
    // Notifications
    // ------------------------------------------------------------------

    /**
     * Prints the update banner to the console and messages online operators once per version.
     * Repeating checks for the same version do not spam the console; the join reminder still
     * fires for every operator join until the update is installed.
     */
    private void announce() {
        PendingUpdate update = pending;
        if (update == null || update.version().equals(announcedVersion)) {
            return;
        }
        announcedVersion = update.version();

        String current = getCurrentVersion();
        String page = pageUrl(update.version());

        Bukkit.getConsoleSender().sendMessage(Component.text("================================================", NamedTextColor.DARK_GRAY));
        Bukkit.getConsoleSender().sendMessage(Component.text(" A new version of Spleef is waiting to be installed!", NamedTextColor.YELLOW));
        Bukkit.getConsoleSender().sendMessage(
                Component.text(" Current: ", NamedTextColor.GRAY)
                        .append(Component.text("v" + current, NamedTextColor.RED))
                        .append(Component.text("   New: ", NamedTextColor.GRAY))
                        .append(Component.text("v" + update.version(), NamedTextColor.GREEN)));
        Bukkit.getConsoleSender().sendMessage(
                Component.text(" File:    ", NamedTextColor.GRAY)
                        .append(Component.text(update.jar().toString(), NamedTextColor.AQUA)));
        Bukkit.getConsoleSender().sendMessage(Component.text(" Install: replace the old Spleef jar with this file, then restart the server.", NamedTextColor.GRAY));
        Bukkit.getConsoleSender().sendMessage(
                Component.text(" Page:    ", NamedTextColor.GRAY)
                        .append(Component.text(page, NamedTextColor.AQUA)
                                .clickEvent(ClickEvent.openUrl(page))));
        Bukkit.getConsoleSender().sendMessage(Component.text(" This notice is shown until the new version is running.", NamedTextColor.DARK_GRAY));
        Bukkit.getConsoleSender().sendMessage(Component.text("================================================", NamedTextColor.DARK_GRAY));

        plugin.getLogger().info("Update available: v" + update.version() + " (running v" + current + ") - " + page);

        Component notice = buildNotice();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("spleef.update")) {
                player.sendMessage(notice);
            }
        }
    }

    /** Builds the notice sent when a new version is downloaded (config: {@code update-checking.notice-message}). */
    public Component buildNotice() {
        return render(noticeMessage, DEFAULT_NOTICE_MESSAGE);
    }

    /** Builds the reminder sent to operators when they join (config: {@code update-checking.join-message}). */
    public Component buildJoinNotice() {
        return render(joinMessage, DEFAULT_JOIN_MESSAGE);
    }

    /**
     * Renders a configurable message template.
     *
     * <p>Supported placeholders: {@code %current%}, {@code %latest%}, {@code %folder%},
     * {@code %file%}, {@code %url%} (plain page URL) and {@code %download%} (clickable page link).
     * {@code &} colour codes are supported.
     */
    private Component render(String template, String fallback) {
        String text = template == null || template.isEmpty() ? fallback : template;
        PendingUpdate update = pending;
        String version = update != null ? update.version() : getCurrentVersion();
        String folderPath = update != null ? String.valueOf(update.jar().getParent()) : String.valueOf(folder.directory());
        String fileName = update != null ? update.jar().getFileName().toString() : "";
        String page = pageUrl(version);

        Component result = Component.empty();
        int index = 0;
        while (index < text.length()) {
            int open = text.indexOf('%', index);
            if (open < 0) {
                return result.append(legacy(text.substring(index)));
            }
            int close = text.indexOf('%', open + 1);
            if (close < 0) {
                return result.append(legacy(text.substring(index)));
            }

            result = result.append(legacy(text.substring(index, open)));
            String token = text.substring(open + 1, close).toLowerCase(Locale.ROOT);
            switch (token) {
                case "current", "current_version" -> result = result.append(legacy("&c" + getCurrentVersion()));
                case "latest", "latest_version" -> result = result.append(legacy("&a" + version));
                case "folder", "directory", "path" -> result = result.append(Component.text(folderPath));
                case "file", "filename", "jar" -> result = result.append(Component.text(fileName));
                case "url", "page", "download_url" -> result = result.append(Component.text(page));
                case "download", "link" -> result = result.append(Component.text("[Download]", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.openUrl(page))
                        .hoverEvent(HoverEvent.showText(Component.text(page))));
                default -> result = result.append(Component.text("%" + text.substring(open + 1, close) + "%"));
            }
            index = close + 1;
        }
        return result;
    }

    private static Component legacy(String text) {
        return text == null || text.isEmpty()
                ? Component.empty()
                : LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    // ------------------------------------------------------------------
    // Modrinth parsing
    // ------------------------------------------------------------------

    private UpdateInfo parse(String body) {
        JsonArray versions = JsonParser.parseString(body).getAsJsonArray();
        String serverVersion = safeMinecraftVersion();

        UpdateInfo newest = null;
        UpdateInfo newestForServer = null;

        for (JsonElement element : versions) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject version = element.getAsJsonObject();

            if (!"listed".equalsIgnoreCase(string(version, "status", "listed"))) {
                continue;
            }
            if ("alpha".equalsIgnoreCase(string(version, "version_type", "release"))) {
                continue;
            }

            UpdateInfo info = fromJson(version);
            if (info == null) {
                continue;
            }
            if (newest == null) {
                newest = info;
            }
            if (newestForServer == null && supports(version, serverVersion)) {
                newestForServer = info;
            }
        }

        // Prefer a build that explicitly supports this server version, otherwise take the newest.
        return newestForServer != null ? newestForServer : newest;
    }

    private UpdateInfo fromJson(JsonObject version) {
        String rawVersion = string(version, "version_number", "");
        if (rawVersion.isEmpty()) {
            return null;
        }

        if (!version.has("files") || !version.get("files").isJsonArray()) {
            return null;
        }
        JsonArray files = version.getAsJsonArray("files");
        if (files.isEmpty()) {
            return null;
        }

        JsonObject file = null;
        for (JsonElement element : files) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject candidate = element.getAsJsonObject();
            if (file == null) {
                file = candidate;
            }
            if (candidate.has("primary") && candidate.get("primary").getAsBoolean()) {
                file = candidate;
                break;
            }
        }
        if (file == null) {
            return null;
        }

        String url = string(file, "url", "");
        String fileName = string(file, "filename", "");
        if (url.isEmpty() || fileName.isEmpty()) {
            return null;
        }

        String sha512 = "";
        if (file.has("hashes") && file.get("hashes").isJsonObject()) {
            sha512 = string(file.getAsJsonObject("hashes"), "sha512", "");
        }

        String versionNumber = normalize(rawVersion);
        return new UpdateInfo(versionNumber, url, fileName, sha512,
                PROJECT_URL + "/version/" + versionNumber);
    }

    private boolean supports(JsonObject version, String serverVersion) {
        if (serverVersion == null || serverVersion.isEmpty()) {
            return false;
        }
        if (!version.has("game_versions") || !version.get("game_versions").isJsonArray()) {
            return false;
        }
        for (JsonElement element : version.getAsJsonArray("game_versions")) {
            if (element.isJsonPrimitive() && serverVersion.equalsIgnoreCase(element.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private String userAgent() {
        return "Speedymr01/Spleef/" + getCurrentVersion() + " (Modrinth update check)";
    }

    private static String pageUrl(String version) {
        return PROJECT_URL + "/version/" + version;
    }

    // ------------------------------------------------------------------
    // Public state and helpers
    // ------------------------------------------------------------------

    /**
     * Version of the currently running plugin, without the build metadata.
     */
    public String getCurrentVersion() {
        try {
            String version = plugin.getPluginMeta().getVersion();
            if (version != null && !version.isEmpty()) {
                return normalize(version);
            }
        } catch (Throwable ignored) {
            // Fall through to the legacy API below.
        }
        @SuppressWarnings("deprecation")
        String legacy = plugin.getDescription().getVersion();
        return normalize(legacy);
    }

    /** @return the downloaded version that is waiting to be installed, or {@code null} */
    public String getPendingVersion() {
        PendingUpdate update = pending;
        return update != null ? update.version() : null;
    }

    public boolean hasPending() {
        return pending != null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isNotifyOpsOnJoin() {
        return notifyOpsOnJoin;
    }

    private void runOnMainThread(Runnable runnable) {
        try {
            if (Bukkit.isPrimaryThread()) {
                runnable.run();
            } else if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, runnable);
            }
        } catch (IllegalStateException ignored) {
            // Scheduler is unavailable (server shutting down) - nothing sensible to do.
        }
    }

    private static String safeMinecraftVersion() {
        try {
            return Bukkit.getMinecraftVersion();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String string(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsString();
        } catch (Exception e) {
            return fallback;
        }
    }

    static String normalize(String version) {
        if (version == null) {
            return "";
        }
        String trimmed = version.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1);
        }
        return trimmed;
    }

    /**
     * @return {@code true} when {@code candidate} is a strictly newer version than {@code current}
     */
    public static boolean isNewer(String candidate, String current) {
        return compareVersions(candidate, current) > 0;
    }

    /**
     * Compares two version strings numerically, ignoring a leading "v" and any non-numeric
     * separators. Missing components count as zero, so {@code 1.2} equals {@code 1.2.0}.
     */
    public static int compareVersions(String a, String b) {
        List<Integer> left = numericParts(a);
        List<Integer> right = numericParts(b);
        int length = Math.max(left.size(), right.size());
        for (int i = 0; i < length; i++) {
            int l = i < left.size() ? left.get(i) : 0;
            int r = i < right.size() ? right.get(i) : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }

    private static List<Integer> numericParts(String version) {
        List<Integer> parts = new ArrayList<>();
        String normalized = normalize(version);
        for (String token : normalized.split("[^0-9]+")) {
            if (token.isEmpty()) {
                continue;
            }
            try {
                parts.add(Integer.parseInt(token));
            } catch (NumberFormatException ignored) {
                // Extremely large component - treat as unnamed, keeps comparisons numeric.
            }
        }
        return parts;
    }

    private static String rootCause(Throwable throwable) {
        Throwable cause = throwable;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message != null ? message : cause.getClass().getSimpleName();
    }

    private static String sha512(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-512");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder(digest.getDigestLength() * 2);
        for (byte b : digest.digest()) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
