package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyCompat;

import org.junit.jupiter.api.Test;

/**
 * The Frequency Create version gate (CMP-01) is a pure string decision, so it is asserted here
 * rather than in a gametest — the whole point is that it runs <em>before</em> any of that mod's
 * classes are touched, which means it must be answerable with the mod absent. This suite runs
 * without it installed.
 *
 * <p>Exact versions are deliberate. A newer patch may change the extra data their client-side menu
 * constructor decodes, and no reflection can verify a wire format; a disabled picker is recoverable,
 * a desynced client is not. Widening this list requires a tested diff and a row in
 * {@code docs/COMPAT-VERSIONS.md}.
 */
class FrequencyGateTest {

    @Test
    void theTestedVersionIsAccepted() {
        assertTrue(FrequencyCompat.isSupportedVersion("0.2.1"));
    }

    @Test
    void buildSuffixesOfTheTestedVersionAreAccepted() {
        // Modrinth jars are commonly versioned "0.2.1+mc1.21.1".
        assertTrue(FrequencyCompat.isSupportedVersion("0.2.1+mc1.21.1"));
        assertTrue(FrequencyCompat.isSupportedVersion("0.2.1-beta"));
        assertTrue(FrequencyCompat.isSupportedVersion(" 0.2.1 "));
    }

    @Test
    void otherVersionsAreRejected() {
        // The version our old copied picker was written against: must not be assumed compatible.
        assertFalse(FrequencyCompat.isSupportedVersion("0.1.5"));
        assertFalse(FrequencyCompat.isSupportedVersion("0.1.6"));
        assertFalse(FrequencyCompat.isSupportedVersion("0.2.0"));
        // Newer: untested wire format.
        assertFalse(FrequencyCompat.isSupportedVersion("0.2.2"));
        assertFalse(FrequencyCompat.isSupportedVersion("0.3.0"));
        assertFalse(FrequencyCompat.isSupportedVersion("1.0.0"));
        // Partial / malformed strings must not match by prefix accident.
        assertFalse(FrequencyCompat.isSupportedVersion("0.2"));
        assertFalse(FrequencyCompat.isSupportedVersion("0.2.10"));
        assertFalse(FrequencyCompat.isSupportedVersion(""));
        assertFalse(FrequencyCompat.isSupportedVersion(null));
    }
}
