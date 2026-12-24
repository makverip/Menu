/**
 * Switches a chain's offers on or off at the server, or the kind of pictures shown with them. A phone sees it when the app is opened,
 * or within ten minutes while it stays open; nothing has to be deployed and no app updated.
 *
 *   node tools/promos/switch.mjs                         what is on now
 *   node tools/promos/switch.mjs biedronka photos cutout   cut-out products instead of leaflet photos
 *   node tools/promos/switch.mjs biedronka photos leaflet  back to the leaflet photos
 *   node tools/promos/switch.mjs biedronka photos off      no pictures of the chain at all
 *   node tools/promos/switch.mjs all offers on
 *
 * Needs PROMO_ADMIN_TOKEN in the environment. The same can be done from GitHub: Actions → "Chain switch".
 */
import { CHAINS, PHOTO_MODES } from '../../lib/chains/feed.js';

const url = process.env.PROMO_PUSH_URL || 'https://menu-spizarnia.vercel.app/api/promos';
const token = process.env.PROMO_ADMIN_TOKEN;

async function ask(address, options = {}) {
  const res = await fetch(address, { ...options, headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, signal: AbortSignal.timeout(20_000) });
  if (!res.ok) throw new Error(`the server answered ${res.status}`);
  return (await res.json()).switches;
}

const [chain, what, state] = process.argv.slice(2);
const chains = chain === 'all' ? CHAINS : [chain];
const STATES = { offers: ['on', 'off'], photos: PHOTO_MODES };
if (!token) throw new Error('PROMO_ADMIN_TOKEN is not set');
if (chain && !(chains.every((id) => CHAINS.includes(id)) && STATES[what]?.includes(state))) {
  throw new Error(`usage: switch.mjs <${CHAINS.join('|')}|all> <offers on|off | photos ${PHOTO_MODES.join('|')}>`);
}
const switches = chain
  ? await ask(url, { method: 'PUT', body: JSON.stringify({ switches: Object.fromEntries(chains.map((id) => [id, { [what]: what === 'offers' ? state === 'on' : state }])) }) })
  : await ask(`${url}?switches=1`);
for (const id of CHAINS) console.log(`${id.padEnd(10)} offers ${switches[id].offers ? 'on ' : 'OFF'}  photos ${switches[id].photos}`);
