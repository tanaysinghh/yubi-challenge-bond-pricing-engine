package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.BatchRequestDto;
import com.yubi.bondengine.api.dto.BatchResponseDto;
import com.yubi.bondengine.api.dto.ConventionsDto;
import com.yubi.bondengine.api.dto.PriceRequestDto;
import com.yubi.bondengine.api.dto.PricingResponseDto;
import com.yubi.bondengine.api.dto.YieldRequestDto;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
public class PricingController {

    private static final ConventionsDto CONVENTIONS = ConventionCatalog.describe();

    private final PricingService service;

    public PricingController(PricingService service) {
        this.service = service;
    }

    @PostMapping(path = "/price", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PricingResponseDto price(@Valid @RequestBody PriceRequestDto request) {
        return service.price(request.asItem(), true);
    }

    @PostMapping(path = "/yield", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PricingResponseDto yield(@Valid @RequestBody YieldRequestDto request) {
        return service.price(request.asItem(), true);
    }

    @PostMapping(path = "/batch", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BatchResponseDto batch(@Valid @RequestBody BatchRequestDto request) {
        return service.batch(request.items());
    }

    @GetMapping("/conventions")
    public ConventionsDto conventions() {
        return CONVENTIONS;
    }
}
