package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.BatchItemDto;
import com.yubi.bondengine.api.dto.BondTermsDto;
import com.yubi.bondengine.api.dto.PricingOptionsDto;
import com.yubi.bondengine.batch.PricingRequest;
import com.yubi.bondengine.calendar.BusinessDayConvention;
import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.BondPreset;
import com.yubi.bondengine.domain.ExCouponDayType;
import com.yubi.bondengine.domain.StubConvention;
import com.yubi.bondengine.pricing.DiscountDateMode;
import com.yubi.bondengine.pricing.PriceBasis;
import com.yubi.bondengine.pricing.PricingConventions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public final class RequestMapper {

    public static final int MAX_TENOR_YEARS = 100;

    public PricingRequest toRequest(BatchItemDto item) {
        PricingRequest.Operation operation =
                ConventionParser.parseEnum(PricingRequest.Operation.class, "operation", item.operation());
        Bond bond = toBond(item.bond());
        LocalDate settlement = settlementDate(item, bond);
        BigDecimal value = switch (operation) {
            case PRICE -> required("yield", item.yield(), "is required for operation PRICE");
            case YIELD -> required("cleanPrice", item.cleanPrice(), "is required for operation YIELD");
        };
        PriceBasis basis = item.priceBasis() == null ? PriceBasis.PER_100
                : ConventionParser.parseEnum(PriceBasis.class, "priceBasis", item.priceBasis());
        return new PricingRequest(operation, bond, settlement, value, basis, conventions(item.pricing()));
    }

    public Bond toBond(BondTermsDto terms) {
        BondPreset preset = terms.preset() == null ? BondPreset.GENERIC
                : ConventionParser.parseEnum(BondPreset.class, "bond.preset", terms.preset());
        LocalDate issue = date("bond.issueDate", terms.issueDate());
        LocalDate maturity = date("bond.maturityDate", terms.maturityDate());
        if (maturity.isAfter(issue.plusYears(MAX_TENOR_YEARS))) {
            throw new RequestValidationException("bond.maturityDate",
                    "must be at most " + MAX_TENOR_YEARS + " years after the issue date");
        }
        Bond.Builder builder = preset.builder()
                .faceValue(decimal("bond.faceValue", terms.faceValue()))
                .couponRate(decimal("bond.couponRate", terms.couponRate()))
                .issueDate(issue)
                .maturityDate(maturity);
        if (terms.frequency() != null) {
            builder.frequency(ConventionParser.parseFrequency("bond.frequency", terms.frequency()));
        }
        if (terms.dayCount() != null) {
            builder.dayCount(ConventionParser.parseDayCount("bond.dayCount", terms.dayCount()));
        }
        if (terms.calendar() != null) {
            builder.calendar(ConventionParser.parseCalendar("bond.calendar", terms.calendar()));
        }
        if (terms.couponBusinessDayConvention() != null) {
            builder.couponBusinessDayConvention(ConventionParser.parseEnum(BusinessDayConvention.class,
                    "bond.couponBusinessDayConvention", terms.couponBusinessDayConvention()));
        }
        if (terms.maturityBusinessDayConvention() != null) {
            builder.maturityBusinessDayConvention(ConventionParser.parseEnum(BusinessDayConvention.class,
                    "bond.maturityBusinessDayConvention", terms.maturityBusinessDayConvention()));
        }
        if (terms.endOfMonth() != null) {
            builder.endOfMonth(terms.endOfMonth());
        }
        if (terms.stubConvention() != null) {
            builder.stubConvention(ConventionParser.parseEnum(StubConvention.class,
                    "bond.stubConvention", terms.stubConvention()));
        }
        if (terms.settlementLagDays() != null) {
            builder.settlementLagDays(terms.settlementLagDays());
        }
        if (terms.exCouponDays() != null) {
            builder.exCouponDays(terms.exCouponDays());
        }
        if (terms.exCouponDayType() != null) {
            builder.exCouponDayType(ConventionParser.parseEnum(ExCouponDayType.class,
                    "bond.exCouponDayType", terms.exCouponDayType()));
        }
        if (terms.accrueToAdjustedMaturity() != null) {
            builder.accrueToAdjustedMaturity(terms.accrueToAdjustedMaturity());
        }
        try {
            return builder.build();
        } catch (IllegalArgumentException invalid) {
            throw new InvalidBondTermsException(invalid.getMessage(), invalid);
        }
    }

    private static LocalDate settlementDate(BatchItemDto item, Bond bond) {
        boolean hasSettlement = item.settlementDate() != null;
        boolean hasTrade = item.tradeDate() != null;
        if (hasSettlement == hasTrade) {
            throw new RequestValidationException("settlementDate", "exactly one of settlementDate or tradeDate is required");
        }
        return hasSettlement
                ? date("settlementDate", item.settlementDate())
                : bond.settlementDate(date("tradeDate", item.tradeDate()));
    }

    private static PricingConventions conventions(PricingOptionsDto options) {
        PricingConventions conventions = PricingConventions.DEFAULT;
        if (options == null) {
            return conventions;
        }
        if (options.discountDateMode() != null) {
            conventions = conventions.withDiscountDateMode(ConventionParser.parseEnum(DiscountDateMode.class,
                    "pricing.discountDateMode", options.discountDateMode()));
        }
        if (options.simpleInterestInFinalPeriod() != null) {
            conventions = conventions.withSimpleInterestInFinalPeriod(options.simpleInterestInFinalPeriod());
        }
        return conventions;
    }

    private static BigDecimal required(String field, String value, String message) {
        if (value == null || value.isBlank()) {
            throw new RequestValidationException(field, message);
        }
        return decimal(field, value);
    }

    private static BigDecimal decimal(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new RequestValidationException(field, "must not be blank");
        }
        try {
            return new BigDecimal(value.strip());
        } catch (NumberFormatException invalid) {
            throw new RequestValidationException(field, "must be a decimal number");
        }
    }

    private static LocalDate date(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new RequestValidationException(field, "must not be blank");
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException invalid) {
            throw new RequestValidationException(field, "must be an ISO date (yyyy-MM-dd)");
        }
    }
}
