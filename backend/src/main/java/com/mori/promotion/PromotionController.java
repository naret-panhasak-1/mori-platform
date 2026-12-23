package com.mori.promotion;

import com.mori.promotion.PromotionDtos.PromotionDetailDto;
import com.mori.promotion.PromotionDtos.PromotionDto;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/promotions")
public class PromotionController {

    private final PromotionService promotionService;

    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @GetMapping
    public List<PromotionDto> list(@RequestParam(required = false) UUID outletId) {
        return promotionService.list(outletId);
    }

    @GetMapping("/{id}")
    public PromotionDetailDto get(@PathVariable UUID id) {
        return promotionService.get(id);
    }
}
