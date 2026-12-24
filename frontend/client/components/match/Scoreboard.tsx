import { Bell, BellOff, Play, Wifi, WifiOff } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { LiveMatch } from "@/hooks/use-live-match";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { buildInningsBreakdown, oversText, runRateText } from "@/lib/match/stats";
import { cn } from "@/lib/utils";
import { BallChip } from "./BallChip";

interface Props {
  match: LiveMatch;
  alerts: boolean;
  onToggleAlerts: () => void;
}

export function Scoreboard({ match, alerts, onToggleAlerts }: Props) {
  const user = useAuth();
  const [simulating, setSimulating] = useState(false);
  const { balls, scorecard, matchInfo, connected, matchId } = match;
  if (!scorecard) return null;

  const currentInningsBalls = balls.filter((b) => b.innings === scorecard.innings);
  const last = currentInningsBalls[currentInningsBalls.length - 1];
  const currentOverNum = last?.overNumber ?? Math.floor(scorecard.legalBalls / 6);
  const thisOver = currentInningsBalls.filter((b) => b.overNumber === currentOverNum);
  const breakdown = buildInningsBreakdown(balls, scorecard.innings);
  const lastBatter = last
    ? breakdown.batting.find((bt) => bt.name === last.batsman)
    : undefined;
  const lastBowler = last
    ? breakdown.bowling.find((bw) => bw.name === last.bowler)
    : undefined;

  const need = scorecard.target !== null ? Math.max(scorecard.target - scorecard.runs, 0) : 0;
  const ballsLeft = Math.max(scorecard.totalOvers * 6 - scorecard.legalBalls, 0);
  const chaseWon = scorecard.target !== null && scorecard.runs >= scorecard.target;
  const inningsDone =
    scorecard.legalBalls >= scorecard.totalOvers * 6 || scorecard.wickets >= 10 || chaseWon;

  const handleSimulate = async () => {
    setSimulating(true);
    try {
      const event = await api.simulateBall(matchId);
      toast.success(`Ball #${event.seq} simulated`);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Failed to simulate ball");
    } finally {
      setSimulating(false);
    }
  };

  return (
    <section
      aria-label="Scoreboard"
      className="relative overflow-hidden rounded-3xl bg-ink text-white shadow-xl shadow-ink/20"
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -right-20 -top-28 h-80 w-80 rounded-full border-[40px] border-primary/40"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -bottom-40 left-1/3 h-72 w-72 rounded-full bg-primary/30 blur-3xl"
      />

      <div className="relative p-4 sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="flex items-center gap-2 text-xs font-semibold text-white/70">
            <span
              className={cn(
                "h-2 w-2 rounded-full",
                connected ? "animate-pulse bg-emerald-400" : "bg-destructive",
              )}
            />
            <span role="status">
              {connected ? "Live" : match.online ? "Disconnected" : "Offline"}
            </span>
            <span>
              · {matchInfo?.title ?? "Live Demo"} · {scorecard.innings === 1 ? "1st" : "2nd"} innings
            </span>
          </p>
          <div className="flex flex-wrap gap-2">
            {user?.role === "ADMIN" && (
              <button
                onClick={handleSimulate}
                disabled={simulating}
                className="flex items-center gap-1.5 rounded-full bg-primary px-3 py-1.5 text-xs font-semibold text-primary-foreground hover:brightness-110 disabled:opacity-60"
              >
                <Play className="h-3.5 w-3.5" />
                {simulating ? "Simulating…" : "Simulate ball"}
              </button>
            )}
            <button
              onClick={onToggleAlerts}
              aria-pressed={alerts}
              className={cn(
                "flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold",
                alerts ? "bg-accent text-accent-foreground" : "bg-white/10 hover:bg-white/20",
              )}
            >
              {alerts ? <Bell className="h-3.5 w-3.5" /> : <BellOff className="h-3.5 w-3.5" />}
              Wicket alerts
            </button>
            <button
              onClick={match.toggleDrop}
              className="flex items-center gap-1.5 rounded-full bg-white/10 px-3 py-1.5 text-xs font-semibold hover:bg-white/20"
            >
              {match.dropped ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
              {match.dropped ? "Reconnect" : "Test network drop"}
            </button>
          </div>
        </div>

        <div className="mt-5 flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="text-lg font-bold text-accent">{scorecard.battingTeam}</h1>
            <p className="font-display text-6xl font-extrabold leading-none tracking-tight tabular-nums sm:text-7xl">
              {scorecard.runs}
              <span className="text-white/50">/{scorecard.wickets}</span>
            </p>
            <p className="mt-2 text-sm text-white/70">
              <span className="font-bold text-white tabular-nums">{scorecard.overs}</span> /{" "}
              {scorecard.totalOvers} overs · vs {scorecard.bowlingTeam}
              {scorecard.target === null && " (yet to bat)"}
            </p>
          </div>
          <dl className="flex gap-2">
            <Stat label="Run rate" value={scorecard.runRate.toFixed(2)} />
            {scorecard.target !== null && <Stat label="Target" value={String(scorecard.target)} />}
            {scorecard.target !== null && !inningsDone && (
              <Stat label="Req. rate" value={runRateText(need, ballsLeft)} />
            )}
          </dl>
        </div>

        <p className="mt-3 text-sm font-semibold text-accent">
          {chaseWon
            ? `${scorecard.battingTeam} won by ${10 - scorecard.wickets} wickets`
            : scorecard.target !== null
              ? inningsDone
                ? `${scorecard.bowlingTeam} defended the target`
                : `${scorecard.battingTeam} need ${need} from ${ballsLeft} balls`
              : inningsDone
                ? "Innings break"
                : `${scorecard.battingTeam} are setting a target`}
        </p>

        {last && (
          <div className="mt-4 grid gap-3 border-t border-white/10 pt-4 text-sm sm:grid-cols-2">
            <div className="flex justify-between gap-3">
              <span className="font-medium">
                {last.batsman}
                <span className="ml-1 text-accent" aria-label="on strike">
                  *
                </span>
              </span>
              {lastBatter && (
                <span className="tabular-nums">
                  <b>{lastBatter.runs}</b>{" "}
                  <span className="text-white/60">({lastBatter.balls})</span>
                </span>
              )}
            </div>
            <p className="flex justify-between gap-3 self-start sm:border-l sm:border-white/10 sm:pl-4">
              <span className="font-medium">{last.bowler}</span>
              {lastBowler && (
                <span className="tabular-nums">
                  <b>
                    {lastBowler.wickets}/{lastBowler.runs}
                  </b>{" "}
                  <span className="text-white/60">({oversText(lastBowler.legal)})</span>
                </span>
              )}
            </p>
          </div>
        )}

        <div
          className="mt-4 flex items-center gap-2 overflow-x-auto"
          aria-label={`Over ${currentOverNum + 1}`}
        >
          <span className="shrink-0 text-xs font-semibold text-white/60">
            Over {currentOverNum + 1}
          </span>
          {thisOver.length === 0 ? (
            <span className="text-xs text-white/50">Waiting for first ball…</span>
          ) : (
            thisOver.map((b) => (
              <BallChip
                key={b.seq}
                ball={b}
                className={cn(
                  "animate-slide-in",
                  !b.wicket && b.runs < 4 && b.legal && "bg-white/15 text-white",
                )}
              />
            ))
          )}
        </div>
      </div>
    </section>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-2xl bg-white/10 px-3 py-2 text-center">
      <dt className="text-[11px] font-medium text-white/60">{label}</dt>
      <dd className="font-display text-xl font-bold tabular-nums">{value}</dd>
    </div>
  );
}
