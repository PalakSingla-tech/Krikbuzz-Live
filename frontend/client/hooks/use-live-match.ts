import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "@/lib/api";
import { load, save } from "@/lib/storage";
import type {
  Ball,
  BallEvent,
  ChatMessage,
  InningsSummary,
  MatchSummary,
  Scorecard,
} from "@/lib/types";

export interface CatchUp {
  count: number;
  from: number;
  to: number;
}

interface Snapshot {
  match: MatchSummary;
  scorecard: Scorecard;
  balls: Ball[];
}

const MAX_BALLS_IN_MEMORY = 240;
const INITIAL_HISTORY_WINDOW = 120;

function snapshotKey(matchId: string) {
  return `krikbuzz_snapshot_${matchId}`;
}

export function useLiveMatch(matchId = "demo") {
  const [matchInfo, setMatchInfo] = useState<MatchSummary | null>(() =>
    load<Snapshot | null>(snapshotKey(matchId), null)?.match ?? null,
  );
  const [scorecard, setScorecard] = useState<Scorecard | null>(() =>
    load<Snapshot | null>(snapshotKey(matchId), null)?.scorecard ?? null,
  );
  const [balls, setBalls] = useState<Ball[]>(() =>
    load<Snapshot | null>(snapshotKey(matchId), null)?.balls ?? [],
  );
  const [summary, setSummary] = useState<InningsSummary | null>(null);
  const [online, setOnline] = useState(() => navigator.onLine);
  const [dropped, setDropped] = useState(false);
  const [wsConnected, setWsConnected] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [catchUp, setCatchUp] = useState<CatchUp | null>(null);
  const [writingSeq, setWritingSeq] = useState(0);
  const [leaderboardTick, setLeaderboardTick] = useState(0);
  const [liveChatMessage, setLiveChatMessage] = useState<ChatMessage | null>(null);

  const lastSeqRef = useRef<number>(0);
  const matchInfoRef = useRef<MatchSummary | null>(matchInfo);
  const replayingAfterDropRef = useRef(false);
  const dropFromSeqRef = useRef<number | null>(null);
  const retryCountRef = useRef(0);
  const catchUpTimerRef = useRef<number | undefined>(undefined);
  const writingTimerRef = useRef<number | undefined>(undefined);

  matchInfoRef.current = matchInfo;

  const persistSnapshot = useCallback(
    (nextMatch: MatchSummary | null, nextScorecard: Scorecard, nextBalls: Ball[]) => {
      if (!nextMatch) return;
      save<Snapshot>(snapshotKey(matchId), {
        match: nextMatch,
        scorecard: nextScorecard,
        balls: nextBalls.slice(-80),
      });
    },
    [matchId],
  );

  const applyBallEvent = useCallback(
    (event: BallEvent, isCatchUpCandidate: boolean) => {
      if (event.seq <= lastSeqRef.current) return;
      lastSeqRef.current = event.seq;

      setScorecard(event.scorecard);
      setMatchInfo((prev) => (prev ? { ...prev, scorecard: event.scorecard } : prev));
      setBalls((prev) => {
        // When the demo match loops to a new matchRun, start a fresh ball list while seq keeps climbing
        const sameRun =
          prev.length === 0 || prev[prev.length - 1].matchRun === event.ball.matchRun;
        const base = sameRun ? prev : [];
        if (base.some((b) => b.seq === event.ball.seq)) return base;
        const next = [...base, event.ball].slice(-MAX_BALLS_IN_MEMORY);
        persistSnapshot(matchInfoRef.current, event.scorecard, next);
        return next;
      });

      if (isCatchUpCandidate && dropFromSeqRef.current !== null) {
        const from = dropFromSeqRef.current + 1;
        const to = event.seq;
        const count = to - from + 1;
        if (count > 0) {
          setCatchUp({ count, from, to });
          window.clearTimeout(catchUpTimerRef.current);
          catchUpTimerRef.current = window.setTimeout(() => {
            setCatchUp(null);
          }, 7000);
        }
      } else if (!event.ball.commentary) {
        setWritingSeq(event.seq);
        window.clearTimeout(writingTimerRef.current);
        writingTimerRef.current = window.setTimeout(() => setWritingSeq(0), 6000);
      }
    },
    [persistSnapshot],
  );

  // Browser online/offline tracking
  useEffect(() => {
    const onOnline = () => setOnline(true);
    const onOffline = () => {
      setOnline(false);
      setWsConnected(false);
      if (dropFromSeqRef.current === null && lastSeqRef.current > 0) {
        dropFromSeqRef.current = lastSeqRef.current;
        replayingAfterDropRef.current = true;
      }
    };
    window.addEventListener("online", onOnline);
    window.addEventListener("offline", onOffline);
    return () => {
      window.removeEventListener("online", onOnline);
      window.removeEventListener("offline", onOffline);
    };
  }, []);

  // Initial REST snapshot + WebSocket lifecycle
  const [reloadNonce, setReloadNonce] = useState(0);
  const retry = useCallback(() => setReloadNonce((n) => n + 1), []);

  useEffect(() => {
    let cancelled = false;
    let ws: WebSocket | undefined;
    let reconnectTimer: number | undefined;
    let closedByUs = false;

    const connectWs = () => {
      if (cancelled || dropped || !navigator.onLine) return;
      const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
      const url = `${protocol}//${window.location.host}/ws?matchId=${encodeURIComponent(
        matchId,
      )}&since=${lastSeqRef.current}`;

      ws = new WebSocket(url);

      ws.onopen = () => {
        if (cancelled) return;
        setWsConnected(true);
        setError(null);
        retryCountRef.current = 0;
        if (replayingAfterDropRef.current) {
          // Clear the drop flag shortly after opening so replayed balls group cleanly
          window.setTimeout(() => {
            replayingAfterDropRef.current = false;
            dropFromSeqRef.current = null;
          }, 1500);
        }
      };

      ws.onmessage = (ev) => {
        if (cancelled) return;
        let msg: Record<string, unknown>;
        try {
          msg = JSON.parse(ev.data) as Record<string, unknown>;
        } catch {
          return;
        }
        const type = msg.type;
        if (type === "ball") {
          applyBallEvent(msg as unknown as BallEvent, replayingAfterDropRef.current);
        } else if (type === "commentary") {
          const seq = Number(msg.seq);
          const text = typeof msg.text === "string" ? msg.text : "";
          if (!Number.isNaN(seq) && text) {
            setBalls((prev) =>
              prev.map((b) => (b.seq === seq ? { ...b, commentary: text } : b)),
            );
            setWritingSeq((cur) => (cur === seq ? 0 : cur));
          }
        } else if (type === "chat" && msg.message) {
          setLiveChatMessage(msg.message as ChatMessage);
        } else if (type === "leaderboard_update") {
          setLeaderboardTick((t) => t + 1);
        } else if (type === "summary") {
          setSummary({
            matchId: String(msg.matchId ?? matchId),
            matchRun: Number(msg.matchRun ?? 1),
            innings: Number(msg.innings ?? 1),
            highlights: Array.isArray(msg.highlights) ? (msg.highlights as string[]) : [],
          });
        }
      };

      ws.onclose = () => {
        if (cancelled) return;
        setWsConnected(false);
        if (closedByUs || dropped) return;
        if (dropFromSeqRef.current === null && lastSeqRef.current > 0) {
          dropFromSeqRef.current = lastSeqRef.current;
          replayingAfterDropRef.current = true;
        }
        const delay = Math.min(1000 * 2 ** retryCountRef.current, 15000) + Math.random() * 500;
        retryCountRef.current++;
        reconnectTimer = window.setTimeout(connectWs, delay);
      };

      ws.onerror = () => {
        // onclose handles reconnect
      };
    };

    const bootstrap = async () => {
      if (dropped) {
        setLoading(false);
        setWsConnected(false);
        return;
      }
      if (!navigator.onLine) {
        setLoading(false);
        setWsConnected(false);
        return;
      }

      try {
        if (lastSeqRef.current === 0) {
          setLoading(true);
          const matches = await api.getMatches();
          if (cancelled) return;
          const match = matches.find((m) => m.id === matchId) ?? matches[0];
          if (!match) {
            setError("No live match is available right now.");
            setLoading(false);
            return;
          }
          setMatchInfo(match);
          setScorecard(match.scorecard);
          matchInfoRef.current = match;

          const startSince = Math.max(0, match.scorecard.lastSeq - INITIAL_HISTORY_WINDOW);
          const [history, latestSummary] = await Promise.all([
            api.getBallsSince(match.id, startSince),
            api.getLatestSummary(match.id).catch(() => null),
          ]);
          if (cancelled) return;

          const runBalls = history.balls
            .map((e) => e.ball)
            .filter((b) => b.matchRun === match.scorecard.matchRun)
            .slice(-MAX_BALLS_IN_MEMORY);
          const latestSeq =
            history.balls.length > 0
              ? history.balls[history.balls.length - 1].seq
              : match.scorecard.lastSeq;
          lastSeqRef.current = latestSeq;
          setBalls(runBalls);
          setSummary(latestSummary);
          persistSnapshot(match, match.scorecard, runBalls);
          setError(null);
        }
        setLoading(false);
        connectWs();
      } catch (err) {
        if (cancelled) return;
        setLoading(false);
        setError("Couldn't connect to the live match right now. Please try again.");
      }
    };

    bootstrap();

    return () => {
      cancelled = true;
      closedByUs = true;
      window.clearTimeout(reconnectTimer);
      ws?.close();
    };
  }, [matchId, dropped, online, reloadNonce, applyBallEvent, persistSnapshot]);

  useEffect(() => {
    return () => {
      window.clearTimeout(catchUpTimerRef.current);
      window.clearTimeout(writingTimerRef.current);
    };
  }, []);

  const toggleDrop = useCallback(() => {
    setDropped((prev) => {
      const next = !prev;
      if (next) {
        // Real disconnect: remember last seq so reconnect replays every missed ball from Spring Boot
        dropFromSeqRef.current = lastSeqRef.current;
        replayingAfterDropRef.current = true;
        setWsConnected(false);
      }
      return next;
    });
  }, []);

  const connected = online && !dropped && wsConnected;

  return {
    matchId,
    matchInfo,
    scorecard,
    balls,
    summary,
    loading,
    error,
    retry,
    connected,
    online,
    dropped,
    toggleDrop,
    catchUp,
    writingSeq,
    leaderboardTick,
    liveChatMessage,
    lastSeq: lastSeqRef.current,
  };
}

export type LiveMatch = ReturnType<typeof useLiveMatch>;
