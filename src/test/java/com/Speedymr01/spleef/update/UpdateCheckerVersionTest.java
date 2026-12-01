package com.Speedymr01.spleef.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the version comparison used by the Modrinth update checker.
 */
class UpdateCheckerVersionTest {

    @Test
    void detectsNewerVersions() {
        assertTrue(UpdateChecker.isNewer("0.6.0", "0.5.0"));
        assertTrue(UpdateChecker.isNewer("v0.6.0", "0.5.0"));
        assertTrue(UpdateChecker.isNewer("0.10.0", "0.9.9"));
        assertTrue(UpdateChecker.isNewer("1.0.0", "0.99.99"));
        assertTrue(UpdateChecker.isNewer("0.5.1", "0.5.0"));
    }

    @Test
    void rejectsSameAndOlderVersions() {
        assertFalse(UpdateChecker.isNewer("0.5.0", "0.5.0"));
        assertFalse(UpdateChecker.isNewer("v0.5.0", "0.5.0"));
        assertFalse(UpdateChecker.isNewer("0.4.9", "0.5.0"));
        assertFalse(UpdateChecker.isNewer("0.5", "0.5.0"));
    }

    @Test
    void comparesNumericallyNotLexicographically() {
        assertTrue(UpdateChecker.compareVersions("1.2.10", "1.2.9") > 0);
        assertTrue(UpdateChecker.compareVersions("0.10.0", "0.9.0") > 0);
        assertEquals(0, UpdateChecker.compareVersions("v1.2.3", "1.2.3"));
        assertEquals(0, UpdateChecker.compareVersions("1.2", "1.2.0"));
        assertEquals(0, UpdateChecker.compareVersions(null, "0.0.0"));
    }
}
