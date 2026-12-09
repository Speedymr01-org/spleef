package com.Speedymr01.spleef.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The polling interval published in the config is in minutes; the scheduler works in ticks.
 */
class UpdateCheckerPollingTest {

    @Test
    void tenMinutesIsTwelveThousandTicks() {
        assertEquals(12_000L, UpdateChecker.intervalTicks(10),
                "10 minutes * 60 seconds * 20 ticks");
    }

    @Test
    void defaultIntervalIsTenMinutes() {
        assertEquals(10, UpdateChecker.DEFAULT_INTERVAL_MINUTES);
        assertEquals(12_000L, UpdateChecker.intervalTicks(UpdateChecker.DEFAULT_INTERVAL_MINUTES));
    }

    @Test
    void oneMinuteIsTwelveHundredTicks() {
        assertEquals(1_200L, UpdateChecker.intervalTicks(1));
    }

    @Test
    void zeroAndNegativeDisablePolling() {
        assertEquals(0L, UpdateChecker.intervalTicks(0), "0 means startup only");
        assertEquals(0L, UpdateChecker.intervalTicks(-5));
    }

    @Test
    void longIntervalsDoNotOverflow() {
        // A day and a week must still fit in a long (and in the scheduler's long period).
        assertTrue(UpdateChecker.intervalTicks(1440) > 0L);
        assertTrue(UpdateChecker.intervalTicks(10_080) > 0L);
        assertEquals(10_080L * 1_200L, UpdateChecker.intervalTicks(10_080));
    }
}
