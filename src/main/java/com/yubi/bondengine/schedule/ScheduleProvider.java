package com.yubi.bondengine.schedule;

import com.yubi.bondengine.domain.Bond;
import com.yubi.bondengine.domain.CashFlow;

import java.util.List;

@FunctionalInterface
public interface ScheduleProvider {

    List<CashFlow> scheduleFor(Bond bond);
}
