package com.mori.outlet;

import com.mori.outlet.OutletDtos.OutletDto;
import com.mori.outlet.OutletDtos.TableDto;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/outlets")
public class OutletController {

    private final OutletService outletService;

    public OutletController(OutletService outletService) {
        this.outletService = outletService;
    }

    @GetMapping
    public List<OutletDto> list(@RequestParam(required = false) Double lat,
                                @RequestParam(required = false) Double lng) {
        return outletService.list(lat, lng);
    }

    @GetMapping("/{id}")
    public OutletDto get(@PathVariable UUID id, @RequestParam(required = false) Double lat,
                         @RequestParam(required = false) Double lng) {
        return outletService.get(id, lat, lng);
    }

    /** Self Order: resolve the QR token printed on a table to its outlet. */
    @GetMapping("/tables/{qrToken}")
    public TableDto table(@PathVariable String qrToken) {
        return outletService.resolveTable(qrToken);
    }
}
