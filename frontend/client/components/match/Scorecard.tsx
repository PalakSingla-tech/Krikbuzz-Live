import { LiveMatch } from "@/hooks/use-live-match";
import {
  buildInningsBreakdown,
  InningsBreakdown,
  oversText,
  runRateText,
  strikeRateText,
} from "@/lib/match/stats";

export function Scorecard({ match }: { match: LiveMatch }) {
  const { balls, matchInfo } = match;
  const inningsPresent = [2, 1].filter((inn) => balls.some((b) => b.innings === inn));

  if (inningsPresent.length === 0) {
    return (
      <section className="rounded-2xl border bg-card p-8 text-center text-sm text-muted-foreground">
        Scorecard details will appear as soon as balls are bowled.
      </section>
    );
  }

  return (
    <div className="space-y-4">
      {inningsPresent.map((inn) => {
        const stats = buildInningsBreakdown(balls, inn);
        const teamName =
          inn === 1
            ? matchInfo?.teamA ?? "Innings 1"
            : matchInfo?.teamB ?? "Innings 2";
        return <InningsCard key={inn} teamName={teamName} stats={stats} />;
      })}
    </div>
  );
}

function InningsCard({
  teamName,
  stats,
}: {
  teamName: string;
  stats: InningsBreakdown;
}) {
  const th = "px-2 py-2 text-right font-semibold first:pl-4 first:text-left last:pr-4";
  const td = "px-2 py-2.5 text-right tabular-nums last:pr-4";
  return (
    <section className="overflow-hidden rounded-2xl border bg-card">
      <h3 className="flex justify-between gap-2 bg-secondary px-4 py-3 font-bold">
        <span>
          {teamName} · Innings {stats.innings}
        </span>
        <span className="tabular-nums">
          {stats.runs}/{stats.wickets} ({oversText(stats.legal)})
        </span>
      </h3>
      <table className="w-full text-sm">
        <thead className="text-xs text-muted-foreground">
          <tr>
            <th scope="col" className={th}>
              Batter
            </th>
            {["R", "B", "4s", "6s", "SR"].map((h) => (
              <th scope="col" key={h} className={th}>
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {stats.batting.map((b) => (
            <tr key={b.name} className="border-t">
              <th scope="row" className="py-2.5 pl-4 pr-2 text-left font-semibold">
                {b.name}
                <span className="block text-xs font-normal text-muted-foreground">
                  {b.out ?? "not out"}
                </span>
              </th>
              <td className={`${td} font-bold`}>{b.runs}</td>
              <td className={td}>{b.balls}</td>
              <td className={td}>{b.fours}</td>
              <td className={td}>{b.sixes}</td>
              <td className={td}>{strikeRateText(b)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="border-t px-4 py-2 text-sm text-muted-foreground">
        Extras: {stats.extras}
      </p>
      <table className="w-full border-t text-sm">
        <thead className="text-xs text-muted-foreground">
          <tr>
            <th scope="col" className={th}>
              Bowler
            </th>
            {["O", "R", "W", "Econ"].map((h) => (
              <th scope="col" key={h} className={th}>
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {stats.bowling.map((b) => (
            <tr key={b.name} className="border-t">
              <th scope="row" className="py-2.5 pl-4 pr-2 text-left font-semibold">
                {b.name}
              </th>
              <td className={td}>{oversText(b.legal)}</td>
              <td className={td}>{b.runs}</td>
              <td className={`${td} font-bold`}>{b.wickets}</td>
              <td className={td}>{runRateText(b.runs, b.legal)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {stats.fallOfWickets.length > 0 && (
        <p className="border-t px-4 py-3 text-xs text-muted-foreground">
          <b className="text-foreground">Fall of wickets: </b>
          {stats.fallOfWickets
            .map((f) => `${f.score}/${f.wicket} ${f.name} (${f.at})`)
            .join(", ")}
        </p>
      )}
    </section>
  );
}
