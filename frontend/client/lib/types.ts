export type UserRole = "FAN" | "ADMIN";

export interface User {
  id: string;
  email: string;
  name: string;
  role: UserRole;
}

export interface AuthResponse {
  token: string;
  user: User;
}

export interface Scorecard {
  matchRun: number;
  innings: number;
  battingTeam: string;
  bowlingTeam: string;
  runs: number;
  wickets: number;
  legalBalls: number;
  overs: string;
  runRate: number;
  lastSeq: number;
  target: number | null;
  nextOver: number | null;
  totalOvers: number;
}

export interface MatchSummary {
  id: string;
  title: string;
  teamA: string;
  teamB: string;
  status: string;
  totalOvers: number;
  scorecard: Scorecard;
}

export interface Ball {
  seq: number;
  matchRun: number;
  innings: number;
  overNumber: number;
  ballInOver: number;
  batsman: string;
  bowler: string;
  runs: number;
  legal: boolean;
  extraType: string | null;
  wicket: boolean;
  wicketType: string | null;
  commentary: string | null;
  createdAt: string;
}

export interface BallEvent {
  type: "ball";
  seq: number;
  ball: Ball;
  scorecard: Scorecard;
}

export interface BallsResponse {
  balls: BallEvent[];
}

export type PredictionBucket = "0-5" | "6-10" | "11+";

export interface Prediction {
  id: number;
  matchId: string;
  matchRun: number;
  innings: number;
  over: number;
  bucket: PredictionBucket;
  pointsAwarded: number | null;
  scored: boolean;
  createdAt: string;
}

export interface LeaderboardEntry {
  rank: number;
  userId: string;
  name: string;
  points: number;
  exactHits: number;
  predictionsCount: number;
}

export interface LeaderboardResponse {
  matchId: string;
  leaderboard: LeaderboardEntry[];
}

export interface ChatMessage {
  id: number;
  matchId: string;
  userId: string;
  userName: string;
  text: string;
  createdAt: string;
}

export interface ChatHistoryResponse {
  matchId: string;
  messages: ChatMessage[];
}

export interface AskResponse {
  answer: string;
}

export interface InningsSummary {
  matchId: string;
  matchRun: number;
  innings: number;
  highlights: string[];
  createdAt?: string;
}
