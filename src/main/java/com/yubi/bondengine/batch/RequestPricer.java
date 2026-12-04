package com.yubi.bondengine.batch;

import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.pricing.BondPricer;
import com.yubi.bondengine.pricing.PricingConventions;
import com.yubi.bondengine.pricing.YieldSolver;
import com.yubi.bondengine.schedule.ScheduleProvider;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class RequestPricer {

    private final ScheduleProvider schedules;
    private final YieldSolver solver;
    private final Map<PricingConventions, BondPricer> pricers = new ConcurrentHashMap<>();

    public RequestPricer(ScheduleProvider schedules) {
        this(schedules, new YieldSolver());
    }

    public RequestPricer(ScheduleProvider schedules, YieldSolver solver) {
        this.schedules = Objects.requireNonNull(schedules, "schedules");
        this.solver = Objects.requireNonNull(solver, "solver");
    }

    public PricingResult price(PricingRequest request) {
        Objects.requireNonNull(request, "request");
        BondPricer pricer = pricers.computeIfAbsent(request.conventions(),
                conventions -> new BondPricer(conventions, schedules, solver));
        return switch (request.operation()) {
            case PRICE -> pricer.priceFromYield(request.bond(), request.settlementDate(), request.value());
            case YIELD -> pricer.priceFromCleanPrice(request.bond(), request.settlementDate(), request.value(),
                    request.priceBasis());
        };
    }

    public ScheduleProvider schedules() {
        return schedules;
    }
}
