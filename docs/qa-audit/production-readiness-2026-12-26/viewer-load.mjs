// Bounded load against the disposable QA Compose deployment.
import assert from 'node:assert/strict';
import { setTimeout as delay } from 'node:timers/promises';

const port = process.env.QA_PORT ?? '18080';
assert.ok(['18080', '18081'].includes(port), 'Use one of the disposable QA Compose ports.');
const base = `http://127.0.0.1:${port}`;
const code = process.env.QA_VIEWER_CODE;
const [mode, countArgument] = process.argv.slice(2);
const viewers = Number(countArgument);
assert.ok(code && /^[a-z0-9-]+$/i.test(code), 'Set QA_VIEWER_CODE to a disposable viewer code.');
assert.ok(['rest', 'sse'].includes(mode), 'Choose rest or sse.');
assert.ok([10, 50, 100, 500].includes(viewers), 'Choose 10, 50, 100, or 500 viewers.');

const page = `${base}/api/v1/viewer/${encodeURIComponent(code)}`;
const warmup = await fetch(`${page}/standings`, { signal: AbortSignal.timeout(10_000) });
assert.equal(warmup.status, 200, 'The disposable tournament must exist before taking measurements.');
await warmup.arrayBuffer();

const controllers = Array.from({ length: viewers }, () => new AbortController());

async function request(controller) {
  const started = performance.now();
  const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(20_000)]);
  try {
    const response = await fetch(`${page}/${mode === 'sse' ? 'stream' : 'standings'}`, { signal });
    if (mode === 'rest' || !response.ok) {
      await response.arrayBuffer();
    } else {
      assert.match(response.headers.get('content-type') ?? '', /^text\/event-stream/);
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let frame = '';
      while (!/\r?\n\r?\n/.test(frame)) {
        const { value, done } = await reader.read();
        assert.ok(!done && frame.length < 16_384, 'The server did not send an initial SSE frame.');
        frame += decoder.decode(value, { stream: true });
      }
      assert.match(frame, /(?:^|\n)event:\s*CONNECTED(?:\r?\n)/);
      reader.releaseLock();
    }
    return { status: String(response.status), latencyMs: performance.now() - started };
  } catch (error) {
    return { status: error.cause?.code ?? error.name, latencyMs: performance.now() - started };
  }
}

const started = performance.now();
let results;
let wallMs;
try {
  results = await Promise.all(controllers.map(request));
  wallMs = performance.now() - started;
  if (mode === 'sse') await delay(3_000);
} finally {
  controllers.forEach((controller) => controller.abort());
}

const statuses = {};
for (const { status } of results) statuses[status] = (statuses[status] ?? 0) + 1;
const successful = results.filter(({ status }) => status === '200')
  .map(({ latencyMs }) => latencyMs).sort((a, b) => a - b);
const rounded = (value) => Number(value.toFixed(1));
const percentile = (fraction) => successful.length
  ? rounded(successful[Math.ceil(successful.length * fraction) - 1])
  : null;
console.log(JSON.stringify({
  mode, viewers, statuses, measuredWallMs: rounded(wallMs),
  successfulLatencyMs: { p50: percentile(0.5), p95: percentile(0.95), max: percentile(1) },
}));
if (successful.length !== viewers) process.exitCode = 1;
