import { ArrowUp, Mic } from "lucide-react";
import { FormEvent, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { LiveMatch } from "@/hooks/use-live-match";
import { api, ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { cn } from "@/lib/utils";

const SUGGESTIONS = [
  "Who is the top scorer?",
  "What is the score?",
  "Who is the top wicket-taker?",
  "How many sixes?",
];

interface SpeechRecognitionInstance {
  lang: string;
  onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start: () => void;
}

const getSpeechRecognition = (): (new () => SpeechRecognitionInstance) | null => {
  const w = window as unknown as {
    SpeechRecognition?: new () => SpeechRecognitionInstance;
    webkitSpeechRecognition?: new () => SpeechRecognitionInstance;
  };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
};

interface ThreadEntry {
  id: number;
  q: string;
  answer: string;
  grounded: boolean;
  seq: number;
}

export function Ask({ match }: { match: LiveMatch }) {
  const user = useAuth();
  const [question, setQuestion] = useState("");
  const [thread, setThread] = useState<ThreadEntry[]>([]);
  const [listening, setListening] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const listRef = useRef<HTMLUListElement>(null);
  const SpeechCtor = getSpeechRecognition();

  useEffect(() => {
    if (listRef.current) {
      listRef.current.scrollTop = listRef.current.scrollHeight;
    }
  }, [thread.length, busy]);

  const submitQuestion = async (raw: string) => {
    const q = raw.trim();
    if (!q || busy) return;
    if (!user) {
      setError("Please log in to ask the match.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const res = await api.askMatch(match.matchId, q);
      const isRefusal = res.answer.toLowerCase().includes("don't have enough data");
      setThread((prev) =>
        [
          ...prev,
          {
            id: Date.now(),
            q,
            answer: res.answer,
            grounded: !isRefusal,
            seq: match.scorecard?.lastSeq ?? 0,
          },
        ].slice(-10),
      );
      setQuestion("");
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        setError("Please log in again to ask the match.");
      } else {
        setError(err instanceof Error ? err.message : "Could not get an answer.");
      }
    } finally {
      setBusy(false);
    }
  };

  const listen = () => {
    if (!SpeechCtor) return;
    const rec = new SpeechCtor();
    rec.lang = "en-IN";
    // Populate the input box without auto-submitting so the fan can confirm first
    rec.onresult = (e) => {
      const transcript = e.results[0]?.[0]?.transcript ?? "";
      if (transcript) setQuestion(transcript);
    };
    rec.onerror = () =>
      setError("Couldn't hear you. Check microphone access or type instead.");
    rec.onend = () => setListening(false);
    setError("");
    setListening(true);
    rec.start();
  };

  return (
    <section className="rounded-2xl border bg-card p-4">
      <h2 className="text-lg font-bold">Ask the match</h2>
      <p className="text-xs text-muted-foreground">
        Grounded strictly in stored ball data — refuses anything it can't verify.
      </p>

      <form
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          submitQuestion(question);
        }}
        className="mt-3 flex gap-2"
      >
        <input
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          maxLength={300}
          aria-label="Your question"
          placeholder={listening ? "Listening…" : "Who is the top scorer?"}
          className="min-w-0 flex-1 rounded-full border border-input bg-background px-4 py-2.5 text-base sm:text-sm"
        />
        {SpeechCtor && (
          <button
            type="button"
            onClick={listen}
            disabled={listening || busy}
            aria-label="Ask by voice"
            title="Voice input"
            className={cn(
              "grid h-11 w-11 shrink-0 place-items-center rounded-full border",
              listening && "animate-pulse bg-destructive text-white",
            )}
          >
            <Mic className="h-4 w-4" />
          </button>
        )}
        <button
          disabled={!question.trim() || busy || !user}
          aria-label="Ask"
          className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-primary text-primary-foreground disabled:opacity-40"
        >
          <ArrowUp className="h-4 w-4" />
        </button>
      </form>

      {!user && (
        <p className="mt-2 text-xs text-muted-foreground">
          <Link to="/login" className="font-bold text-primary underline">
            Log in
          </Link>{" "}
          to ask questions about this match.
        </p>
      )}

      {error && (
        <p role="alert" className="mt-2 text-sm text-destructive">
          {error}
        </p>
      )}

      <div className="mt-3 flex flex-wrap gap-2">
        {SUGGESTIONS.map((s) => (
          <button
            key={s}
            disabled={busy}
            onClick={() => (user ? submitQuestion(s) : setQuestion(s))}
            className="rounded-full bg-secondary px-3 py-1.5 text-xs font-semibold text-secondary-foreground hover:bg-accent disabled:opacity-50"
          >
            {s}
          </button>
        ))}
      </div>

      <ul
        ref={listRef}
        aria-live="polite"
        className="mt-4 max-h-96 space-y-3 overflow-y-auto pr-1"
      >
        {!thread.length && !busy && (
          <li className="py-6 text-center text-sm text-muted-foreground">
            Your grounded answers will show up here.
          </li>
        )}
        {thread.map((t) => (
          <li key={t.id} className="animate-slide-in">
            <p className="ml-auto w-fit max-w-[90%] rounded-2xl bg-ink px-3 py-2 text-sm text-white">
              {t.q}
            </p>
            <div
              className={cn(
                "mt-1.5 max-w-[95%] rounded-2xl px-3 py-2 text-sm",
                t.grounded
                  ? "bg-muted"
                  : "border border-dashed border-destructive/50",
              )}
            >
              <p>{t.answer}</p>
              <p className="mt-1 text-[11px] text-muted-foreground">
                {t.grounded ? `Verified from match data up to #${t.seq}` : "Refused — not in match data"}
              </p>
            </div>
          </li>
        ))}
        {busy && (
          <li className="animate-pulse rounded-2xl bg-muted px-3 py-2 text-sm text-muted-foreground">
            Checking match facts…
          </li>
        )}
      </ul>
    </section>
  );
}
