import type { Ball } from "@/lib/types";
import { cn } from "@/lib/utils";

function label(b: Ball) {
  if (b.wicket) return "W";
  if (b.extraType === "WIDE") return "wd";
  if (b.extraType === "NO_BALL") return b.runs > 1 ? `nb+${b.runs - 1}` : "nb";
  return String(b.runs);
}

export function BallChip({ ball, className }: { ball: Ball; className?: string }) {
  const isBoundaryFour = !ball.wicket && ball.legal && ball.runs === 4;
  const isBoundarySix = !ball.wicket && ball.legal && ball.runs === 6;

  return (
    <span
      className={cn(
        "grid h-9 min-w-9 shrink-0 place-items-center rounded-full bg-muted px-1.5 font-display text-sm font-bold text-foreground",
        isBoundaryFour && "bg-four text-white",
        isBoundarySix && "bg-six text-white",
        ball.wicket && "bg-destructive text-white",
        !ball.legal && "border-2 border-dashed border-accent bg-card text-foreground",
        className,
      )}
    >
      {label(ball)}
    </span>
  );
}
