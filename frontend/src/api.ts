import type { BondTerms, Conventions, CurvePoint, PricingResponse, Problem } from "./types";

export class ApiProblem extends Error {
  readonly problem: Problem;

  constructor(problem: Problem) {
    super(problem.detail ?? problem.title);
    this.problem = problem;
  }
}

async function send<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(path, {
      ...init,
      headers: { "Content-Type": "application/json", Accept: "application/json" },
    });
  } catch {
    throw new ApiProblem({ title: "Pricing API unreachable", status: 0, detail: `Could not reach ${path}.` });
  }
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw new ApiProblem(
      body && typeof body.title === "string"
        ? (body as Problem)
        : { title: response.statusText || "Request failed", status: response.status },
    );
  }
  return body as T;
}

export function fetchConventions(): Promise<Conventions> {
  return send<Conventions>("/api/v1/conventions");
}

export function priceFromYield(bond: BondTerms, settlementDate: string, yieldRate: string): Promise<PricingResponse> {
  return send<PricingResponse>("/api/v1/price", {
    method: "POST",
    body: JSON.stringify({ bond, settlementDate: settlementDate || null, yield: yieldRate }),
  });
}

export function yieldFromPrice(bond: BondTerms, settlementDate: string, cleanPrice: string): Promise<PricingResponse> {
  return send<PricingResponse>("/api/v1/yield", {
    method: "POST",
    body: JSON.stringify({ bond, settlementDate: settlementDate || null, cleanPrice, priceBasis: "PER_100" }),
  });
}

interface BatchResponse {
  results: { status: "OK" | "ERROR"; result?: PricingResponse }[];
}

export async function priceCurve(bond: BondTerms, settlementDate: string, yields: string[]): Promise<CurvePoint[]> {
  const response = await send<BatchResponse>("/api/v1/batch", {
    method: "POST",
    body: JSON.stringify({
      items: yields.map((yieldRate) => ({ operation: "PRICE", bond, settlementDate, yield: yieldRate })),
    }),
  });
  return response.results.flatMap((item, index) =>
    item.status === "OK" && item.result
      ? [{ yieldRate: yields[index], cleanPricePer100: item.result.cleanPricePer100 }]
      : [],
  );
}
