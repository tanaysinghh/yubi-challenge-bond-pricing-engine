package com.yubi.bondengine.daycount;

public final class Thirty360European extends AbstractThirty360 {

    @Override
    public String name() {
        return "30E/360";
    }

    @Override
    protected AdjustedDays adjustDays(AccrualPeriod period) {
        return new AdjustedDays(
                Math.min(period.start().getDayOfMonth(), 30),
                Math.min(period.end().getDayOfMonth(), 30));
    }
}
