export interface PresetConvention {
  name: string;
  description: string;
  defaults: Record<string, string | number | boolean>;
}

export interface Conventions {
  dayCounts: { name: string; aliases: string[] }[];
  frequencies: { name: string; paymentsPerYear: number }[];
  presets: PresetConvention[];
}

export interface CashFlow {
  periodNumber: number;
  accrualStartDate: string;
  accrualEndDate: string;
  paymentDate: string;
  yearFraction: string;
  couponAmount: string;
  principalAmount: string;
  stub: boolean;
}

export interface PricingResponse {
  settlementDate: string;
  redemptionDate: string;
  cleanPricePer100: string;
  dirtyPricePer100: string;
  accruedPer100: string;
  yieldToMaturity: string;
  macaulayDuration: string;
  modifiedDuration: string;
  convexity: string;
  dv01: string;
  dv01Per100: string;
  exCoupon: boolean;
  solverIterations: number;
  cashFlows?: CashFlow[];
}

export interface FieldError {
  field: string;
  message: string;
}

export interface Problem {
  type?: string;
  title: string;
  status: number;
  detail?: string;
  errors?: FieldError[];
  field?: string;
  value?: string;
  supported?: string[];
}

export interface BondTerms {
  preset: string;
  faceValue: string;
  couponRate: string;
  issueDate: string;
  maturityDate: string;
  frequency: string;
  dayCount: string;
}

export interface CurvePoint {
  yieldRate: string;
  cleanPricePer100: string;
}
