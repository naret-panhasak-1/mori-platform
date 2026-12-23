package com.mori.outlet;

import com.fasterxml.jackson.core.type.TypeReference;
import com.mori.common.AppException;
import com.mori.common.JsonCache;
import com.mori.outlet.OutletDtos.OutletDto;
import com.mori.outlet.OutletDtos.TableDto;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutletService {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private static final Duration TTL = Duration.ofMinutes(5);

    private final OutletRepository outlets;
    private final OutletTableRepository tables;
    private final JsonCache cache;

    public OutletService(OutletRepository outlets, OutletTableRepository tables, JsonCache cache) {
        this.outlets = outlets;
        this.tables = tables;
        this.cache = cache;
    }

    /** Active outlets; sorted by distance (nearest first) when coordinates are supplied. */
    @Transactional(readOnly = true)
    public List<OutletDto> list(Double lat, Double lng) {
        boolean located = lat != null && lng != null;
        // The outlet list is the same for everyone; distance is computed per request from the cached copy.
        List<OutletDto> base = cache.get(JsonCache.OUTLETS + "active", TTL, new TypeReference<List<OutletDto>>() { },
                () -> outlets.findByStatusOrderByNameAsc(OutletStatus.ACTIVE).stream()
                        .map(o -> OutletDto.from(o, null))
                        .toList());
        if (!located) {
            return base;
        }
        return base.stream()
                .map(o -> o.withDistance(distanceKm(lat, lng, o.latitude().doubleValue(), o.longitude().doubleValue())))
                .sorted(Comparator.comparing(OutletDto::distanceKm))
                .toList();
    }

    @Transactional(readOnly = true)
    public OutletDto get(UUID id, Double lat, Double lng) {
        Outlet outlet = outlets.findById(id)
                .filter(o -> o.getStatus() == OutletStatus.ACTIVE)
                .orElseThrow(() -> AppException.notFound("OUTLET_NOT_FOUND", "Outlet not found"));
        boolean located = lat != null && lng != null;
        return OutletDto.from(outlet, located ? distanceKm(lat, lng, outlet) : null);
    }

    /** Resolves a scanned table QR token to its outlet and table. */
    @Transactional(readOnly = true)
    public TableDto resolveTable(String qrToken) {
        OutletTable table = tables.findByQrToken(qrToken)
                .filter(OutletTable::isActive)
                .orElseThrow(() -> AppException.notFound("TABLE_NOT_FOUND", "This QR code is not valid"));
        Outlet outlet = outlets.findById(table.getOutletId())
                .filter(o -> o.getStatus() == OutletStatus.ACTIVE && o.isSelfOrderEnabled())
                .orElseThrow(() -> AppException.badRequest("SELF_ORDER_UNAVAILABLE",
                        "Self order is not available at this outlet"));
        return new TableDto(table.getId(), outlet.getId(), outlet.getName(), table.getLabel());
    }

    static double distanceKm(double lat, double lng, Outlet outlet) {
        return distanceKm(lat, lng, outlet.getLatitude().doubleValue(), outlet.getLongitude().doubleValue());
    }

    static double distanceKm(double lat, double lng, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat);
        double dLng = Math.toRadians(lng2 - lng);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double km = 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
        return Math.round(km * 100.0) / 100.0;
    }
}
