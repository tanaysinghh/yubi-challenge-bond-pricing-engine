import argparse
import calendar
import csv
import datetime
import random
from fractions import Fraction
import sys

import QuantLib as ql

FREQUENCIES = {1: ql.Annual, 2: ql.Semiannual, 4: ql.Quarterly, 12: ql.Monthly}
FREQUENCY_NAMES = {1: "ANNUAL", 2: "SEMI_ANNUAL", 4: "QUARTERLY", 12: "MONTHLY"}
DAY_COUNTS = ["30U/360", "30E/360", "ACT/360", "ACT/365F", "ACT/ACT ICMA"]
STUBS = ["SHORT_FIRST", "LONG_FIRST", "SHORT_LAST", "LONG_LAST"]
COLUMNS = [
    "id", "frequency", "dayCount", "issueDate", "maturityDate", "stubConvention", "endOfMonth",
    "couponRate", "settlementDate", "yield", "cleanPrice", "dirtyPrice", "accruedInterest",
    "yieldFromCleanPrice", "modifiedDuration", "convexity", "conventionDifference", "alignedCleanPrice",
    "alignedDirtyPrice", "alignedAccruedInterest", "alignedYieldFromCleanPrice", "alignedModifiedDuration",
    "alignedConvexity",
]
CALENDAR = ql.WeekendsOnly()
FACE = 100.0


def to_ql(date):
    return ql.Date(date.day, date.month, date.year)


def month_end(date):
    return date.replace(day=calendar.monthrange(date.year, date.month)[1])


def add_months(date, months):
    month = date.month - 1 + months
    year = date.year + month // 12
    month = month % 12 + 1
    return date.replace(year=year, month=month, day=min(date.day, calendar.monthrange(year, month)[1]))


def day_counter(name, eom_in_effect):
    if name == "30U/360":
        return ql.Thirty360(ql.Thirty360.USA) if eom_in_effect else ql.Thirty360(ql.Thirty360.BondBasis)
    if name == "30E/360":
        return ql.Thirty360(ql.Thirty360.European)
    if name == "ACT/360":
        return ql.Actual360()
    if name == "ACT/365F":
        return ql.Actual365Fixed()
    return ql.ActualActual(ql.ActualActual.ISMA)


def yield_day_counter(name, eom_in_effect):
    if name in ("30U/360", "30E/360"):
        return day_counter(name, eom_in_effect)
    return ql.ActualActual(ql.ActualActual.ISMA)


def schedule(issue, maturity, frequency, stub, eom):
    tenor = ql.Period(FREQUENCIES[frequency])
    first = stub.endswith("FIRST")
    rule = ql.DateGeneration.Backward if first else ql.DateGeneration.Forward
    base = ql.Schedule(to_ql(issue), to_ql(maturity), tenor, CALENDAR, ql.Unadjusted, ql.Unadjusted, rule, eom)
    dates = list(base)
    if not stub.startswith("LONG") or len(dates) < 3:
        return base
    if first and not base.isRegular(1):
        return ql.Schedule(to_ql(issue), to_ql(maturity), tenor, CALENDAR, ql.Unadjusted, ql.Unadjusted,
                           rule, eom, dates[2], ql.Date())
    if not first and not base.isRegular(len(dates) - 1):
        return ql.Schedule(to_ql(issue), to_ql(maturity), tenor, CALENDAR, ql.Unadjusted, ql.Unadjusted,
                           rule, eom, ql.Date(), dates[-3])
    return base


def cycle_date(anchor, frequency, offset, eom_in_effect):
    rolled = add_months(anchor.replace(day=1), 12 // frequency * offset)
    last = calendar.monthrange(rolled.year, rolled.month)[1]
    return rolled.replace(day=last if eom_in_effect else min(anchor.day, last))


def cycle_index(anchor, frequency, date, eom_in_effect):
    months = (date.year - anchor.year) * 12 + date.month - anchor.month
    index = months // (12 // frequency) + 1
    while cycle_date(anchor, frequency, index, eom_in_effect) > date:
        index -= 1
    return index

def to_date(date):
    return datetime.date(date.year(), date.month(), date.dayOfMonth())


def cycle_pieces(start, end, frequency, anchor, eom_in_effect):
    pieces = []
    j = cycle_index(anchor, frequency, start, eom_in_effect)
    while True:
        cycle_start = cycle_date(anchor, frequency, j, eom_in_effect)
        cycle_end = cycle_date(anchor, frequency, j + 1, eom_in_effect)
        low, high = max(start, cycle_start), min(end, cycle_end)
        if high > low:
            pieces.append((low, high, cycle_start, cycle_end))
        if cycle_end >= end:
            return pieces
        j += 1


def cycle_aligned_bond(sched, coupon, day_count, issue, frequency, anchor, eom_in_effect):
    dates = [to_date(d) for d in sched]
    counter = day_counter(day_count, eom_in_effect)
    leg = ql.Leg()
    for start, end in zip(dates, dates[1:]):
        pieces = cycle_pieces(start, end, frequency, anchor, eom_in_effect)
        if day_count != "ACT/ACT ICMA" or len(pieces) == 1:
            reference = pieces[0][2:] if len(pieces) == 1 else (start, end)
            pieces = [(start, end) + reference]
        for low, high, reference_start, reference_end in pieces:
            leg.append(ql.FixedRateCoupon(to_ql(end), FACE, coupon, counter, to_ql(low), to_ql(high),
                                          to_ql(reference_start), to_ql(reference_end)))
    return ql.Bond(0, CALENDAR, to_ql(issue), leg)


def coupon_periods(start, end, day_count, frequency, anchor, eom_in_effect):
    pieces = cycle_pieces(start, end, frequency, anchor, eom_in_effect)
    if day_count in ("30U/360", "30E/360"):
        if len(pieces) == 1 and pieces[0][2:] == (start, end):
            return Fraction(1)
        return Fraction(day_counter(day_count, eom_in_effect).dayCount(to_ql(start), to_ql(end)) * frequency, 360)
    isma = ql.ActualActual(ql.ActualActual.ISMA)
    return sum(isma.yearFraction(to_ql(low), to_ql(high), to_ql(cycle_start), to_ql(cycle_end)) * frequency
               for low, high, cycle_start, cycle_end in pieces)


def cycle_times(sched, day_count, frequency, anchor, eom_in_effect, settlement):
    dates = [to_date(d) for d in sched]
    start = max(d for d in dates if d <= settlement)
    end = min(d for d in dates if d > settlement)
    if day_count in ("30U/360", "30E/360"):
        counter = day_counter(day_count, eom_in_effect)
        days = lambda a, b: counter.dayCount(to_ql(a), to_ql(b))
        k = cycle_index(anchor, frequency, settlement, eom_in_effect)
        piece_start = max(start, cycle_date(anchor, frequency, k, eom_in_effect))
        piece_end = min(end, cycle_date(anchor, frequency, k + 1, eom_in_effect))
        remaining = 1 - Fraction(days(piece_start, settlement), days(piece_start, piece_end))
        t = (coupon_periods(piece_start, piece_end, day_count, frequency, anchor, eom_in_effect) * remaining
             + (coupon_periods(piece_end, end, day_count, frequency, anchor, eom_in_effect) if end > piece_end else 0))
    else:
        t = coupon_periods(settlement, end, day_count, frequency, anchor, eom_in_effect)
    times = {end: t}
    for a, b in zip(dates, dates[1:]):
        if a >= end:
            t += coupon_periods(a, b, day_count, frequency, anchor, eom_in_effect)
            times[b] = t
    return times


def priced_on_times(bond, times, yld, frequency, settlement):
    flows = {}
    for cash_flow in bond.cashflows():
        if cash_flow.date() > settlement:
            date = to_date(cash_flow.date())
            flows[date] = flows.get(date, 0.0) + cash_flow.amount()
    v = 1.0 / (1.0 + yld / frequency)
    t = {date: float(times[date]) for date in flows}
    dirty = sum(amount * v ** t[date] for date, amount in flows.items())
    duration = sum(amount * t[date] / frequency * v ** (t[date] + 1) for date, amount in flows.items()) / dirty
    convexity = sum(amount * t[date] * (t[date] + 1) / frequency ** 2 * v ** (t[date] + 2)
                    for date, amount in flows.items()) / dirty
    accrued = ql.BondFunctions.accruedAmount(bond, settlement)
    return dirty - accrued, dirty, accrued, yld, duration, convexity


def random_bond(rng):
    frequency = rng.choice(list(FREQUENCIES))
    day_count = rng.choice(DAY_COUNTS)
    stub = rng.choice(STUBS)
    issue = datetime.date(2010, 1, 1) + datetime.timedelta(days=rng.randrange(0, 9500))
    months = rng.randrange(1, 361)
    maturity = add_months(issue, months)
    if rng.random() < 0.5:
        maturity += datetime.timedelta(days=rng.randrange(1, 12 // frequency * 30))
    eom = rng.random() < 0.25
    if eom:
        if stub.endswith("FIRST"):
            maturity = month_end(maturity)
        else:
            issue = month_end(issue)
    if maturity <= issue + datetime.timedelta(days=1):
        maturity = issue + datetime.timedelta(days=30)
    coupon = 0.0 if rng.random() < 0.05 else round(rng.uniform(0.001, 0.15), 4)
    return frequency, day_count, stub, eom, issue, maturity, coupon


def price(row_id, rng):
    frequency, day_count, stub, eom, issue, maturity, coupon = random_bond(rng)
    anchor = maturity if stub.endswith("FIRST") else issue
    eom_in_effect = eom and anchor == month_end(anchor)
    sched = schedule(issue, maturity, frequency, stub, eom)
    issue_ql = to_ql(issue)
    settlement = issue_ql + rng.randrange(0, sched.dates()[-1] - issue_ql)
    yld = round(rng.uniform(-0.01, 0.30), 6)
    ql.Settings.instance().evaluationDate = settlement
    bond = ql.FixedRateBond(0, FACE, sched, [coupon], day_counter(day_count, eom_in_effect), ql.Unadjusted, FACE,
                            issue_ql)
    ydc = yield_day_counter(day_count, eom_in_effect)
    qfreq = FREQUENCIES[frequency]
    clean = ql.BondFunctions.cleanPrice(bond, yld, ydc, ql.Compounded, qfreq, settlement)
    dirty = bond.dirtyPrice(yld, ydc, ql.Compounded, qfreq, settlement)
    accrued = ql.BondFunctions.accruedAmount(bond, settlement)
    modified = ql.BondFunctions.duration(bond, yld, ydc, ql.Compounded, qfreq, ql.Duration.Modified, settlement)
    convexity = ql.BondFunctions.convexity(bond, yld, ydc, ql.Compounded, qfreq, settlement)
    solved = ql.BondFunctions.bondYield(bond, ql.BondPrice(clean, ql.BondPrice.Clean), ydc, ql.Compounded,
                                        qfreq, settlement, 1.0e-15, 1000, 0.05)
    quantlib = (clean, dirty, accrued, solved, modified, convexity)
    aligned_bond = cycle_aligned_bond(sched, coupon, day_count, issue, frequency, anchor, eom_in_effect)
    times = cycle_times(sched, day_count, frequency, anchor, eom_in_effect, to_date(settlement))
    aligned = priced_on_times(aligned_bond, times, yld, frequency, settlement)
    differs = abs(aligned[1] - dirty) > 1e-9 or abs(aligned[2] - accrued) > 1e-9
    if not differs:
        aligned = quantlib
    difference = ""
    if differs:
        difference = "THIRTY_360_WHOLE_PERIODS" if day_count in ("30U/360", "30E/360") else "ICMA_NOTIONAL_PERIODS"
    return {
        "id": f"Q{row_id:03d}",
        "frequency": FREQUENCY_NAMES[frequency],
        "dayCount": day_count,
        "issueDate": issue.isoformat(),
        "maturityDate": maturity.isoformat(),
        "stubConvention": stub,
        "endOfMonth": str(eom).lower(),
        "couponRate": f"{coupon:.4f}",
        "settlementDate": to_date(settlement).isoformat(),
        "yield": f"{yld:.6f}",
        "cleanPrice": repr(clean),
        "dirtyPrice": repr(dirty),
        "accruedInterest": repr(accrued),
        "yieldFromCleanPrice": repr(solved),
        "modifiedDuration": repr(modified),
        "convexity": repr(convexity),
        "conventionDifference": difference,
        "alignedCleanPrice": repr(aligned[0]),
        "alignedDirtyPrice": repr(aligned[1]),
        "alignedAccruedInterest": repr(aligned[2]),
        "alignedYieldFromCleanPrice": repr(aligned[3]),
        "alignedModifiedDuration": repr(aligned[4]),
        "alignedConvexity": repr(aligned[5]),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=500)
    parser.add_argument("--seed", type=int, default=20261206)
    parser.add_argument("--output", default="tests/resources/quantlib/reference.csv")
    args = parser.parse_args()
    rng = random.Random(args.seed)
    differences = {}
    with open(args.output, "w", newline="", encoding="utf-8") as out:
        writer = csv.DictWriter(out, fieldnames=COLUMNS, lineterminator="\n")
        writer.writeheader()
        for row_id in range(1, args.count + 1):
            row = price(row_id, rng)
            if row["conventionDifference"]:
                differences[row["conventionDifference"]] = differences.get(row["conventionDifference"], 0) + 1
            writer.writerow(row)
    print(f"QuantLib {ql.__version__}: wrote {args.count} bonds to {args.output} (seed {args.seed}); "
          f"aligned convention differences: {differences}", file=sys.stderr)


if __name__ == "__main__":
    main()
