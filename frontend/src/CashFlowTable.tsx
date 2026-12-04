import { roundDecimal } from "./decimal";
import type { CashFlow } from "./types";

export function CashFlowTable({ cashFlows }: { cashFlows: CashFlow[] }) {
  return (
    <div className="panel">
      <h2>Cash flows after settlement</h2>
      <div className="table-scroll">
        <table>
          <thead>
            <tr>
              <th>#</th>
              <th>Accrual start</th>
              <th>Accrual end</th>
              <th>Payment date</th>
              <th className="num">Year fraction</th>
              <th className="num">Coupon</th>
              <th className="num">Principal</th>
              <th>Stub</th>
            </tr>
          </thead>
          <tbody>
            {cashFlows.map((flow) => (
              <tr key={flow.periodNumber}>
                <td>{flow.periodNumber}</td>
                <td>{flow.accrualStartDate}</td>
                <td>{flow.accrualEndDate}</td>
                <td>{flow.paymentDate}</td>
                <td className="num" title={flow.yearFraction}>
                  {roundDecimal(flow.yearFraction, 8)}
                </td>
                <td className="num">{flow.couponAmount}</td>
                <td className="num">{flow.principalAmount}</td>
                <td>{flow.stub ? "yes" : ""}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
