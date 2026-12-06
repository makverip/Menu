/**
 * Opens a pull request that adds a recipe to content/recipes.json, so a recipe a user offered
 * for everyone reaches phones only after the owner reviews and merges it (then the Content pack
 * workflow signs and publishes it).
 *
 * Needs GITHUB_CONTENT_TOKEN (fine-grained token for this repository only, with
 * "Contents: read and write" and "Pull requests: read and write") and GITHUB_CONTENT_REPO
 * ("owner/name"). Without them the admin page reports that publishing is not configured.
 */

const API = 'https://api.github.com';
const RECIPES_PATH = 'content/recipes.json';

export function githubContentClient({
  token = process.env.GITHUB_CONTENT_TOKEN,
  repo = process.env.GITHUB_CONTENT_REPO,
  fetchImpl = globalThis.fetch,
} = {}) {
  if (!token || !/^[\w.-]+\/[\w.-]+$/.test(repo || '')) return null;

  async function gh(method, path, body) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 10000);
    try {
      const r = await fetchImpl(`${API}/repos/${repo}${path}`, {
        method,
        signal: ctrl.signal,
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: 'application/vnd.github+json',
          'X-GitHub-Api-Version': '2022-11-28',
          'User-Agent': 'spizarnia-moderation',
          ...(body ? { 'Content-Type': 'application/json' } : {}),
        },
        body: body ? JSON.stringify(body) : undefined,
      });
      const data = await r.json().catch(() => ({}));
      if (!r.ok) {
        const err = new Error(`GitHub ${method} ${path.split('?')[0]}: HTTP ${r.status} ${data.message || ''}`.trim());
        err.status = r.status;
        throw err;
      }
      return data;
    } finally {
      clearTimeout(timer);
    }
  }

  return {
    repo,
    /** Adds `recipe` to content/recipes.json on a new branch and opens a PR. Returns { url, branch }. */
    async addRecipePullRequest(recipe, { title, body }) {
      const { default_branch: base } = await gh('GET', '');
      const file = await gh('GET', `/contents/${RECIPES_PATH}?ref=${encodeURIComponent(base)}`);
      const source = JSON.parse(Buffer.from(String(file.content || ''), 'base64').toString('utf8'));
      if (!Array.isArray(source.recipes)) source.recipes = [];
      if (source.recipes.some((r) => r?.id === recipe.id)) {
        const err = new Error(`Recipe ${recipe.id} is already in ${RECIPES_PATH}`);
        err.status = 409;
        throw err;
      }
      source.recipes.push(recipe);
      const ref = await gh('GET', `/git/ref/heads/${encodeURIComponent(base)}`);
      const branch = `community/${recipe.id}`;
      await gh('POST', '/git/refs', { ref: `refs/heads/${branch}`, sha: ref.object.sha });
      await gh('PUT', `/contents/${RECIPES_PATH}`, {
        message: `content: add community recipe ${recipe.id}`,
        content: Buffer.from(`${JSON.stringify(source, null, 2)}\n`, 'utf8').toString('base64'),
        sha: file.sha,
        branch,
      });
      const pr = await gh('POST', '/pulls', { title, head: branch, base, body });
      return { url: pr.html_url, branch };
    },
  };
}
