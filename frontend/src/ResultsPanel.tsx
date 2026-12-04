import { percent, roundDecimal } from "./decimal";
import type { PricingResponse } from "./types";

interface Metric {
  label: string;
  value: string;
  shown: string;
  unit?: string;
}

function metrics(result: PricingResponse): Metric[] {
  const decimal = (label: string, value: string, places: number, unit?: string): Metric => ({
    label,
    value,
    shown: roundDecimal(value, places),
    unit,
  });
  return [
    decimal("Clean price", result.cleanPricePer100, 6, "per 100"),
    decimal("Dirty price", result.dirtyPricePer100, 6, "per 100"),
    decimal("Accrued interest", result.accruedPer100, 6, "per 100"),
    { label: "Yield to maturity", value: result.yieldToMaturity, shown: percent(result.yieldToMaturity, 6), unit: "%" },
    decimal("Macaulay duration", result.macaulayDuration, 6, "years"),
    decimal("Modified duration", result.modifiedDuration, 6),
    decimal("Convexity", result.convexity, 6),
    decimal("DV01", result.dv01Per100, 8, "per 100"),
  ];
}

export function ResultsPanel({ result }: { result: PricingResponse }) {
  return (
    <div className="panel">
      <h2>Results</h2>
      <dl className="metrics">
        {metrics(result).map((metric) => (
          <div key={metric.label} className="metric" title={`${metric.label}: ${metric.value}`}>
            <dt>{metric.label}</dt>
            <dd>
              <span className="value">{metric.shown}</span>
              {metric.unit && <span className="unit"> {metric.unit}</span>}
            </dd>
          </div>
        ))}
      </dl>
      <p className="meta">
        Settles {result.settlementDate} · redeems {result.redemptionDate}
        {result.exCoupon && " · ex-coupon"}
        {result.solverIterations > 0 && ` · ${result.solverIterations} solver iterations`}
        {" · "}DV01 on face {roundDecimal(result.dv01, 8)} · hover a value for all 34 digits
      </p>
    </div>
  );
}
