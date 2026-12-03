package com.yubi.bondengine.domain;

public enum StubConvention {
    SHORT_FIRST(true, false),
    LONG_FIRST(true, true),
    SHORT_LAST(false, false),
    LONG_LAST(false, true);

    private final boolean generatedBackwardFromMaturity;
    private final boolean mergesStubIntoAdjacentPeriod;

    StubConvention(boolean generatedBackwardFromMaturity, boolean mergesStubIntoAdjacentPeriod) {
        this.generatedBackwardFromMaturity = generatedBackwardFromMaturity;
        this.mergesStubIntoAdjacentPeriod = mergesStubIntoAdjacentPeriod;
    }

    public boolean generatedBackwardFromMaturity() {
        return generatedBackwardFromMaturity;
    }

    public boolean mergesStubIntoAdjacentPeriod() {
        return mergesStubIntoAdjacentPeriod;
    }
}
