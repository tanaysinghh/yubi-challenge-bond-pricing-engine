package com.yubi.bondengine.domain;

public enum BondPreset {

    GENERIC("Generic ICMA-style defaults: semi-annual, ACT/ACT ICMA, weekend calendar, Following, "
            + "T+1, short first stub, no ex-coupon period") {
        @Override
        public Bond.Builder builder() {
            return Bond.builder();
        }
    },

    INDIAN_CORPORATE("SEBI conventions (CIR/IMD/DF-1/122/2016): annual, ACT/ACT SEBI, NSE calendar, "
            + "Following for coupons, Preceding for redemption with accrual to it, T+1, "
            + "record date 15 calendar days before each coupon") {
        @Override
        public Bond.Builder builder() {
            return IndianCorporateBond.builder();
        }
    };

    private final String description;

    BondPreset(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    public abstract Bond.Builder builder();
}
