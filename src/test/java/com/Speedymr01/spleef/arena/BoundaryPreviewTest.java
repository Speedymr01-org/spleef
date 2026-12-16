package com.Speedymr01.spleef.arena;

import org.bukkit.Particle;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the config parsing and bookkeeping of {@link BoundaryPreview} that does not need a
 * running server. The drawing itself is geometry, covered by {@link ArenaOutlineTest}.
 */
class BoundaryPreviewTest {

    @Test
    void resolveParticle_acceptsParticleNames() {
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("END_ROD"));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("end_rod"));
        assertEquals(Particle.HAPPY_VILLAGER, BoundaryPreview.resolveParticle("happy villager"));
        assertEquals(Particle.GLOW, BoundaryPreview.resolveParticle("  GLOW  "));
    }

    @Test
    void resolveParticle_fallsBackToEndRod() {
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle(null));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle(""));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("   "));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("NOT_A_PARTICLE"));
    }

    @Test
    void resolveParticle_skipsParticlesThatNeedExtraData() {
        // DUST needs a colour and BLOCK a block data value; drawing them as bare dots would
        // fail, so they fall back to a particle that works without data.
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("DUST"));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("dust"));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("BLOCK"));
        assertEquals(Particle.END_ROD, BoundaryPreview.resolveParticle("ITEM"));
    }

    @Test
    void clampSeconds_keepsValuesInsideTheSupportedRange() {
        assertEquals(1, BoundaryPreview.clampSeconds(-5));
        assertEquals(1, BoundaryPreview.clampSeconds(0));
        assertEquals(10, BoundaryPreview.clampSeconds(10));
        assertEquals(300, BoundaryPreview.clampSeconds(300));
        assertEquals(300, BoundaryPreview.clampSeconds(10000));
    }

    @Test
    void freshPreview_showsNothingAndStopsSafely() {
        BoundaryPreview preview = new BoundaryPreview(null);

        UUID id = UUID.randomUUID();
        assertFalse(preview.isShowing(id));
        assertFalse(preview.isShowing(null));

        preview.stop(id);
        preview.stop(null);
        preview.stopArena("missing");
        preview.stopAll();

        assertTrue(preview.isEnabled(), "the preview should default to on");
        assertEquals(10, preview.getShowSeconds(), "the default duration should be 10 seconds");
        assertEquals(Particle.END_ROD, preview.getParticle(), "the default particle should be END_ROD");
    }
}
