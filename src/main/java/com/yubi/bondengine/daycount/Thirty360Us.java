package com.yubi.bondengine.daycount;

public final class Thirty360Us extends AbstractThirty360 {

    @Override
    public String name() {
        return "30U/360";
    }

    @Override
    protected AdjustedDays adjustDays(AccrualPeriod period) {
        int startDay = period.start().getDayOfMonth();
        int endDay = period.end().getDayOfMonth();
        boolean endOfMonth = period.endOfMonthApplies();
        boolean startIsFebruaryEnd = isLastDayOfFebruary(period.start());

        if (endOfMonth && startIsFebruaryEnd && isLastDayOfFebruary(period.end())) {
            endDay = 30;
        }
        if (endOfMonth && startIsFebruaryEnd) {
            startDay = 30;
        }
        if (endDay == 31 && startDay >= 30) {
            endDay = 30;
        }
        if (startDay == 31) {
            startDay = 30;
        }
        return new AdjustedDays(startDay, endDay);
    }
}
