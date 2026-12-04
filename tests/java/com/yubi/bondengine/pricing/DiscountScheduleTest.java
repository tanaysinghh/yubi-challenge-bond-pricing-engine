package com.yubi.bondengine.pricing;

import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import com.yubi.bondengine.time.Frequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DiscountScheduleTest {

    private static final CashFlowScheduleGenerator SCHEDULES = new CashFlowScheduleGenerator();
    private static final BigDecimal EXACT = new BigDecimal("1e-30");

    private static List<BigDecimal> periodsFromSettlement(Bond bond, LocalDate settlement) {
        return DiscountSchedule.of(bond, SCHEDULES.scheduleFor(bond), settlement, PricingConventions.DEFAULT)
                .periodsFromSettlement();
    }

    @Test
    void thirty360ShortFinalStubIsMeasuredIn30360DaysNotActualDays() {
        Bond bond = Bond.builder()
                .faceValue("100")
                .couponRate("0.06")
                .frequency(Frequency.SEMI_ANNUAL)
                .dayCount(DayCountConventions.byName("30U/360"))
                .issueDate(LocalDate.of(2024, 1, 15))
                .maturityDate(LocalDate.of(2026, 3, 15))
                .stubConvention(StubConvention.SHORT_LAST)
                .build();

        List<BigDecimal> periods = periodsFromSettlement(bond, LocalDate.of(2025, 1, 15));

        BigDecimal third = BigDecimal.ONE.divide(new BigDecimal(3), MathContext.DECIMAL128);
        assertThat(periods).hasSize(3);
        assertThat(periods.get(0)).isCloseTo(BigDecimal.ONE, within(EXACT));
        assertThat(periods.get(1)).isCloseTo(new BigDecimal(2), within(EXACT));
        assertThat(periods.get(2)).isCloseTo(new BigDecimal(2).add(third), within(EXACT));
    }

    @Test
    void thirty360StubWithZero30360DaysFallsBackToActualDaysAndStillPrices() {
        Bond bond = Bond.builder()
                .faceValue("1000")
                .couponRate("0.0725")
                .frequency(Frequency.ANNUAL)
                .dayCount(DayCountConventions.byName("30U/360"))
                .issueDate(LocalDate.of(2018, 1, 30))
                .maturityDate(LocalDate.of(2018, 1, 31))
                .endOfMonth(true)
                .stubConvention(StubConvention.SHORT_FIRST)
                .build();
        LocalDate settlement = LocalDate.of(2018, 1, 30);

        List<BigDecimal> periods = periodsFromSettlement(bond, settlement);

        assertThat(periods).hasSize(1);
        assertThat(periods.getFirst()).isPositive();
        assertThat(new BondPricer().priceFromYield(bond, settlement, BigDecimal.ZERO).dirtyPrice())
                .isEqualByComparingTo("1000");
    }

    @Test
    void settlementInsideALongFirstStubDiscountsOnlyTheRestOfItsNotionalPeriod() {
        Bond bond = Bond.builder()
                .faceValue("100")
                .couponRate("0.06")
                .frequency(Frequency.SEMI_ANNUAL)
                .dayCount(DayCountConventions.byName("ACT/365F"))
                .issueDate(LocalDate.of(2025, 2, 1))
                .maturityDate(LocalDate.of(2026, 7, 15))
                .stubConvention(StubConvention.LONG_FIRST)
                .build();

        List<BigDecimal> periods = periodsFromSettlement(bond, LocalDate.of(2025, 10, 15));

        assertThat(periods).hasSize(2);
        assertThat(periods.get(0)).isCloseTo(new BigDecimal("0.5"), within(EXACT));
        assertThat(periods.get(1)).isCloseTo(new BigDecimal("1.5"), within(EXACT));
    }
}
