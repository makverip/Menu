import {
  BATCH,
  blockDevices,
  defaultRedis,
  getApproved,
  inBatches,
  listAccepted,
  loadVotes,
  recomputeEan,
  sanitizeEan,
  sanitizeProduct,
  votersForName,
  withdrawVotes,
} from './_lib/catalog-store.js';
import { isAdmin, parseStored, setCors } from './_lib/security.js';
import { QUEUES, STATUS_KEY, SUGGESTION_ID_RX, packRecipeIdFor, setSubmissionStatus } from './suggestions.js';
import { ID_RX, validateRecipeFields } from '../lib/recipe-validate.js';
import { githubContentClient } from '../lib/github-content.js';

/**
 * Moderation API, protected by ADMIN_TOKEN (Authorization: Bearer ...; at least 24 characters).
 *
 * POST /api/admin { action, ... }
 *   listSuggestions { limit, offset } resolveSuggestion { id }      rejectSuggestion { id }
 *   createRecipePr { id, recipe? }   opens a pull request adding the offered recipe (as edited by
 *                                    the moderator) to content/recipes.json; nothing reaches phones
 *                                    until that pull request is merged
 *   listNames { offset }             barcode names several phones agreed on and nobody approved yet
 *   refuseName { ean, name }         withdraws the votes for a waiting name; the barcode stays open for others
 *   blockVoters { ean, name }        blocks the devices behind a waiting name and withdraws all their votes
 *   eanDetails { ean }               lockEan { ean, product }   clearEan { ean }
 *   banEan { ean }                   no name for this barcode at all, until clearEan
 *   blockDevice { deviceId }
 */

/** No @mentions and no markup in what we write to GitHub. */
function ghSafe(s) {
  return String(s || '').replace(/@/g, '@​').replace(/[<>`]/g, "'");
}

const NAMES_PER_PAGE = 100;

function offsetOf(body) {
  const n = Math.floor(Number(body.offset));
  return n > 0 ? n : 0;
}

async function removeFromQueue(redis, id) {
  await redis.hdel('suggestions', id);
  for (const queue of Object.values(QUEUES)) await redis.lrem(queue, 0, id);
}

export function createAdminHandler(getRedis = defaultRedis, getGithub = () => githubContentClient(), now = () => Date.now()) {
  return async function handler(req, res) {
    setCors(res, 'POST, OPTIONS');
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (req.method !== 'POST') return res.status(405).json({ error: 'Method not allowed' });
    if (!isAdmin(req)) return res.status(401).json({ error: 'Unauthorized' });
    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Not configured' });

    const body = req.body || {};
    try {
      switch (body.action) {
        case 'listSuggestions': {
          const limit = Math.min(Math.max(Number(body.limit) || 50, 1), 200);
          const offset = offsetOf(body);
          // One more than asked for tells whether there is another page.
          const pages = await Promise.all(
            Object.values(QUEUES).map(async (queue) => (await redis.lrange(queue, offset, offset + limit)) || []),
          );
          const found = await inBatches(pages.flatMap((ids) => ids.slice(0, limit)), BATCH, async (id) => {
            const s = parseStored(await redis.hget('suggestions', String(id)));
            if (s?.kind === 'recipe_submission') s.status = parseStored(await redis.hget(STATUS_KEY, String(id)))?.status || 'pending';
            return s;
          });
          const items = found.filter(Boolean).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0));
          return res.status(200).json({ items, more: pages.some((ids) => ids.length > limit), publishing: Boolean(getGithub()) });
        }
        case 'resolveSuggestion':
        case 'rejectSuggestion': {
          const id = String(body.id || '');
          if (!SUGGESTION_ID_RX.test(id)) return res.status(400).json({ error: 'Invalid id' });
          // An offered recipe the moderator closes without a pull request is declined, so the
          // author does not wait forever.
          const status = parseStored(await redis.hget(STATUS_KEY, id));
          if (status?.status === 'pending') await setSubmissionStatus(redis, id, { status: 'rejected', ts: now() });
          await removeFromQueue(redis, id);
          return res.status(200).json({ ok: true });
        }
        case 'createRecipePr': {
          const id = String(body.id || '');
          if (!SUGGESTION_ID_RX.test(id)) return res.status(400).json({ error: 'Invalid id' });
          const stored = parseStored(await redis.hget('suggestions', id));
          if (!stored || stored.kind !== 'recipe_submission' || !stored.recipe) {
            return res.status(404).json({ error: 'No offered recipe with this id' });
          }
          const source = body.recipe && typeof body.recipe === 'object' ? { ...body.recipe } : { ...stored.recipe };
          if (!ID_RX.test(String(source.id || ''))) source.id = packRecipeIdFor(id);
          const errors = [];
          const recipe = validateRecipeFields(source, 'recipe', errors);
          if (errors.length) return res.status(400).json({ error: 'Invalid recipe', details: errors.slice(0, 20) });
          delete recipe.photo;
          delete recipe.photoCredit;

          const github = getGithub();
          if (!github) return res.status(503).json({ error: 'Publishing is not configured: set GITHUB_CONTENT_TOKEN and GITHUB_CONTENT_REPO' });
          let pr;
          try {
            pr = await github.addRecipePullRequest(recipe, {
              title: ghSafe(`Рецепт від користувача: ${recipe.titleUk}`).slice(0, 120),
              body: [
                'Рецепт запропонував користувач застосунку (з його згоди, без імені та контактів).',
                '',
                `- Пропозиція: \`${id}\``,
                `- Рецепт: \`${recipe.id}\``,
                '',
                'Перед злиттям: перевірте переклад назви й кроків, за бажання додайте фото з ліцензією',
                '(`photo` + `photoCredit`). Після злиття workflow **Content pack** підпише й опублікує пакет.',
              ].join('\n'),
            });
          } catch (e) {
            return res.status(e.status === 409 ? 409 : 502).json({ error: String(e.message || 'GitHub error').slice(0, 300) });
          }
          await setSubmissionStatus(redis, id, { status: 'accepted', ts: now(), packRecipeId: recipe.id, prUrl: pr.url });
          await removeFromQueue(redis, id);
          return res.status(200).json({ ok: true, prUrl: pr.url, packRecipeId: recipe.id });
        }
        case 'listNames': {
          const { waiting } = await listAccepted(redis);
          const offset = offsetOf(body);
          waiting.sort((a, b) => (b.votes || 0) - (a.votes || 0) || (a.ean < b.ean ? -1 : 1));
          return res.status(200).json({
            total: waiting.length,
            items: waiting.slice(offset, offset + NAMES_PER_PAGE),
            more: waiting.length > offset + NAMES_PER_PAGE,
          });
        }
        case 'refuseName':
        case 'blockVoters': {
          const ean = sanitizeEan(body.ean);
          if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
          const voters = await votersForName(redis, ean, String(body.name || ''));
          if (!voters) return res.status(409).json({ error: 'The votes have changed: refresh the list' });
          if (body.action === 'refuseName') {
            await withdrawVotes(redis, ean, voters);
            return res.status(200).json({ ok: true, withdrawnVotes: voters.length });
          }
          const withdrawn = await blockDevices(redis, voters);
          // Also when nobody was left to block: the name goes off the list.
          await recomputeEan(redis, ean);
          return res.status(200).json({ ok: true, blocked: voters.length, withdrawnVotes: withdrawn });
        }
        case 'eanDetails': {
          const ean = sanitizeEan(body.ean);
          if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
          const votes = (await loadVotes(redis, ean)).map((v) => ({
            deviceId: v.deviceId,
            name: v.name,
            quantity: v.quantity,
            unit: v.unit,
            ingredientId: v.ingredientId,
            net: v.net,
            ts: v.ts,
          }));
          return res.status(200).json({
            ean,
            accepted: await getApproved(redis, ean),
            admin: parseStored(await redis.get(`ean:${ean}:admin`)),
            votes,
          });
        }
        case 'lockEan': {
          const ean = sanitizeEan(body.ean);
          const product = sanitizeProduct(body.product);
          if (!ean || !product) return res.status(400).json({ error: 'Invalid input' });
          await redis.set(`ean:${ean}:admin`, JSON.stringify({ status: 'locked', product }));
          return res.status(200).json({ ok: true, result: await recomputeEan(redis, ean) });
        }
        case 'banEan':
        case 'clearEan': {
          const ean = sanitizeEan(body.ean);
          if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
          if (body.action === 'banEan') await redis.set(`ean:${ean}:admin`, JSON.stringify({ status: 'banned' }));
          else await redis.del(`ean:${ean}:admin`);
          return res.status(200).json({ ok: true, result: await recomputeEan(redis, ean) });
        }
        case 'blockDevice': {
          const deviceId = String(body.deviceId || '');
          if (!/^[a-f0-9]{32}$/.test(deviceId)) return res.status(400).json({ error: 'Invalid device id' });
          const withdrawn = await blockDevices(redis, [deviceId]);
          return res.status(200).json({ ok: true, withdrawnVotes: withdrawn });
        }
        default:
          return res.status(400).json({ error: 'Unknown action' });
      }
    } catch {
      return res.status(500).json({ error: 'Admin error' });
    }
  };
}

export default createAdminHandler();
