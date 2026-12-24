import type {
  AskResponse,
  AuthResponse,
  BallEvent,
  BallsResponse,
  ChatHistoryResponse,
  ChatMessage,
  InningsSummary,
  LeaderboardResponse,
  MatchSummary,
  Prediction,
  PredictionBucket,
} from "./types";

const TOKEN_KEY = "krikbuzz_token";

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export function getStoredToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string | null) {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token);
    else localStorage.removeItem(TOKEN_KEY);
  } catch {
    // ignore storage errors
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body !== undefined && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const token = getStoredToken();
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  const res = await fetch(`/api${path}`, { ...init, headers });
  if (res.status === 204) {
    return undefined as T;
  }

  let data: unknown = null;
  const text = await res.text();
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }

  if (!res.ok) {
    const errObj = data && typeof data === "object" ? (data as Record<string, unknown>) : null;
    const message =
      (errObj && typeof errObj.error === "string" && errObj.error) ||
      (errObj && typeof errObj.message === "string" && errObj.message) ||
      res.statusText ||
      `Request failed (${res.status})`;
    throw new ApiError(res.status, message);
  }

  return data as T;
}

export const api = {
  signup(name: string, email: string, password: string) {
    return request<AuthResponse>("/auth/signup", {
      method: "POST",
      body: JSON.stringify({ name, email, password }),
    });
  },

  login(email: string, password: string) {
    return request<AuthResponse>("/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
  },

  getMatches() {
    return request<MatchSummary[]>("/matches");
  },

  getBallsSince(matchId: string, since: number) {
    return request<BallsResponse>(`/matches/${encodeURIComponent(matchId)}/balls?since=${since}`);
  },

  simulateBall(matchId: string) {
    return request<BallEvent>(`/matches/${encodeURIComponent(matchId)}/simulate`, {
      method: "POST",
    });
  },

  placePrediction(matchId: string, innings: number, over: number, bucket: PredictionBucket) {
    return request<Prediction>(`/matches/${encodeURIComponent(matchId)}/predictions`, {
      method: "POST",
      body: JSON.stringify({ innings, over, bucket }),
    });
  },

  getMyPredictions(matchId: string) {
    return request<Prediction[]>(`/matches/${encodeURIComponent(matchId)}/predictions/me`);
  },

  getLeaderboard(matchId: string) {
    return request<LeaderboardResponse>(`/matches/${encodeURIComponent(matchId)}/leaderboard`);
  },

  getChatHistory(matchId: string, limit = 50) {
    return request<ChatHistoryResponse>(
      `/matches/${encodeURIComponent(matchId)}/chat?limit=${limit}`,
    );
  },

  postChat(matchId: string, text: string) {
    return request<ChatMessage>(`/matches/${encodeURIComponent(matchId)}/chat`, {
      method: "POST",
      body: JSON.stringify({ text }),
    });
  },

  askMatch(matchId: string, question: string) {
    return request<AskResponse>(`/matches/${encodeURIComponent(matchId)}/ask`, {
      method: "POST",
      body: JSON.stringify({ question }),
    });
  },

  async getLatestSummary(matchId: string): Promise<InningsSummary | null> {
    const res = await request<InningsSummary | undefined>(
      `/matches/${encodeURIComponent(matchId)}/summary`,
    );
    return res ?? null;
  },
};
