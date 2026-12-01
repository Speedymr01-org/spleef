package com.Speedymr01.spleef.update;

/**
 * Immutable description of a Spleef release published on Modrinth.
 *
 * @param version     version number with any leading "v" stripped (e.g. {@code 0.6.0})
 * @param downloadUrl direct CDN download URL of the plugin JAR
 * @param fileName    file name of the JAR as published (e.g. {@code spleef-0.6.0.jar})
 * @param sha512      SHA-512 of the JAR as reported by Modrinth, may be empty
 * @param pageUrl     human readable Modrinth page for this version
 */
public record UpdateInfo(String version, String downloadUrl, String fileName, String sha512, String pageUrl) {

    @Override
    public String toString() {
        return "UpdateInfo{version=" + version + ", file=" + fileName + "}";
    }
}
