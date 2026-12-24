import type { Ball } from "../types";

export interface BatterStats {
  name: string;
  runs: number;
  balls: number;
  fours: number;
  sixes: number;
  out: string | null;
}

export interface BowlerStats {
  name: string;
  legal: number;
  runs: number;
  wickets: number;
  dots: number;
}

export interface FallOfWicket {
  score: number;
  wicket: number;
  name: string;
  at: string;
}

export interface InningsBreakdown {
  innings: number;
  runs: number;
  wickets: number;
  legal: number;
  extras: number;
  batting: BatterStats[];
  bowling: BowlerStats[];
  fallOfWickets: FallOfWicket[];
}

export function oversText(legalBalls: number): string {
  return `${Math.floor(legalBalls / 6)}.${legalBalls % 6}`;
}

export function runRateText(runs: number, legalBalls: number): string {
  if (legalBalls <= 0) return "0.00";
  return (runs / (legalBalls / 6)).toFixed(2);
}

export function strikeRateText(b: BatterStats): string {
  if (b.balls <= 0) return "0.0";
  return ((b.runs / b.balls) * 100).toFixed(1);
}

export function dismissalText(b: Ball): string {
  if (!b.wicket) return "not out";
  const type = (b.wicketType ?? "OUT").toLowerCase().replace(/_/g, " ");
  if (type === "caught") return `c & b ${b.bowler}`;
  if (type === "run out") return "run out";
  if (type === "lbw") return `lbw b ${b.bowler}`;
  return `b ${b.bowler}`;
}

export function describeBallOutcome(b: Ball): string {
  if (b.wicket) return `WICKET (${(b.wicketType ?? "OUT").replace(/_/g, " ")})`;
  if (b.extraType === "WIDE") return `Wide (+${b.runs})`;
  if (b.extraType === "NO_BALL") return `No ball (+${b.runs})`;
  if (b.runs === 0) return "Dot ball";
  if (b.runs === 4) return "FOUR!";
  if (b.runs === 6) return "SIX!";
  return `${b.runs} ${b.runs === 1 ? "run" : "runs"}`;
}

export function buildInningsBreakdown(balls: Ball[], innings: number): InningsBreakdown {
  const filtered = balls.filter((b) => b.innings === innings);
  let runs = 0;
  let wickets = 0;
  let legal = 0;
  let extras = 0;

  const batters = new Map<string, BatterStats>();
  const bowlers = new Map<string, BowlerStats>();
  const fallOfWickets: FallOfWicket[] = [];

  for (const b of filtered) {
    runs += b.runs;
    if (b.legal) legal++;

    const isWide = b.extraType === "WIDE";
    const isNoBall = b.extraType === "NO_BALL";
    if (isWide || isNoBall) extras++;

    let bat = batters.get(b.batsman);
    if (!bat) {
      bat = { name: b.batsman, runs: 0, balls: 0, fours: 0, sixes: 0, out: null };
      batters.set(b.batsman, bat);
    }
    if (!isWide) {
      const batRuns = isNoBall ? Math.max(0, b.runs - 1) : b.runs;
      bat.runs += batRuns;
      if (b.legal) bat.balls++;
      if (batRuns === 4) bat.fours++;
      if (batRuns === 6) bat.sixes++;
    }

    let bowl = bowlers.get(b.bowler);
    if (!bowl) {
      bowl = { name: b.bowler, legal: 0, runs: 0, wickets: 0, dots: 0 };
      bowlers.set(b.bowler, bowl);
    }
    bowl.runs += b.runs;
    if (b.legal) {
      bowl.legal++;
      if (b.runs === 0 && !b.wicket) bowl.dots++;
    }
    if (b.wicket) {
      wickets++;
      bat.out = dismissalText(b);
      if (b.wicketType !== "RUN_OUT") bowl.wickets++;
      fallOfWickets.push({
        score: runs,
        wicket: wickets,
        name: b.batsman,
        at: oversText(legal),
      });
    }
  }

  return {
    innings,
    runs,
    wickets,
    legal,
    extras,
    batting: [...batters.values()],
    bowling: [...bowlers.values()],
    fallOfWickets,
  };
}
