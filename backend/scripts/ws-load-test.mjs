/**
 * Real 50-client WebSocket fan-out latency (<1s) + reconnect replay test.
 * Run against a live backend (default http://localhost:8080):
 *   node scripts/ws-load-test.mjs
 *
 * Requires Node 22+ (uses built-in global WebSocket; zero npm packages needed).
 */

const BASE_HTTP = process.env.API_URL ?? "http://localhost:8080";
const BASE_WS = BASE_HTTP.replace(/^http/, "ws");
const MATCH_ID = process.env.MATCH_ID ?? "demo";
const CLIENT_COUNT = Number(process.env.CLIENTS ?? 50);

let WS = globalThis.WebSocket;
if (typeof WS !== "function") {
  try {
    ({ default: WS } = await import("ws"));
  } catch {
    console.error(
      "Your Node version does not have built-in WebSocket. Run:\n  npm install --no-save ws\nand re-run:\n  node scripts/ws-load-test.mjs",
    );
    process.exit(1);
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function getCurrentLastSeq() {
  const res = await fetch(`${BASE_HTTP}/api/matches`);
  if (!res.ok) throw new Error(`GET /api/matches failed: ${res.status}`);
  const matches = await res.json();
  const match = matches.find((m) => m.id === MATCH_ID);
  if (!match) throw new Error(`Match '${MATCH_ID}' not found`);
  return match.scorecard.lastSeq;
}

function connectClient(since) {
  return new Promise((resolve, reject) => {
    const ws = new WS(`${BASE_WS}/ws?matchId=${encodeURIComponent(MATCH_ID)}&since=${since}`);
    const received = [];
    const timer = setTimeout(() => {
      ws.close();
      reject(new Error("WebSocket open timeout"));
    }, 5000);
    ws.onopen = () => {
      clearTimeout(timer);
      resolve({ ws, received });
    };
    ws.onerror = () => {
      clearTimeout(timer);
      reject(new Error("WebSocket connection error"));
    };
    ws.onmessage = (ev) => {
      try {
        const msg = JSON.parse(ev.data);
        if (msg.type === "ball") {
          received.push({ seq: msg.seq, at: Date.now() });
        }
      } catch {
        // ignore non-JSON frames
      }
    };
  });
}

async function runFanOutTest() {
  const startSeq = await getCurrentLastSeq();
  console.log(`\n[1/2] Opening ${CLIENT_COUNT} concurrent WebSocket clients at since=${startSeq}...`);

  const clients = await Promise.all(
    Array.from({ length: CLIENT_COUNT }, () => connectClient(startSeq)),
  );

  // Wait up to 8s for at least one live ball to arrive at ALL 50 clients
  let targetSeq = null;
  const deadline = Date.now() + 8000;
  while (Date.now() < deadline) {
    if (targetSeq === null) {
      const sample = clients.find((c) => c.received.some((r) => r.seq > startSeq));
      if (sample) targetSeq = sample.received.find((r) => r.seq > startSeq).seq;
    }
    if (targetSeq !== null) {
      const doneCount = clients.filter((c) => c.received.some((r) => r.seq === targetSeq)).length;
      if (doneCount === CLIENT_COUNT) break;
    }
    await sleep(25);
  }

  const arrivals = [];
  let duplicates = 0;
  for (const c of clients) {
    const seen = new Set();
    for (const r of c.received) {
      if (seen.has(r.seq)) duplicates++;
      seen.add(r.seq);
    }
    const hit = c.received.find((r) => r.seq === targetSeq);
    if (hit) arrivals.push(hit.at);
    c.ws.close();
  }

  if (targetSeq === null || arrivals.length !== CLIENT_COUNT) {
    throw new Error(`Fan-out FAILED: received ${arrivals.length}/${CLIENT_COUNT} for seq=${targetSeq}`);
  }

  arrivals.sort((a, b) => a - b);
  const spreadMs = arrivals[arrivals.length - 1] - arrivals[0];
  const p95Ms = arrivals[Math.floor(arrivals.length * 0.95) - 1] - arrivals[0];
  console.log(
    `  PASS: ${arrivals.length}/${CLIENT_COUNT} clients got seq=${targetSeq} | spread=${spreadMs}ms | p95=${p95Ms}ms | duplicates=${duplicates}`,
  );
  if (spreadMs >= 1000 || duplicates > 0) {
    throw new Error(`Fan-out SLA FAILED: spread=${spreadMs}ms (must be <1000ms), duplicates=${duplicates}`);
  }
  return targetSeq;
}

async function runReconnectReplayTest(lastSeq) {
  console.log(`\n[2/2] Reconnect replay test from since=${lastSeq} (waiting ~8s for missed balls)...`);
  await sleep(8000);

  const client = await connectClient(lastSeq);
  await sleep(1500);
  const expectedTop = await getCurrentLastSeq();
  client.ws.close();

  const seqs = client.received.map((r) => r.seq);
  if (seqs.length === 0) {
    throw new Error("Replay FAILED: no balls received after reconnect");
  }
  const unique = new Set(seqs);
  if (unique.size !== seqs.length) {
    throw new Error(`Replay FAILED: duplicate seq values detected: ${seqs.join(", ")}`);
  }
  for (let i = 1; i < seqs.length; i++) {
    if (seqs[i] !== seqs[i - 1] + 1) {
      throw new Error(`Replay FAILED: gap or out-of-order seq: ${seqs.join(", ")}`);
    }
  }
  if (seqs[0] !== lastSeq + 1) {
    throw new Error(`Replay FAILED: expected first replayed seq ${lastSeq + 1}, got ${seqs[0]}`);
  }
  console.log(
    `  PASS: Replayed ${seqs.length} missed balls (#${seqs[0]}..#${seqs[seqs.length - 1]}, backend at #${expectedTop}) in exact order with 0 gaps and 0 duplicates`,
  );
}

try {
  const seq = await runFanOutTest();
  await runReconnectReplayTest(seq);
  console.log("\nALL WEBSOCKET TESTS PASSED\n");
} catch (err) {
  console.error(`\nFAILED: ${err.message}\n`);
  process.exit(1);
}
