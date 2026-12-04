import { useEffect, useState, type FormEvent, type ReactElement } from "react";
import { ApiProblem, fetchConventions, priceCurve, priceFromYield, yieldFromPrice } from "./api";
import { CashFlowTable } from "./CashFlowTable";
import { shiftDecimal } from "./decimal";
import { PriceYieldChart } from "./PriceYieldChart";
import { ResultsPanel } from "./ResultsPanel";
import type { BondTerms, Conventions, CurvePoint, PricingResponse, Problem } from "./types";

type Mode = "price" | "yield";

interface FormState {
  preset: string;
  faceValue: string;
  couponPct: string;
  frequency: string;
  dayCount: string;
  issueDate: string;
  maturityDate: string;
  settlementDate: string;
  mode: Mode;
  yieldPct: string;
  cleanPrice: string;
}

type FieldKey = keyof FormState;

const INITIAL_FORM: FormState = {
  preset: "INDIAN_CORPORATE",
  faceValue: "100",
  couponPct: "7.25",
  frequency: "ANNUAL",
  dayCount: "ACT/ACT SEBI",
  issueDate: "2024-03-15",
  maturityDate: "2029-03-15",
  settlementDate: "2025-06-10",
  mode: "price",
  yieldPct: "7.10",
  cleanPrice: "100",
};

const PRESET_LABELS: Record<string, string> = {
  INDIAN_CORPORATE: "IndianCorporateBond (SEBI)",
  GENERIC: "Generic (ICMA)",
};

const API_FIELDS: Record<string, FieldKey> = {
  "bond.preset": "preset",
  "bond.faceValue": "faceValue",
  "bond.couponRate": "couponPct",
  "bond.frequency": "frequency",
  "bond.dayCount": "dayCount",
  "bond.issueDate": "issueDate",
  "bond.maturityDate": "maturityDate",
  settlementDate: "settlementDate",
  yield: "yieldPct",
  cleanPrice: "cleanPrice",
};

const PERCENT_FIELDS: FieldKey[] = ["couponPct", "yieldPct"];

const CURVE_HALF_WIDTH_BP = 300;
const CURVE_STEP_BP = 15;

function fraction(percentText: string): string {
  return shiftDecimal(percentText, -2) ?? percentText;
}

function bondTerms(form: FormState): BondTerms {
  return {
    preset: form.preset,
    faceValue: form.faceValue,
    couponRate: fraction(form.couponPct),
    issueDate: form.issueDate,
    maturityDate: form.maturityDate,
    frequency: form.frequency,
    dayCount: form.dayCount,
  };
}

function curveYields(yieldToMaturity: string): string[] {
  const centre = Math.round(Number(yieldToMaturity) * 10000);
  const yields: string[] = [];
  for (let bp = centre - CURVE_HALF_WIDTH_BP; bp <= centre + CURVE_HALF_WIDTH_BP; bp += CURVE_STEP_BP) {
    if (bp > -9900 && bp <= 100000) {
      yields.push(shiftDecimal(String(bp), -4)!);
    }
  }
  return yields;
}

function fieldErrors(problem: Problem, form: FormState): Partial<Record<FieldKey, string>> {
  const found: Partial<Record<FieldKey, string>> = {};
  const add = (field: string | undefined, message: string) => {
    const key = field ? API_FIELDS[field] : undefined;
    if (key && !found[key]) {
      found[key] = PERCENT_FIELDS.includes(key) ? `${message} (sent as ${fraction(String(form[key]))})` : message;
    }
  };
  problem.errors?.forEach((error) => add(error.field, error.message));
  if (problem.field) {
    add(problem.field, problem.supported ? `Supported: ${problem.supported.join(", ")}` : problem.title);
  }
  return found;
}

export function App() {
  const [conventions, setConventions] = useState<Conventions | null>(null);
  const [form, setForm] = useState<FormState>(INITIAL_FORM);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [errors, setErrors] = useState<Partial<Record<FieldKey, string>>>({});
  const [result, setResult] = useState<PricingResponse | null>(null);
  const [curve, setCurve] = useState<CurvePoint[] | null>(null);
  const [curveProblem, setCurveProblem] = useState<Problem | null>(null);

  useEffect(() => {
    fetchConventions()
      .then(setConventions)
      .catch((error: unknown) => {
        if (error instanceof ApiProblem) {
          setProblem(error.problem);
        }
      });
  }, []);

  const update = <K extends FieldKey>(key: K, value: FormState[K]) => setForm((current) => ({ ...current, [key]: value }));

  const choosePreset = (name: string) => {
    const preset = conventions?.presets.find((candidate) => candidate.name === name);
    setForm((current) => ({
      ...current,
      preset: name,
      frequency: String(preset?.defaults.frequency ?? current.frequency),
      dayCount: String(preset?.defaults.dayCount ?? current.dayCount),
    }));
  };

  const loadCurve = async (bond: BondTerms, priced: PricingResponse) => {
    setCurve(null);
    setCurveProblem(null);
    try {
      setCurve(await priceCurve(bond, priced.settlementDate, curveYields(priced.yieldToMaturity)));
    } catch (error) {
      if (error instanceof ApiProblem) {
        setCurveProblem(error.problem);
      }
    }
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setProblem(null);
    setErrors({});
    const bond = bondTerms(form);
    try {
      const priced =
        form.mode === "price"
          ? await priceFromYield(bond, form.settlementDate, fraction(form.yieldPct))
          : await yieldFromPrice(bond, form.settlementDate, form.cleanPrice);
      setResult(priced);
      void loadCurve(bond, priced);
    } catch (error) {
      if (!(error instanceof ApiProblem)) {
        throw error;
      }
      setProblem(error.problem);
      setErrors(fieldErrors(error.problem, form));
      setResult(null);
      setCurve(null);
    } finally {
      setBusy(false);
    }
  };

  const field = (key: FieldKey, label: string, input: ReactElement) => (
    <label className={errors[key] ? "field invalid" : "field"}>
      <span>{label}</span>
      {input}
      {errors[key] && <small className="field-error">{errors[key]}</small>}
    </label>
  );

  const text = (key: Exclude<FieldKey, "mode">, type = "text") => (
    <input
      type={type}
      value={form[key]}
      inputMode={type === "text" ? "decimal" : undefined}
      aria-invalid={Boolean(errors[key])}
      onChange={(event) => update(key, event.target.value)}
    />
  );

  return (
    <div className="page">
      <header>
        <h1>Bond Pricing Engine</h1>
        <p>BigDecimal pricing at 34 significant digits, served by the same jar as the REST API.</p>
      </header>

      <main className="layout">
        <form className="panel" onSubmit={submit} noValidate>
          <h2>Bond</h2>
          {field(
            "preset",
            "Preset",
            <select value={form.preset} onChange={(event) => choosePreset(event.target.value)} disabled={!conventions}>
              {(conventions?.presets ?? [{ name: form.preset }]).map((preset) => (
                <option key={preset.name} value={preset.name}>
                  {PRESET_LABELS[preset.name] ?? preset.name}
                </option>
              ))}
            </select>,
          )}
          {conventions && (
            <p className="hint">{conventions.presets.find((preset) => preset.name === form.preset)?.description}</p>
          )}
          <div className="row">
            {field("faceValue", "Face value", text("faceValue"))}
            {field("couponPct", "Coupon (%)", text("couponPct"))}
          </div>
          <div className="row">
            {field(
              "frequency",
              "Frequency",
              <select value={form.frequency} onChange={(event) => update("frequency", event.target.value)}>
                {(conventions?.frequencies ?? [{ name: form.frequency }]).map((frequency) => (
                  <option key={frequency.name} value={frequency.name}>
                    {frequency.name}
                  </option>
                ))}
              </select>,
            )}
            {field(
              "dayCount",
              "Day count",
              <select value={form.dayCount} onChange={(event) => update("dayCount", event.target.value)}>
                {(conventions?.dayCounts ?? [{ name: form.dayCount }]).map((dayCount) => (
                  <option key={dayCount.name} value={dayCount.name}>
                    {dayCount.name}
                  </option>
                ))}
              </select>,
            )}
          </div>
          <div className="row">
            {field("issueDate", "Issue date", text("issueDate", "date"))}
            {field("maturityDate", "Maturity date", text("maturityDate", "date"))}
          </div>
          {field("settlementDate", "Settlement date", text("settlementDate", "date"))}

          <h2>Solve for</h2>
          <div className="toggle" role="radiogroup" aria-label="Solve for">
            <button
              type="button"
              role="radio"
              aria-checked={form.mode === "price"}
              className={form.mode === "price" ? "active" : ""}
              onClick={() => update("mode", "price")}
            >
              Price from yield
            </button>
            <button
              type="button"
              role="radio"
              aria-checked={form.mode === "yield"}
              className={form.mode === "yield" ? "active" : ""}
              onClick={() => update("mode", "yield")}
            >
              Yield from price
            </button>
          </div>
          {form.mode === "price"
            ? field("yieldPct", "Yield to maturity (%)", text("yieldPct"))
            : field("cleanPrice", "Clean price (per 100)", text("cleanPrice"))}

          <button type="submit" className="primary" disabled={busy}>
            {busy ? "Pricing…" : form.mode === "price" ? "Price bond" : "Solve yield"}
          </button>
        </form>

        <section className="results">
          {problem && (
            <div className="problem" role="alert">
              <strong>{problem.title}</strong>
              {problem.status > 0 && <span className="status"> {problem.status}</span>}
              {problem.detail && <p>{problem.detail}</p>}
            </div>
          )}
          {result ? (
            <>
              <ResultsPanel result={result} />
              <PriceYieldChart points={curve} problem={curveProblem} current={result} />
              <CashFlowTable cashFlows={result.cashFlows ?? []} />
            </>
          ) : (
            !problem && <p className="empty">Enter bond terms and press {form.mode === "price" ? "Price bond" : "Solve yield"}.</p>
          )}
        </section>
      </main>
    </div>
  );
}
