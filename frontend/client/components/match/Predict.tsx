import { Check, Lock, Trophy } from "lucide-react";
import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { toast } from "sonner";
import { LiveMatch } from "@/hooks/use-live-match";
import { api, ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import type { LeaderboardEntry, Prediction, PredictionBucket } from "@/lib/types";
import { cn } from "@/lib/utils";

const BUCKETS: PredictionBucket[] = ["0-5", "6-10", "11+"];

export function Predict({ match }: { match: LiveMatch }) {
  const user = useAuth();
  const { matchId, scorecard, connected, leaderboardTick } = match;

  const [entries, setEntries] = useState<LeaderboardEntry[]>([]);
  const [mine, setMine] = useState<Prediction[]>([]);
  const [submitting, setSubmitting] = useState<PredictionBucket | null>(null);
  const [error, setError] = useState("");
  const [loadingBoard, setLoadingBoard] = useState(true);

  const loadLeaderboard = useCallback(async () => {
    try {
      const res = await api.getLeaderboard(matchId);
      setEntries(res.leaderboard);
    } catch {
      // keep previous leaderboard on transient errors
    } finally {
      setLoadingBoard(false);
    }
  }, [matchId]);

  const loadMine = useCallback(async () => {
    if (!user) {
      setMine([]);
      return;
    }
    try {
      const list = await api.getMyPredictions(matchId);
      setMine(list);
    } catch {
      // ignore if signed out/expired
    }
  }, [matchId, user]);

  useEffect(() => {
    loadLeaderboard();
    loadMine();
  }, [loadLeaderboard, loadMine, leaderboardTick]);

  const nextOver = scorecard?.nextOver ?? null;
  const currentInnings = scorecard?.innings ?? 1;
  const currentMatchRun = scorecard?.matchRun ?? 1;

  const pick =
    nextOver !== null
      ? mine.find(
          (p) =>
            p.matchRun === currentMatchRun &&
            p.innings === currentInnings &&
            p.over === nextOver,
        )
      : undefined;

  const history = mine
    .filter((p) => p !== pick)
    .slice(0, 5);

  const submit = async (bucket: PredictionBucket) => {
    if (!user || nextOver === null) return;
    setSubmitting(bucket);
    setError("");
    try {
      const saved = await api.placePrediction(matchId, currentInnings, nextOver, bucket);
      setMine((prev) => [saved, ...prev]);
      toast.success(`Locked in ${bucket} for over ${nextOver + 1}!`);
      loadLeaderboard();
    } catch (err) {
      const msg =
        err instanceof ApiError
          ? `${err.message}`
          : "Could not submit prediction.";
      setError(msg);
      toast.error(msg);
      loadMine();
    } finally {
      setSubmitting(null);
    }
  };

  return (
    <div className="space-y-4">
      <section className="rounded-2xl border bg-card p-4">
        <h2 className="text-lg font-bold">
          {nextOver !== null
            ? `${currentInnings === 2 ? "2nd innings, " : ""}Over ${nextOver + 1}: how many runs?`
            : "Innings ending — wait for next over"}
        </h2>
        <p className="mt-1 flex items-center gap-1.5 text-xs text-muted-foreground">
          <Lock className="h-3.5 w-3.5" /> Locks when the over starts. 10 pts exact, 3 pts adjacent.
        </p>

        <div className="mt-3 grid grid-cols-3 gap-2" role="group" aria-label="Runs range">
          {BUCKETS.map((bucket) => {
            const selected = pick?.bucket === bucket;
            const disabled =
              !user || !!pick || !connected || nextOver === null || submitting !== null;
            return (
              <button
                key={bucket}
                disabled={disabled}
                aria-pressed={selected}
                onClick={() => submit(bucket)}
                className={cn(
                  "flex items-center justify-center gap-1.5 rounded-xl border-2 py-3.5 font-display text-xl font-bold transition",
                  "enabled:hover:border-primary enabled:hover:bg-secondary disabled:opacity-50",
                  selected &&
                    "border-primary bg-primary text-primary-foreground disabled:opacity-100",
                )}
              >
                {selected && <Check className="h-4 w-4" />}
                {submitting === bucket ? "…" : bucket}
              </button>
            );
          })}
        </div>

        {!user && (
          <p className="mt-3 text-center text-sm">
            <Link to="/login" className="font-bold text-primary underline">
              Log in
            </Link>{" "}
            to make your pick.
          </p>
        )}
        {!connected && (
          <p className="mt-3 text-center text-sm text-destructive">
            Reconnect to predict.
          </p>
        )}
        {error && (
          <p role="alert" className="mt-2 text-center text-sm font-medium text-destructive">
            {error}
          </p>
        )}

        {history.length > 0 && (
          <ul className="mt-4 space-y-1.5 border-t pt-3 text-sm">
            {history.map((p) => (
              <li key={p.id} className="flex justify-between gap-2">
                <span>
                  Inn {p.innings}, over {p.over + 1}: picked <b>{p.bucket}</b>
                </span>
                <span className="shrink-0 font-bold tabular-nums">
                  {!p.scored
                    ? "In play"
                    : p.pointsAwarded === null
                      ? "Voided"
                      : `+${p.pointsAwarded} pts`}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="rounded-2xl border bg-card p-4">
        <h2 className="flex items-center gap-2 text-lg font-bold">
          <Trophy className="h-5 w-5 text-primary" /> Leaderboard
        </h2>
        {loadingBoard ? (
          <div className="mt-3 space-y-2">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-9 animate-pulse rounded-xl bg-muted" />
            ))}
          </div>
        ) : entries.length === 0 ? (
          <p className="py-6 text-center text-sm text-muted-foreground">
            Points appear after the first over is predicted and completed.
          </p>
        ) : (
          <ol className="mt-2">
            {entries.slice(0, 10).map((r) => (
              <li
                key={r.userId}
                className={cn(
                  "flex items-center gap-3 rounded-xl px-2 py-2 text-sm",
                  r.userId === user?.id && "bg-accent/25 font-semibold",
                )}
              >
                <span
                  className={cn(
                    "grid h-6 w-6 shrink-0 place-items-center rounded-full text-xs font-bold",
                    r.rank === 1 ? "bg-accent text-accent-foreground" : "bg-muted",
                  )}
                >
                  {r.rank}
                </span>
                <span className="min-w-0 flex-1 truncate">
                  {r.name}
                  {r.userId === user?.id && " (you)"}
                </span>
                <span className="text-xs text-muted-foreground">{r.exactHits} exact</span>
                <span className="w-16 text-right font-display font-bold tabular-nums">
                  {r.points} pts
                </span>
              </li>
            ))}
          </ol>
        )}
      </section>
    </div>
  );
}
