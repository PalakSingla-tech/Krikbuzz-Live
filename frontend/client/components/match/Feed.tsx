import { Sparkles } from "lucide-react";
import { useState } from "react";
import { LiveMatch } from "@/hooks/use-live-match";
import { describeBallOutcome } from "@/lib/match/stats";
import { BallChip } from "./BallChip";

export function Feed({ match }: { match: LiveMatch }) {
  const [limit, setLimit] = useState(30);
  const { balls, summary, writingSeq } = match;
  const shown = [...balls].reverse().slice(0, limit);

  return (
    <div className="space-y-3">
      {summary && summary.highlights.length > 0 && (
        <article className="rounded-2xl bg-accent p-4 text-accent-foreground">
          <h3 className="flex items-center gap-2 text-base font-bold">
            <Sparkles className="h-4 w-4" />
            AI innings summary · Innings {summary.innings}
          </h3>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
            {summary.highlights.map((h) => (
              <li key={h}>{h}</li>
            ))}
          </ul>
        </article>
      )}

      <ol className="overflow-hidden rounded-2xl border bg-card">
        {shown.length === 0 ? (
          <li className="px-4 py-10 text-center text-sm text-muted-foreground">
            Waiting for the next delivery…
          </li>
        ) : (
          shown.map((b) => (
            <li
              key={b.seq}
              className="flex animate-slide-in gap-3 border-b p-3 last:border-0 sm:p-4"
            >
              <div className="flex w-10 shrink-0 flex-col items-center gap-1">
                <BallChip ball={b} />
                <span className="text-xs font-semibold tabular-nums text-muted-foreground">
                  {b.overNumber}.{b.ballInOver}
                </span>
              </div>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold">
                  {b.bowler} to {b.batsman}
                </p>
                {b.commentary ? (
                  <p className="mt-0.5 text-sm text-muted-foreground">{b.commentary}</p>
                ) : b.seq === writingSeq ? (
                  <p className="mt-1 animate-pulse text-sm text-muted-foreground">
                    Generating commentary…
                  </p>
                ) : (
                  <p className="mt-0.5 text-sm text-muted-foreground">
                    {describeBallOutcome(b)}
                  </p>
                )}
              </div>
              <span
                className="text-[11px] tabular-nums text-muted-foreground"
                title="Sequence number"
              >
                #{b.seq}
              </span>
            </li>
          ))
        )}
      </ol>
      {balls.length > limit && (
        <button
          onClick={() => setLimit((n) => n + 60)}
          className="w-full rounded-full border bg-card py-2.5 text-sm font-semibold hover:bg-secondary"
        >
          Show earlier balls
        </button>
      )}
    </div>
  );
}
