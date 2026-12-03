package com.yubi.bondengine.daycount;

public final class Actual360 extends ActualFixedDenominator {

    public Actual360() {
        super(360);
    }

    @Override
    public String name() {
        return "ACT/360";
    }
}
