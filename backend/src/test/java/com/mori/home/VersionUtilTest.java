package com.mori.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VersionUtilTest {

    @Test
    void comparesNumericallyNotAlphabetically() {
        assertTrue(VersionUtil.compare("1.10.0", "1.9.0") > 0);
        assertTrue(VersionUtil.compare("1.2.3", "1.2.10") < 0);
    }

    @Test
    void missingSegmentsCountAsZero() {
        assertEquals(0, VersionUtil.compare("1.5", "1.5.0"));
        assertTrue(VersionUtil.compare("2", "1.9.9") > 0);
    }

    @Test
    void ignoresBuildSuffixes() {
        assertEquals(0, VersionUtil.compare("1.2.3-beta", "1.2.3"));
    }
}
