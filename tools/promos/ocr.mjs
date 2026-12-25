/** Tesseract with a few workers for blocks of text and one or two for single lines. */
import { createScheduler, createWorker } from 'tesseract.js';

async function pool(size, mode, cacheDir) {
  const scheduler = createScheduler();
  await Promise.all(Array.from({ length: size }, async () => {
    const worker = await createWorker('pol', 1, { cachePath: cacheDir });
    await worker.setParameters({ tessedit_pageseg_mode: mode, user_defined_dpi: '200' });
    scheduler.addWorker(worker);
  }));
  return scheduler;
}

/** `block(png)` → text; `line(png)` → `{ text, confidence }`. A null picture reads as nothing. */
export async function createOcr({ cacheDir, workers = 4 } = {}) {
  const lines = Math.max(1, Math.floor(workers / 2));
  // One after the other: the first worker downloads the language model the rest take from the cache.
  const blockPool = await pool(Math.max(1, workers - lines), '6', cacheDir);
  const linePool = await pool(lines, '7', cacheDir);
  return {
    block: async (png) => (png ? (await blockPool.addJob('recognize', png)).data.text.trim() : ''),
    line: async (png) => {
      if (!png) return { text: '', confidence: 0 };
      const { data } = await linePool.addJob('recognize', png);
      return { text: data.text.trim(), confidence: data.confidence };
    },
    close: () => Promise.all([blockPool.terminate(), linePool.terminate()]),
  };
}
