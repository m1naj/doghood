"use client";

import { useId } from "react";

export type WeightPoint = {
  id: string;
  date: string;
  weightKg: number;
};

type WeightChartProps = {
  points: WeightPoint[];
};

const WIDTH = 360;
const HEIGHT = 170;
const PAD_X = 34;
const PAD_TOP = 22;
const PAD_BOTTOM = 30;

function shortDate(value: string): string {
  const date = new Date(`${value}T00:00:00Z`);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "short",
    timeZone: "UTC",
  }).format(date);
}

export function WeightChart({ points }: WeightChartProps) {
  const titleId = useId();
  const sorted = [...points].sort((a, b) => {
    if (a.date !== b.date) return a.date < b.date ? -1 : 1;
    return a.id.localeCompare(b.id);
  });

  if (sorted.length === 0) {
    return (
      <p className="form-hint" role="status">
        Добавьте первое измерение веса — здесь появится график динамики.
      </p>
    );
  }

  const weights = sorted.map((point) => point.weightKg);
  const minWeight = Math.min(...weights);
  const maxWeight = Math.max(...weights);
  const span = Math.max(maxWeight - minWeight, 0.5);
  const low = minWeight - span * 0.15;
  const high = maxWeight + span * 0.15;
  const plotWidth = WIDTH - PAD_X * 2;
  const plotHeight = HEIGHT - PAD_TOP - PAD_BOTTOM;
  const innerWidth = WIDTH - PAD_X * 2;
  const xFor = (index: number) =>
    sorted.length === 1
      ? PAD_X + plotWidth / 2
      : PAD_X + (index / (sorted.length - 1)) * innerWidth;
  const yFor = (weight: number) =>
    PAD_TOP + ((high - weight) / (high - low)) * plotHeight;
  const coordinates = sorted.map((point, index) => ({
    ...point,
    x: xFor(index),
    y: yFor(point.weightKg),
  }));
  const polyline = coordinates.map((point) => `${point.x},${point.y}`).join(" ");
  const labelIndexes = new Set<number>(
    sorted.length <= 4
      ? sorted.map((_, index) => index)
      : [0, Math.floor((sorted.length - 1) / 2), sorted.length - 1],
  );
  const latest = sorted[sorted.length - 1];
  const first = sorted[0];
  const delta = latest.weightKg - first.weightKg;
  const formatWeight = (value: number) =>
    new Intl.NumberFormat("ru-RU", { maximumFractionDigits: 2 }).format(value);

  return (
    <div className="weight-chart">
      <div className="weight-chart__summary">
        <span>
          Последний вес: <strong>{formatWeight(latest.weightKg)} кг</strong> ({shortDate(latest.date)})
        </span>
        {sorted.length > 1 ? (
          <span>
            Изменение: {delta > 0 ? "+" : ""}
            {formatWeight(delta)} кг
          </span>
        ) : null}
      </div>
      <svg
        className="weight-chart__svg"
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-labelledby={titleId}
      >
        <title id={titleId}>
          График веса: {sorted.length} измерений, от {formatWeight(minWeight)} до{" "}
          {formatWeight(maxWeight)} кг
        </title>
        <line
          x1={PAD_X}
          y1={HEIGHT - PAD_BOTTOM}
          x2={WIDTH - PAD_X}
          y2={HEIGHT - PAD_BOTTOM}
          className="weight-chart__axis"
        />
        <line
          x1={PAD_X}
          y1={PAD_TOP}
          x2={PAD_X}
          y2={HEIGHT - PAD_BOTTOM}
          className="weight-chart__axis"
        />
        <text x={4} y={PAD_TOP + 4} className="weight-chart__label">
          {formatWeight(maxWeight)} кг
        </text>
        <text x={4} y={HEIGHT - PAD_BOTTOM} className="weight-chart__label">
          {formatWeight(minWeight)} кг
        </text>
        {sorted.length > 1 ? (
          <>
            <polygon
              points={`${PAD_X},${HEIGHT - PAD_BOTTOM} ${polyline} ${WIDTH - PAD_X},${HEIGHT - PAD_BOTTOM}`}
              className="weight-chart__area"
            />
            <polyline points={polyline} className="weight-chart__line" />
          </>
        ) : null}
        {coordinates.map((point, index) => (
          <g key={point.id}>
            <circle cx={point.x} cy={point.y} r={4.5} className="weight-chart__dot">
              <title>
                {shortDate(point.date)}: {formatWeight(point.weightKg)} кг
              </title>
            </circle>
            {labelIndexes.has(index) ? (
              <text
                x={point.x}
                y={HEIGHT - 10}
                textAnchor={index === 0 ? "start" : index === sorted.length - 1 ? "end" : "middle"}
                className="weight-chart__label"
              >
                {shortDate(point.date)}
              </text>
            ) : null}
          </g>
        ))}
      </svg>
    </div>
  );
}
