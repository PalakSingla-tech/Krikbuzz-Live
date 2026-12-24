import { Send } from "lucide-react";
import { FormEvent, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { LiveMatch } from "@/hooks/use-live-match";
import { api, ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import type { ChatMessage } from "@/lib/types";
import { cn } from "@/lib/utils";

function mergeSorted(existing: ChatMessage[], incoming: ChatMessage[]): ChatMessage[] {
  const byId = new Map<number, ChatMessage>();
  for (const m of existing) byId.set(m.id, m);
  for (const m of incoming) byId.set(m.id, m);
  return [...byId.values()]
    .sort((a, b) => {
      const tDiff = new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
      return tDiff !== 0 ? tDiff : a.id - b.id;
    })
    .slice(-100);
}

export function Chat({ match }: { match: LiveMatch }) {
  const user = useAuth();
  const { matchId, liveChatMessage, connected } = match;
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [text, setText] = useState("");
  const [error, setError] = useState("");
  const list = useRef<HTMLUListElement>(null);
  const stick = useRef(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    api
      .getChatHistory(matchId, 50)
      .then((res) => {
        if (active) {
          stick.current = true;
          setMessages((prev) => mergeSorted(prev, res.messages));
        }
      })
      .catch(() => {
        if (active) setError("Could not load chat history.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [matchId]);

  useEffect(() => {
    if (!liveChatMessage || liveChatMessage.matchId !== matchId) return;
    setMessages((prev) => mergeSorted(prev, [liveChatMessage]));
  }, [liveChatMessage, matchId]);

  const lastId = messages[messages.length - 1]?.id;
  useEffect(() => {
    if (stick.current && list.current) {
      list.current.scrollTop = list.current.scrollHeight;
    }
  }, [lastId, loading]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = text.trim();
    if (!trimmed || sending) return;
    setSending(true);
    setError("");
    try {
      const saved = await api.postChat(matchId, trimmed);
      stick.current = true;
      setMessages((prev) => mergeSorted(prev, [saved]));
      setText("");
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 429) {
          setError("Rate limit hit (max 5 messages / 10s). Wait a moment and retry.");
        } else if (err.status === 422) {
          setError("Message blocked by moderation — please keep it respectful.");
        } else if (err.status === 401) {
          setError("Please log in again to send messages.");
        } else {
          setError(err.message);
        }
      } else {
        setError("Failed to send message.");
      }
    } finally {
      setSending(false);
    }
  };

  return (
    <section className="flex h-[min(60vh,34rem)] min-h-80 flex-col overflow-hidden rounded-2xl border bg-card">
      <div className="flex items-center justify-between border-b px-4 py-3">
        <h2 className="text-lg font-bold">Fan chat</h2>
        <span className="text-[11px] font-medium text-muted-foreground">
          5 msgs / 10s · AI moderated
        </span>
      </div>
      <ul
        ref={list}
        role="log"
        aria-label="Chat messages"
        aria-live="off"
        tabIndex={0}
        onScroll={(e) => {
          const el = e.currentTarget;
          stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 60;
        }}
        className="flex-1 space-y-3 overflow-y-auto p-4"
      >
        {loading ? (
          <li className="space-y-2">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-12 animate-pulse rounded-2xl bg-muted" />
            ))}
          </li>
        ) : messages.length === 0 ? (
          <li className="pt-10 text-center text-sm text-muted-foreground">
            No messages yet. Start the buzz.
          </li>
        ) : (
          messages.map((m) => (
            <li
              key={m.id}
              className={cn(
                "flex items-start gap-2 text-sm",
                m.userId === user?.id && "flex-row-reverse",
              )}
            >
              <div
                className={cn(
                  "max-w-[85%] rounded-2xl px-3 py-2",
                  m.userId === user?.id
                    ? "bg-primary text-primary-foreground"
                    : "bg-muted",
                )}
              >
                <p className="text-xs font-bold opacity-70">{m.userName}</p>
                <p>{m.text}</p>
              </div>
            </li>
          ))
        )}
      </ul>
      {error && (
        <p
          role="alert"
          className="bg-destructive/10 px-4 py-2 text-sm font-medium text-destructive"
        >
          {error}
        </p>
      )}
      {user ? (
        <form onSubmit={submit} className="flex gap-2 border-t p-3">
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            maxLength={500}
            aria-label="Your message"
            placeholder="Say something…"
            className="min-w-0 flex-1 rounded-full border border-input bg-background px-4 py-2.5 text-base sm:text-sm"
          />
          <button
            disabled={!text.trim() || !connected || sending}
            aria-label="Send message"
            className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-primary text-primary-foreground disabled:opacity-40"
          >
            <Send className="h-4 w-4" />
          </button>
        </form>
      ) : (
        <p className="border-t p-4 text-center text-sm">
          <Link to="/login" className="font-bold text-primary underline">
            Log in
          </Link>{" "}
          to join the chat.
        </p>
      )}
    </section>
  );
}
