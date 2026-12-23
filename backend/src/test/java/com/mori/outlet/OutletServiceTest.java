package com.mori.outlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OutletServiceTest {

    private static Outlet outletAt(String lat, String lng) {
        Outlet o = new Outlet();
        o.setLatitude(new BigDecimal(lat));
        o.setLongitude(new BigDecimal(lng));
        return o;
    }

    @Test
    void distanceToSamePointIsZero() {
        assertEquals(0.0, OutletService.distanceKm(11.5564, 104.9282, outletAt("11.556400", "104.928200")), 0.001);
    }

    @Test
    void distanceBetweenTwoPhnomPenhOutletsIsUnderAKilometre() {
        double km = OutletService.distanceKm(11.5564, 104.9282, outletAt("11.562500", "104.931400"));
        assertTrue(km > 0.5 && km < 1.0, "unexpected distance " + km);
    }
}
