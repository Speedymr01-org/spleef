package com.Speedymr01.spleef.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpleefGameTest {

    @Test
    void resolveCountdown_defaultsForNonPositiveValues() {
        assertEquals(5, SpleefGame.resolveCountdownSeconds(0));
        assertEquals(5, SpleefGame.resolveCountdownSeconds(-10));
    }

    @Test
    void resolveCountdown_usesConfiguredValue() {
        assertEquals(3, SpleefGame.resolveCountdownSeconds(3));
        assertEquals(10, SpleefGame.resolveCountdownSeconds(10));
    }

    @Test
    void resolveCountdown_clampsToMaximum() {
        assertEquals(60, SpleefGame.resolveCountdownSeconds(61));
        assertEquals(60, SpleefGame.resolveCountdownSeconds(9999));
    }
}
