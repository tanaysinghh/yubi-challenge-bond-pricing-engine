package com.yubi.bondengine.daycount;

public final class Actual365Fixed extends ActualFixedDenominator {

    public Actual365Fixed() {
        super(365);
    }

    @Override
    public String name() {
        return "ACT/365F";
    }
}
