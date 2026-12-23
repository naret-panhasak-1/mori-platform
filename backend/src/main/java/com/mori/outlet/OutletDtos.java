package com.mori.outlet;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public final class OutletDtos {

    private OutletDtos() {
    }

    public record OutletDto(UUID id, String name, String address, String city, String district,
                            BigDecimal latitude, BigDecimal longitude, String phone,
                            Map<String, Object> openingHours, String status, boolean pickupEnabled,
                            boolean selfOrderEnabled, int prepMinutes, Double distanceKm) {

        public static OutletDto from(Outlet o, Double distanceKm) {
            return new OutletDto(o.getId(), o.getName(), o.getAddress(), o.getCity(), o.getDistrict(),
                    o.getLatitude(), o.getLongitude(), o.getPhone(), o.getOpeningHours(),
                    o.getStatus().name(), o.isPickupEnabled(), o.isSelfOrderEnabled(), o.getPrepMinutes(),
                    distanceKm);
        }

        public OutletDto withDistance(Double km) {
            return new OutletDto(id, name, address, city, district, latitude, longitude, phone, openingHours,
                    status, pickupEnabled, selfOrderEnabled, prepMinutes, km);
        }
    }

    public record TableDto(UUID tableId, UUID outletId, String outletName, String label) {
    }
}
