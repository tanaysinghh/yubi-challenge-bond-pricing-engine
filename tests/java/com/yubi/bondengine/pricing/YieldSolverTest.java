package com.yubi.bondengine.pricing;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.numeric.Precision;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class YieldSolverTest {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final YieldSolver solver = new YieldSolver();
    private final BondPricer pricer = new BondPricer();

    private static PriceFunction reciprocal(boolean honestDerivative, boolean wrongSignDerivative) {
        return new PriceFunction() {
            @Override
            public PriceSensitivity evaluate(BigDecimal yield) {
                BigDecimal base = BigDecimal.ONE.add(yield);
                BigDecimal price = Precision.divide(HUNDRED, base);
                BigDecimal slope = Precision.divide(price, base).negate();
                BigDecimal reported = honestDerivative ? slope : wrongSignDerivative ? slope.negate() : BigDecimal.ZERO;
                return new PriceSensitivity(price, reported, BigDecimal.ZERO, BigDecimal.ZERO);
            }

            @Override
            public BigDecimal minimumYield() {
                return BigDecimal.ONE.negate();
            }
        };
    }

    private static Bond tenYearSixPercent() {
        return Bond.builder()
                .faceValue("100")
                .couponRate("0.06")
                .frequency(Frequency.SEMI_ANNUAL)
                .issueDate(LocalDate.of(2025, 1, 15))
                .maturityDate(LocalDate.of(2035, 1, 15))
                .build();
    }

    @Test
    void newtonConvergesQuadraticallyForATypicalBond() {
        YieldSolution solution = pricer.solveYield(tenYearSixPercent(), LocalDate.of(2025, 4, 2), new BigDecimal("95"));

        assertThat(solution.iterations()).isLessThanOrEqualTo(6);
        assertThat(solution.bisectionSteps()).isZero();
        assertThat(solution.newtonSteps()).isEqualTo(solution.iterations());
    }

    @Test
    void newtonWithExactDerivativeSolvesTheReciprocal() {
        YieldSolution solution = solver.solve(reciprocal(true, false), new BigDecimal("80"), new BigDecimal("0.1"));

        assertThat(solution.yield()).isCloseTo(new BigDecimal("0.25"), within(new BigDecimal("1e-20")));
        assertThat(solution.bisectionSteps()).isZero();
    }

    @Test
    void zeroDerivativeFallsBackToBisection() {
        YieldSolution solution = solver.solve(reciprocal(false, false), new BigDecimal("80"), new BigDecimal("0.1"));

        assertThat(solution.yield()).isCloseTo(new BigDecimal("0.25"), within(new BigDecimal("1e-19")));
        assertThat(solution.newtonSteps()).isZero();
        assertThat(solution.bisectionSteps()).isGreaterThan(50);
    }

    @Test
    void newtonStepLeavingTheBracketFallsBackToBisection() {
        YieldSolution solution = solver.solve(reciprocal(false, true), new BigDecimal("80"), new BigDecimal("0.1"));

        assertThat(solution.yield()).isCloseTo(new BigDecimal("0.25"), within(new BigDecimal("1e-19")));
        assertThat(solution.bisectionSteps()).isPositive();
    }

    @Test
    void extremePriceOvershootsNewtonAndIsRescuedByBisection() {
        Bond bond = Bond.builder()
                .faceValue("100")
                .couponRate("0.05")
                .frequency(Frequency.ANNUAL)
                .issueDate(LocalDate.of(2025, 1, 15))
                .maturityDate(LocalDate.of(2055, 1, 15))
                .build();
        LocalDate settlement = LocalDate.of(2025, 1, 15);
        BigDecimal cleanAtMinusFiftyPercent = pricer.priceFromYield(bond, settlement, new BigDecimal("-0.5")).cleanPrice();

        YieldSolution solution = pricer.solveYield(bond, settlement, cleanAtMinusFiftyPercent);

        assertThat(solution.yield()).isCloseTo(new BigDecimal("-0.5"), within(new BigDecimal("1e-18")));
        assertThat(solution.bisectionSteps()).isPositive();
        assertThat(solution.newtonSteps()).isPositive();
    }

    @Test
    void priceAboveTheAttainableRangeHasNoYield() {
        assertThatThrownBy(() -> pricer.solveYield(tenYearSixPercent(), LocalDate.of(2025, 4, 2), new BigDecimal("1e40")))
                .isInstanceOf(YieldNotFoundException.class)
                .hasMessageContaining("outside the attainable range");
    }

    @Test
    void priceBelowTheAttainableRangeHasNoYield() {
        assertThatThrownBy(() -> pricer.solveYield(tenYearSixPercent(), LocalDate.of(2025, 4, 2), new BigDecimal("0.001")))
                .isInstanceOf(YieldNotFoundException.class)
                .hasMessageContaining("outside the attainable range");
    }

    @Test
    void nonPositiveDirtyPriceHasNoYield() {
        assertThatThrownBy(() -> pricer.solveYield(tenYearSixPercent(), LocalDate.of(2025, 4, 2), new BigDecimal("-50")))
                .isInstanceOf(YieldNotFoundException.class)
                .hasMessageContaining("non-positive price");
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new YieldSolver(BigDecimal.ZERO, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new YieldSolver(new BigDecimal("1e-10"), 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reportsNonConvergenceWhenTheIterationBudgetIsExhausted() {
        YieldSolver impatient = new YieldSolver(new BigDecimal("1e-30"), 3);

        assertThatThrownBy(() -> impatient.solve(reciprocal(false, false), new BigDecimal("80"), new BigDecimal("0.1")))
                .isInstanceOf(YieldNotFoundException.class)
                .hasMessageContaining("did not converge within 3 iterations");
    }
}
