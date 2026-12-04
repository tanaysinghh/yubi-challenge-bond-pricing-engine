import { useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import { percent, roundDecimal } from "./decimal";
import type { CurvePoint, PricingResponse, Problem } from "./types";

const WIDTH = 640;
const HEIGHT = 300;
const MARGIN = { top: 16, right: 20, bottom: 44, left: 60 };
const PLOT_WIDTH = WIDTH - MARGIN.left - MARGIN.right;
const PLOT_HEIGHT = HEIGHT - MARGIN.top - MARGIN.bottom;

interface Scale {
  min: number;
  max: number;
  ticks: number[];
  decimals: number;
}

function niceScale(low: number, high: number, count: number): Scale {
  const span = high - low || Math.abs(high) || 1;
  const rough = span / count;
  const magnitude = 10 ** Math.floor(Math.log10(rough));
  const ratio = rough / magnitude;
  const step = (ratio >= 7.5 ? 10 : ratio >= 3.5 ? 5 : ratio >= 1.5 ? 2 : 1) * magnitude;
  const min = Math.floor(low / step) * step;
  const max = Math.ceil(high / step) * step;
  const ticks: number[] = [];
  for (let value = min; value <= max + step / 2; value += step) {
    ticks.push(value);
  }
  return { min, max, ticks, decimals: Math.max(0, -Math.floor(Math.log10(step))) };
}

interface Props {
  points: CurvePoint[] | null;
  problem: Problem | null;
  current: PricingResponse;
}

export function PriceYieldChart({ points, problem, current }: Props) {
  const svgRef = useRef<SVGSVGElement>(null);
  const [hover, setHover] = useState<number | null>(null);

  if (problem) {
    return (
      <div className="panel">
        <h2>Price against yield</h2>
        <p className="problem-inline">
          {problem.title}
          {problem.detail ? `: ${problem.detail}` : ""}
        </p>
      </div>
    );
  }
  if (!points) {
    return (
      <div className="panel">
        <h2>Price against yield</h2>
        <p className="empty">Repricing across ±300 bp…</p>
      </div>
    );
  }
  if (points.length < 2) {
    return null;
  }

  const xs = points.map((point) => Number(point.yieldRate) * 100);
  const ys = points.map((point) => Number(point.cleanPricePer100));
  const currentX = Number(current.yieldToMaturity) * 100;
  const currentY = Number(current.cleanPricePer100);
  const xScale = niceScale(Math.min(...xs), Math.max(...xs), 6);
  const yScale = niceScale(Math.min(...ys, currentY), Math.max(...ys, currentY), 5);
  const sx = (x: number) => MARGIN.left + ((x - xScale.min) / (xScale.max - xScale.min)) * PLOT_WIDTH;
  const sy = (y: number) => MARGIN.top + PLOT_HEIGHT - ((y - yScale.min) / (yScale.max - yScale.min)) * PLOT_HEIGHT;
  const path = xs.map((x, i) => `${i === 0 ? "M" : "L"}${sx(x).toFixed(2)},${sy(ys[i]).toFixed(2)}`).join("");

  const nearest = (plotX: number) =>
    xs.reduce((best, x, i) => (Math.abs(sx(x) - plotX) < Math.abs(sx(xs[best]) - plotX) ? i : best), 0);

  const onPointerMove = (event: PointerEvent<SVGSVGElement>) => {
    const box = svgRef.current?.getBoundingClientRect();
    if (box && box.width > 0) {
      setHover(nearest(((event.clientX - box.left) * WIDTH) / box.width));
    }
  };

  const onKeyDown = (event: KeyboardEvent<SVGSVGElement>) => {
    if (event.key === "ArrowRight" || event.key === "ArrowLeft") {
      event.preventDefault();
      const start = hover ?? nearest(sx(currentX));
      const next = start + (event.key === "ArrowRight" ? 1 : -1);
      setHover(Math.min(points.length - 1, Math.max(0, next)));
    }
  };

  const hovered = hover === null ? null : points[hover];

  return (
    <div className="panel">
      <h2>Clean price per 100 against yield</h2>
      <div className="chart">
        <svg
          ref={svgRef}
          viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
          role="img"
          aria-label="Clean price per 100 against yield to maturity"
          tabIndex={0}
          onPointerMove={onPointerMove}
          onPointerLeave={() => setHover(null)}
          onKeyDown={onKeyDown}
          onBlur={() => setHover(null)}
        >
          {yScale.ticks.map((tick) => (
            <g key={`y${tick}`}>
              <line className="grid" x1={MARGIN.left} x2={WIDTH - MARGIN.right} y1={sy(tick)} y2={sy(tick)} />
              <text className="tick" x={MARGIN.left - 8} y={sy(tick)} textAnchor="end" dominantBaseline="middle">
                {tick.toFixed(yScale.decimals)}
              </text>
            </g>
          ))}
          {xScale.ticks.map((tick) => (
            <text key={`x${tick}`} className="tick" x={sx(tick)} y={HEIGHT - MARGIN.bottom + 18} textAnchor="middle">
              {tick.toFixed(xScale.decimals)}
            </text>
          ))}
          <line
            className="axis"
            x1={MARGIN.left}
            x2={WIDTH - MARGIN.right}
            y1={MARGIN.top + PLOT_HEIGHT}
            y2={MARGIN.top + PLOT_HEIGHT}
          />
          <text className="axis-label" x={MARGIN.left + PLOT_WIDTH / 2} y={HEIGHT - 6} textAnchor="middle">
            Yield to maturity (%)
          </text>
          <path className="series" d={path} />
          {hovered && hover !== null && (
            <g>
              <line className="crosshair" x1={sx(xs[hover])} x2={sx(xs[hover])} y1={MARGIN.top} y2={MARGIN.top + PLOT_HEIGHT} />
              <circle className="hover-dot" cx={sx(xs[hover])} cy={sy(ys[hover])} r={4} />
            </g>
          )}
          <circle className="current" cx={sx(currentX)} cy={sy(currentY)} r={5} />
          <text
            className="current-label"
            x={sx(currentX) + (sx(currentX) > WIDTH - 140 ? -10 : 10)}
            y={sy(currentY) - 10}
            textAnchor={sx(currentX) > WIDTH - 140 ? "end" : "start"}
          >
            This bond {roundDecimal(current.cleanPricePer100, 4)}
          </text>
        </svg>
        {hovered && hover !== null && (
          <div
            className="tooltip"
            style={{
              left: `${(sx(xs[hover]) / WIDTH) * 100}%`,
              top: `${(sy(ys[hover]) / HEIGHT) * 100}%`,
              transform: sx(xs[hover]) > WIDTH / 2 ? "translate(calc(-100% - 12px), -50%)" : "translate(12px, -50%)",
            }}
          >
            <strong>{roundDecimal(hovered.cleanPricePer100, 6)}</strong>
            <span>clean per 100 at {percent(hovered.yieldRate, 2)}%</span>
          </div>
        )}
      </div>
      <details>
        <summary>Curve data ({points.length} points, one batch request)</summary>
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th className="num">Yield (%)</th>
                <th className="num">Clean price per 100</th>
              </tr>
            </thead>
            <tbody>
              {points.map((point) => (
                <tr key={point.yieldRate}>
                  <td className="num">{percent(point.yieldRate, 2)}</td>
                  <td className="num" title={point.cleanPricePer100}>
                    {roundDecimal(point.cleanPricePer100, 6)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  );
}
