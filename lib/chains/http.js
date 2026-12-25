/** Unhurried reading of the chains' public pages: one request at a time per site, with a pause. */

const USER_AGENT = 'Mozilla/5.0 (compatible; LeafletReader/1.0)';
const PAUSE_MS = 300;

/** host → when its last request is over and paused for. */
const queues = new Map();

async function inTurn(host, work, pauseMs) {
  const before = queues.get(host) ?? Promise.resolve();
  const mine = before.then(work);
  queues.set(host, mine.catch(() => {}).then(() => new Promise((done) => setTimeout(done, pauseMs))));
  return mine;
}

async function request(url, { fetchImpl = fetch, timeoutMs = 30_000, pauseMs = PAUSE_MS } = {}) {
  return inTurn(new URL(url).host, async () => {
    const res = await fetchImpl(url, {
      headers: { 'User-Agent': USER_AGENT, 'Accept-Language': 'pl-PL,pl;q=0.9' },
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!res.ok) throw new Error(`HTTP ${res.status} ${url}`);
    return Buffer.from(await res.arrayBuffer());
  }, fetchImpl === fetch ? pauseMs : 0);
}

/** The body as text; throws on anything but a 2xx answer. */
export async function fetchText(url, options) {
  return (await request(url, options)).toString('utf8');
}

export const fetchBytes = request;
