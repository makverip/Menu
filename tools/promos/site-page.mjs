/**
 * A page of a chain's site as a visitor sees it, for a site that builds its pages in the browser: opened
 * once by the Chrome of this computer, without a window and in an empty profile of its own.
 */
import { execFile } from 'node:child_process';
import { access, mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const TIMEOUT_MS = 90_000;
/** How long the page may take to put itself together; waiting for the network does not count. */
const PAGE_TIME_MS = 20_000;

/** Where Chrome may be; PROMO_CHROME names another place. */
const placesOfChrome = ({ PROMO_CHROME, ProgramFiles, LOCALAPPDATA, PATH = '' }, platform) => {
  if (PROMO_CHROME) return [PROMO_CHROME];
  if (platform === 'win32') return [ProgramFiles, LOCALAPPDATA].filter(Boolean).map((dir) => join(dir, 'Google/Chrome/Application/chrome.exe'));
  return PATH.split(':').filter(Boolean).flatMap((dir) => ['google-chrome', 'google-chrome-stable', 'chromium'].map((name) => join(dir, name)));
};

export async function findChrome(env = process.env, platform = process.platform) {
  for (const path of placesOfChrome(env, platform)) {
    if (await access(path).then(() => true, () => false)) return path;
  }
  throw new Error('Chrome is not installed, and the page is only put together in a browser');
}

/** The HTML of `url` after its scripts have run. */
export async function openPage(url) {
  const chrome = await findChrome();
  const profile = await mkdtemp(join(tmpdir(), 'leaflet-page-'));
  try {
    return await new Promise((resolve, reject) => {
      const args = ['--headless=new', '--disable-gpu', '--no-first-run', '--disable-extensions', '--lang=pl-PL', `--user-data-dir=${profile}`, `--virtual-time-budget=${PAGE_TIME_MS}`, '--dump-dom', url];
      execFile(chrome, args, { encoding: 'utf8', timeout: TIMEOUT_MS, maxBuffer: 64 * 1024 * 1024, windowsHide: true }, (error, html) => {
        if (html) resolve(html);
        else reject(new Error(`${url} was not opened: ${error ? (error.killed ? 'it took too long' : error.message.split('\n')[0]) : 'the page is empty'}`));
      });
    });
  } finally {
    // Chrome may hold its files for a moment after it has answered.
    await rm(profile, { recursive: true, force: true, maxRetries: 10, retryDelay: 300 }).catch(() => {});
  }
}
