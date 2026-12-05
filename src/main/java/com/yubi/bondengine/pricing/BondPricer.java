package com.yubi.bondengine.pricing;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.PricingResult;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import com.yubi.bondengine.schedule.ScheduleProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public final class BondPricer {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final PricingConventions conventions;
    private final ScheduleProvider schedules;
    private final YieldSolver solver;

    public BondPricer() {
        this(PricingConventions.DEFAULT);
    }

    public BondPricer(PricingConventions conventions) {
        this(conventions, new CashFlowScheduleGenerator(), new YieldSolver());
    }

    public BondPricer(PricingConventions conventions, ScheduleProvider schedules, YieldSolver solver) {
        this.conventions = Objects.requireNonNull(conventions, "conventions");
        this.schedules = Objects.requireNonNull(schedules, "schedules");
        this.solver = Objects.requireNonNull(solver, "solver");
    }

    public PricingConventions conventions() {
        return conventions;
    }

    public DiscountSchedule discountSchedule(Bond bond, LocalDate settlementDate) {
        Objects.requireNonNull(bond, "bond");
        return DiscountSchedule.of(bond, schedules.scheduleFor(bond), settlementDate, conventions);
    }

    public BigDecimal accruedInterest(Bond bond, LocalDate settlementDate) {
        return discountSchedule(bond, settlementDate).accruedInterest();
    }

    public PricingResult priceFromYield(Bond bond, LocalDate settlementDate, BigDecimal yield) {
        Objects.requireNonNull(yield, "yield");
        return result(bond, discountSchedule(bond, settlementDate), yield, 0);
    }

    public PricingResult priceFromCleanPrice(Bond bond, LocalDate settlementDate, BigDecimal cleanPrice) {
        return priceFromCleanPrice(bond, settlementDate, cleanPrice, PriceBasis.PER_100);
    }

    public PricingResult priceFromCleanPrice(Bond bond, LocalDate settlementDate, BigDecimal cleanPrice,
                                             PriceBasis basis) {
        DiscountSchedule schedule = discountSchedule(bond, settlementDate);
        YieldSolution solution = solve(bond, schedule, cleanPrice, basis);
        return result(bond, schedule, solution.yield(), solution.iterations());
    }

    public YieldSolution solveYield(Bond bond, LocalDate settlementDate, BigDecimal cleanPrice) {
        return solveYield(bond, settlementDate, cleanPrice, PriceBasis.PER_100);
    }

    public YieldSolution solveYield(Bond bond, LocalDate settlementDate, BigDecimal cleanPrice, PriceBasis basis) {
        return solve(bond, discountSchedule(bond, settlementDate), cleanPrice, basis);
    }

    private YieldSolution solve(Bond bond, DiscountSchedule schedule, BigDecimal cleanPrice, PriceBasis basis) {
        Objects.requireNonNull(cleanPrice, "cleanPrice");
        Objects.requireNonNull(basis, "basis");
        BigDecimal cleanAmount = basis.toAmount(cleanPrice, bond.faceValue());
        BigDecimal dirtyTarget = cleanAmount.add(schedule.accruedInterest());
        if (dirtyTarget.signum() <= 0) {
            throw new YieldNotFoundException("No yield exists for a non-positive price: " + dirtyTarget);
        }
        return solver.solve(schedule, dirtyTarget, initialGuess(bond, schedule, dirtyTarget));
    }

    private PricingResult result(Bond bond, DiscountSchedule schedule, BigDecimal yield, int solverIterations) {
        PriceSensitivity sensitivity = schedule.evaluate(yield);
        BigDecimal dirty = sensitivity.price();
        BigDecimal accrued = schedule.accruedInterest();
        BigDecimal clean = dirty.subtract(accrued);
        BigDecimal face = bond.faceValue();
        BigDecimal dv01 = Precision.multiply(sensitivity.firstDerivative(), Precision.ONE_BASIS_POINT).negate();

        BigDecimal bump = conventions.effectiveMetricsBump();
        BigDecimal priceDown = schedule.price(Precision.subtract(yield, bump));
        BigDecimal priceUp = schedule.price(Precision.add(yield, bump));
        BigDecimal effectiveDuration = Precision.divide(Precision.subtract(priceDown, priceUp),
                Precision.multiply(Precision.multiply(TWO, bump), dirty));
        BigDecimal effectiveConvexity = Precision.divide(
                Precision.subtract(Precision.add(priceDown, priceUp), Precision.multiply(TWO, dirty)),
                Precision.multiply(Precision.multiply(bump, bump), dirty));

        return new PricingResult(
                schedule.settlementDate(),
                clean,
                dirty,
                accrued,
                PriceBasis.per100(clean, face),
                PriceBasis.per100(dirty, face),
                PriceBasis.per100(accrued, face),
                yield,
                Precision.divide(sensitivity.timeWeightedPresentValue(), dirty),
                Precision.divide(sensitivity.firstDerivative(), dirty).negate(),
                Precision.divide(sensitivity.secondDerivative(), dirty),
                dv01,
                PriceBasis.per100(dv01, face),
                effectiveDuration,
                effectiveConvexity,
                schedule.exCoupon(),
                schedule.cashFlows(),
                solverIterations);
    }

    private static BigDecimal initialGuess(Bond bond, DiscountSchedule schedule, BigDecimal dirtyPrice) {
        BigDecimal face = bond.faceValue();
        BigDecimal years = schedule.yearsToFinalCashFlow();
        BigDecimal annualCoupon = Precision.multiply(face, bond.couponRate());
        BigDecimal pullToPar = Precision.divide(Precision.subtract(face, dirtyPrice), years);
        BigDecimal averagePrice = Precision.divide(Precision.add(face, dirtyPrice), TWO);
        return Precision.divide(Precision.add(annualCoupon, pullToPar), averagePrice);
    }
}
