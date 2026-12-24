import { ListOrdered, MessageCircle, Radio, Sparkles, Target, WifiOff } from "lucide-react";
import { KeyboardEvent, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { Ask } from "@/components/match/Ask";
import { Chat } from "@/components/match/Chat";
import { Feed } from "@/components/match/Feed";
import { Predict } from "@/components/match/Predict";
import { Scoreboard } from "@/components/match/Scoreboard";
import { Scorecard } from "@/components/match/Scorecard";
import { useLiveMatch } from "@/hooks/use-live-match";
import { dismissalText } from "@/lib/match/stats";
import { load, save } from "@/lib/storage";
import { cn } from "@/lib/utils";

type Tab = "feed" | "card" | "predict" | "chat" | "ask";

const TABS = [
  { id: "feed", label: "Live", icon: Radio },
  { id: "card", label: "Scorecard", icon: ListOrdered },
  { id: "predict", label: "Predict", icon: Target },
  { id: "chat", label: "Chat", icon: MessageCircle },
  { id: "ask", label: "Ask", icon: Sparkles },
] as const;

export default function Index() {
  const match = useLiveMatch("demo");
  const [mobile, setMobile] = useState<Tab>("feed");
  const [left, setLeft] = useState<Tab>("feed");
  const [right, setRight] = useState<Tab>("predict");
  const [alerts, setAlerts] = useState(() => load("alerts", false));
  const { balls, scorecard } = match;
  const last = balls[balls.length - 1];
  const alerted = useRef<number | undefined>(last?.seq);

  const select = (tab: Tab) => {
    setMobile(tab);
    if (tab === "feed" || tab === "card") setLeft(tab);
    else setRight(tab);
  };

  const toggleAlerts = async () => {
    const next = !alerts;
    setAlerts(next);
    save("alerts", next);
    if (!next) return;
    if ("Notification" in window && Notification.permission === "default") {
      await Notification.requestPermission();
    }
    toast.success("Wicket alerts on");
  };

  useEffect(() => {
    if (!last || alerted.current === last.seq) return;
    alerted.current = last.seq;
    if (!alerts || !last.wicket) return;
    const body = `${last.batsman} ${dismissalText(last)}`;
    toast.error("WICKET!", { description: body });
    if (document.hidden && "Notification" in window && Notification.permission === "granted") {
      try {
        new Notification("Wicket! Krikbuzz Live", { body, icon: "/icon.svg" });
      } catch {
        // Some mobile browsers only allow notifications from a service worker.
      }
    }
  }, [last?.seq, alerts]);

  if (match.loading && !scorecard) {
    return (
      <div className="mx-auto w-full max-w-6xl space-y-4 px-3 pt-4 sm:px-4">
        <div className="h-64 animate-pulse rounded-3xl bg-muted" />
        <div className="grid gap-4 lg:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)]">
          <div className="h-96 animate-pulse rounded-2xl bg-muted" />
          <div className="h-96 animate-pulse rounded-2xl bg-muted" />
        </div>
      </div>
    );
  }

  if (!scorecard) {
    return (
      <div className="mx-auto max-w-md px-4 py-24 text-center">
        <WifiOff className="mx-auto h-10 w-10 text-muted-foreground" />
        <h1 className="mt-4 text-2xl font-bold">
          {match.error ? "Can't connect right now" : "No saved scorecard yet"}
        </h1>
        <p className="mt-2 text-muted-foreground">
          {match.error ??
            "You're offline. As soon as you're back online, the live match will load automatically."}
        </p>
        <button
          onClick={match.retry}
          className="mt-5 rounded-full bg-primary px-5 py-2.5 text-sm font-bold text-primary-foreground"
        >
          Retry
        </button>
      </div>
    );
  }

  const wicketAnnouncement =
    last && last.wicket
      ? `Wicket! ${last.batsman} is out. ${scorecard.battingTeam} ${scorecard.runs} for ${scorecard.wickets}.`
      : "";
  const scoreAnnouncement = `${scorecard.battingTeam} ${scorecard.runs} for ${scorecard.wickets}, ${scorecard.overs} overs.`;

  const panel = (tab: Tab, desktop: Tab) => ({
    id: `panel-${tab}`,
    role: "tabpanel" as const,
    "aria-label": TABS.find((t) => t.id === tab)!.label,
    className: cn(
      mobile === tab ? "block" : "hidden",
      desktop === tab ? "lg:block" : "lg:hidden",
    ),
  });

  return (
    <div className="mx-auto w-full max-w-6xl px-3 pt-3 sm:px-4 sm:pt-5">
      <p className="sr-only" aria-live="polite">
        {scoreAnnouncement}
      </p>
      <p className="sr-only" aria-live="assertive">
        {wicketAnnouncement}
      </p>

      {match.error && (
        <div
          role="alert"
          className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-2xl bg-destructive px-4 py-3 text-sm font-semibold text-destructive-foreground"
        >
          <span>{match.error}</span>
          <button
            onClick={match.retry}
            className="rounded-full bg-white/20 px-3 py-1 text-xs font-bold hover:bg-white/30"
          >
            Retry
          </button>
        </div>
      )}

      {!match.connected && !match.error && (
        <div
          role="alert"
          className="mb-3 rounded-2xl bg-destructive px-4 py-3 text-sm font-semibold text-destructive-foreground"
        >
          {!match.online
            ? `You're offline. Showing the last saved score (${scorecard.runs}/${scorecard.wickets}, ${scorecard.overs} overs). We'll catch you up once you're back online.`
            : match.dropped
              ? `Connection paused. Showing the score up to ball #${scorecard.lastSeq}. Tap Reconnect to catch up on every missed ball.`
              : `Connection lost. Showing the score up to ball #${scorecard.lastSeq}. Trying to reconnect automatically…`}
        </div>
      )}

      {match.catchUp && (
        <div
          role="status"
          className="mb-3 animate-slide-in rounded-2xl bg-four px-4 py-3 text-sm font-semibold text-white"
        >
          Back online. Caught up {match.catchUp.count} missed{" "}
          {match.catchUp.count === 1 ? "ball" : "balls"} (#{match.catchUp.from}–#
          {match.catchUp.to}), in order.
        </div>
      )}

      <Scoreboard match={match} alerts={alerts} onToggleAlerts={toggleAlerts} />

      <div className="mt-4 grid gap-x-5 gap-y-3 lg:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)] lg:items-start">
        <div className="min-w-0">
          <TabList tabs={["feed", "card"]} active={left} onSelect={select} />
          <div {...panel("feed", left)}>
            <Feed match={match} />
          </div>
          <div {...panel("card", left)}>
            <Scorecard match={match} />
          </div>
        </div>
        <div className="min-w-0 lg:sticky lg:top-4">
          <TabList tabs={["predict", "chat", "ask"]} active={right} onSelect={select} />
          <div {...panel("predict", right)}>
            <Predict match={match} />
          </div>
          <div {...panel("chat", right)}>
            <Chat match={match} />
          </div>
          <div {...panel("ask", right)}>
            <Ask match={match} />
          </div>
        </div>
      </div>

      <nav
        aria-label="Match sections"
        className="fixed inset-x-0 bottom-0 z-40 border-t bg-card/95 pb-[env(safe-area-inset-bottom)] backdrop-blur lg:hidden"
      >
        <div role="tablist" className="mx-auto grid max-w-lg grid-cols-5">
          {TABS.map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              role="tab"
              aria-selected={mobile === id}
              aria-controls={`panel-${id}`}
              onClick={() => select(id)}
              className={cn(
                "flex flex-col items-center gap-1 py-2.5 text-[11px] font-semibold",
                mobile === id ? "text-primary" : "text-muted-foreground",
              )}
            >
              <span className={cn("rounded-full px-3 py-1", mobile === id && "bg-secondary")}>
                <Icon className="h-5 w-5" />
              </span>
              {label}
            </button>
          ))}
        </div>
      </nav>
    </div>
  );
}

function TabList({
  tabs,
  active,
  onSelect,
}: {
  tabs: Tab[];
  active: Tab;
  onSelect: (t: Tab) => void;
}) {
  const onKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    const step = e.key === "ArrowRight" ? 1 : e.key === "ArrowLeft" ? -1 : 0;
    if (!step) return;
    e.preventDefault();
    const next = (tabs.indexOf(active) + step + tabs.length) % tabs.length;
    onSelect(tabs[next]);
    (e.currentTarget.children[next] as HTMLElement).focus();
  };

  return (
    <div
      role="tablist"
      onKeyDown={onKeyDown}
      className="mb-3 hidden gap-1 rounded-full bg-muted p-1 lg:flex"
    >
      {tabs.map((id) => (
        <button
          key={id}
          role="tab"
          aria-selected={active === id}
          aria-controls={`panel-${id}`}
          tabIndex={active === id ? 0 : -1}
          onClick={() => onSelect(id)}
          className={cn(
            "flex-1 rounded-full py-2 text-sm font-semibold transition",
            active === id
              ? "bg-card text-foreground shadow-sm"
              : "text-muted-foreground hover:text-foreground",
          )}
        >
          {TABS.find((t) => t.id === id)!.label}
        </button>
      ))}
    </div>
  );
}
