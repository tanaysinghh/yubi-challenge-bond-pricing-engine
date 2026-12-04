package com.yubi.bondengine.cli;

import com.yubi.bondengine.api.RequestValidationException;
import com.yubi.bondengine.api.dto.BatchItemDto;
import com.yubi.bondengine.api.dto.BondTermsDto;
import com.yubi.bondengine.api.dto.PricingOptionsDto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class BatchCsv {

    public static final List<String> COLUMNS = List.of(
            "id", "operation", "preset", "faceValue", "couponRate", "frequency", "dayCount", "calendar",
            "issueDate", "maturityDate", "settlementDate", "tradeDate", "yield", "cleanPrice", "priceBasis",
            "couponBusinessDayConvention", "maturityBusinessDayConvention", "endOfMonth", "stubConvention",
            "settlementLagDays", "exCouponDays", "exCouponDayType", "accrueToAdjustedMaturity",
            "discountDateMode", "simpleInterestInFinalPeriod");

    private BatchCsv() {
    }

    public static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"' && field.isEmpty()) {
                quoted = true;
            } else if (c == ',') {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        if (quoted) {
            throw new RequestValidationException("row", "unterminated quoted field");
        }
        fields.add(field.toString());
        return fields;
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        return needsQuotes ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }

    public static BatchItemDto toItem(Map<String, String> row) {
        BondTermsDto bond = new BondTermsDto(
                text(row, "preset"),
                text(row, "faceValue"),
                text(row, "couponRate"),
                text(row, "issueDate"),
                text(row, "maturityDate"),
                text(row, "frequency"),
                text(row, "dayCount"),
                text(row, "calendar"),
                text(row, "couponBusinessDayConvention"),
                text(row, "maturityBusinessDayConvention"),
                bool(row, "endOfMonth"),
                text(row, "stubConvention"),
                integer(row, "settlementLagDays"),
                integer(row, "exCouponDays"),
                text(row, "exCouponDayType"),
                bool(row, "accrueToAdjustedMaturity"));
        String discountDateMode = text(row, "discountDateMode");
        Boolean simpleInterest = bool(row, "simpleInterestInFinalPeriod");
        PricingOptionsDto pricing = discountDateMode == null && simpleInterest == null
                ? null
                : new PricingOptionsDto(discountDateMode, simpleInterest);
        return new BatchItemDto(
                text(row, "id"),
                text(row, "operation"),
                bond,
                text(row, "settlementDate"),
                text(row, "tradeDate"),
                text(row, "yield"),
                text(row, "cleanPrice"),
                text(row, "priceBasis"),
                pricing);
    }

    private static String text(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static Boolean bool(Map<String, String> row, String column) {
        String value = text(row, column);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1" -> Boolean.TRUE;
            case "false", "no", "n", "0" -> Boolean.FALSE;
            default -> throw new RequestValidationException(column, "must be true or false");
        };
    }

    private static Integer integer(Map<String, String> row, String column) {
        String value = text(row, column);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException invalid) {
            throw new RequestValidationException(column, "must be a whole number");
        }
    }
}
