package com.yubi.bondengine.batch;

import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.daycount.DayCountConventions;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.IndianCorporateBond;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.pricing.DiscountDateMode;
import com.yubi.bondengine.pricing.PriceBasis;
import com.yubi.bondengine.pricing.PricingConventions;
import com.yubi.bondengine.time.Frequency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class SampleRequests {

    private SampleRequests() {
    }

    static List<Bond> bonds(int count, long seed) {
        Random random = new Random(seed);
        List<Bond> bonds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            bonds.add(bond(random));
        }
        return bonds;
    }

    static List<PricingRequest> requests(int count, int distinctBonds, long seed) {
        Random random = new Random(seed);
        List<Bond> bonds = bonds(distinctBonds, seed + 1);
        List<PricingRequest> requests = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Bond bond = bonds.get(random.nextInt(bonds.size()));
            long life = bond.maturityDate().toEpochDay() - bond.issueDate().toEpochDay();
            LocalDate settlement = bond.issueDate().plusDays((long) (random.nextDouble() * (life - 1)));
            PricingConventions conventions = random.nextInt(4) == 0
                    ? PricingConventions.DEFAULT.withDiscountDateMode(DiscountDateMode.ACTUAL_PAYMENT)
                    : PricingConventions.DEFAULT;
            boolean yieldRequest = random.nextBoolean();
            BigDecimal value = yieldRequest
                    ? BigDecimal.valueOf(80 + random.nextInt(4000) / 100.0)
                    : BigDecimal.valueOf(random.nextInt(1500) - 100, 4);
            requests.add(new PricingRequest(
                    yieldRequest ? PricingRequest.Operation.YIELD : PricingRequest.Operation.PRICE,
                    bond, settlement, value, PriceBasis.PER_100, conventions));
        }
        return requests;
    }

    private static Bond bond(Random random) {
        LocalDate issue = LocalDate.of(2015, 1, 1).plusDays(random.nextInt(3650));
        LocalDate maturity = issue.plusMonths(6 + random.nextInt(360)).plusDays(random.nextInt(3) == 0 ? random.nextInt(60) : 0);
        BigDecimal coupon = BigDecimal.valueOf(random.nextInt(1500), 4);
        if (random.nextInt(3) == 0) {
            return IndianCorporateBond.of(new BigDecimal("1000000"), coupon, issue, maturity);
        }
        return Bond.builder()
                .faceValue(random.nextBoolean() ? "100" : "1000")
                .couponRate(coupon)
                .frequency(Frequency.values()[random.nextInt(Frequency.values().length)])
                .dayCount(DayCountConventions.all().get(random.nextInt(DayCountConventions.all().size())))
                .stubConvention(StubConvention.values()[random.nextInt(StubConvention.values().length)])
                .businessDayConvention(BusinessDayConvention.values()[random.nextInt(BusinessDayConvention.values().length)])
                .endOfMonth(random.nextBoolean())
                .exCouponBusinessDays(random.nextInt(4) == 0 ? 7 : 0)
                .issueDate(issue)
                .maturityDate(maturity)
                .build();
    }
}
