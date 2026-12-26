// Moderation page. All user-provided text is rendered with textContent (never innerHTML).
(function () {
  const $ = (id) => document.getElementById(id);
  const tokenKey = 'spizarnia_admin_token';

  function setStatus(msg, isError) {
    $('status').textContent = msg || '';
    $('status').style.color = isError ? '#c62828' : '';
  }

  function el(tag, props, children) {
    const node = document.createElement(tag);
    Object.assign(node, props || {});
    for (const c of children || []) node.append(c);
    return node;
  }

  async function call(body) {
    const token = sessionStorage.getItem(tokenKey);
    if (!token) throw new Error('Спочатку введіть токен');
    const r = await fetch('/api/admin', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify(body),
    });
    const data = await r.json().catch(() => ({}));
    if (!r.ok) throw new Error(data.error || `HTTP ${r.status}`);
    return data;
  }

  async function run(fn) {
    try {
      setStatus('…');
      if ((await fn()) !== 'keep') setStatus('Готово');
    } catch (e) {
      setStatus(e.message, true);
    }
  }

  const KIND = {
    recipe_photo: 'Фото не відповідає',
    recipe_fix: 'Виправити рецепт',
    new_recipe: 'Новий рецепт',
    report: 'Скарга на вміст',
    barcode: 'Штрихкод',
    other: 'Інше',
    recipe_submission: 'Рецепт для всіх',
  };

  const UNIT = { g: 'г', kg: 'кг', ml: 'мл', l: 'л', pcs: 'шт', tbsp: 'ст. л.', tsp: 'ч. л.', pack: 'уп', slice: 'скиб.', clove: 'зубч.' };

  /** Preview of an offered recipe plus its editable JSON; the pull request takes the edited copy. */
  function recipeBlock(s, publishing) {
    const r = s.recipe;
    const preview = el('div', {}, [
      el('div', { className: 'text', textContent: `${r.titleUk}  /  ${r.titlePl}` }),
      el('div', { className: 'meta', textContent: `${r.categoryId} · ${r.cuisineId} · ${r.timeMinutes} хв · ${r.baseServings} порц.` }),
      el('ul', {}, r.ingredients.map((i) => el('li', { textContent: `${i.nameUk} / ${i.namePl} — ${i.quantity} ${UNIT[i.unitCode] || i.unitCode} (${i.ingredientId})` }))),
      el('ol', {}, r.stepsUk.map((step, n) => el('li', { textContent: `${step}${r.stepsPl[n] && r.stepsPl[n] !== step ? `  /  ${r.stepsPl[n]}` : ''}` }))),
    ]);
    const editor = el('textarea', { className: 'json', rows: 14, spellcheck: false, value: JSON.stringify(r, null, 2) });
    const hint = el('p', {
      className: 'meta',
      textContent: 'Перекладіть titlePl і stepsPl (або titleUk і stepsUk) перед PR. Фото додайте вже в гілці PR. ' +
        (publishing ? '' : 'Публікація не налаштована: задайте GITHUB_CONTENT_TOKEN і GITHUB_CONTENT_REPO у Vercel.'),
    });
    const pr = el('button', { textContent: 'Створити PR', disabled: !publishing });
    pr.onclick = () => run(async () => {
      let recipe;
      try { recipe = JSON.parse(editor.value); } catch { throw new Error('JSON рецепта не читається'); }
      const out = await call({ action: 'createRecipePr', id: s.id, recipe });
      setStatus(`PR створено: ${out.prUrl}`);
      await loadSuggestions();
      return 'keep';
    });
    const reject = el('button', { className: 'secondary', textContent: 'Відхилити' });
    reject.onclick = () => run(async () => {
      if (!confirm('Відхилити цей рецепт? Автор побачить статус «Відхилено».')) return;
      await call({ action: 'rejectSuggestion', id: s.id });
      await loadSuggestions();
    });
    return { body: [preview, editor, hint], buttons: [pr, reject] };
  }

  /** "Back" and "Next" under a list that does not fit on one page. */
  function pager(offset, size, more, load) {
    const turn = (label, to, enabled) => {
      const b = el('button', { className: 'secondary', textContent: label, disabled: !enabled });
      b.onclick = () => run(() => load(to));
      return b;
    };
    if (!offset && !more) return [];
    return [el('div', { className: 'row' }, [
      turn('Назад', Math.max(0, offset - size), offset > 0),
      el('span', { className: 'meta', textContent: `Сторінка ${offset / size + 1}` }),
      turn('Далі', offset + size, more),
    ])];
  }

  const PAGE = 100;
  let suggestionsAt = 0;
  let namesAt = 0;

  async function loadSuggestions(offset = suggestionsAt) {
    const { items, more, publishing } = await call({ action: 'listSuggestions', limit: PAGE, offset });
    // The last one of a page is done: show the page before it.
    if (!items.length && !more && offset > 0) return loadSuggestions(offset - PAGE);
    suggestionsAt = offset;
    const box = $('suggestions');
    box.replaceChildren();
    if (!items.length) box.append(el('p', { className: 'meta', textContent: 'Немає нових пропозицій' }));
    for (const s of items) {
      const meta = [KIND[s.kind] || s.kind, s.recipeId && `рецепт ${s.recipeId}`, s.ean && `EAN ${s.ean}`, s.lang,
        new Date(s.createdAt).toLocaleString(), `пристрій ${String(s.deviceId).slice(0, 8)}`].filter(Boolean).join(' · ');
      const offered = s.kind === 'recipe_submission' && s.recipe ? recipeBlock(s, publishing) : null;
      const done = el('button', { className: 'secondary', textContent: 'Опрацьовано' });
      done.onclick = () => run(async () => { await call({ action: 'resolveSuggestion', id: s.id }); await loadSuggestions(); });
      const block = el('button', { className: 'danger', textContent: 'Заблокувати пристрій' });
      block.onclick = () => run(async () => {
        if (!confirm('Заблокувати цей пристрій і відкликати всі його голоси?')) return;
        await call({ action: 'blockDevice', deviceId: s.deviceId });
        await call({ action: 'resolveSuggestion', id: s.id });
        await loadSuggestions();
      });
      box.append(el('div', { className: 'card' }, [
        el('div', { className: 'meta', textContent: meta }),
        ...(offered ? offered.body : [el('div', { className: 'text', textContent: s.text })]),
        el('div', { className: 'row' }, offered ? [...offered.buttons, block] : [done, block]),
      ]));
    }
    box.append(...pager(offset, PAGE, more, loadSuggestions));
  }

  /** Names several phones agreed on; approving one fixes it for everybody, as the moderator edited it. */
  async function loadNames(offset = namesAt) {
    const { items, total, more } = await call({ action: 'listNames', offset });
    if (!items.length && offset > 0) return loadNames(offset - PAGE);
    namesAt = offset;
    const box = $('names');
    box.replaceChildren(el('p', { className: 'meta', textContent: total ? `Чекають: ${total}` : 'Немає нових назв' }));
    for (const p of items) {
      const name = el('input', { value: p.name, size: 40 });
      // The phones link the barcode to this product of the app, so it is approved together with the name.
      const ingredient = el('input', { value: p.ingredientId || '', size: 18, placeholder: 'немає' });
      const approve = el('button', { textContent: 'Схвалити' });
      approve.onclick = () => run(async () => {
        const { ean, ...product } = p;
        await call({ action: 'lockEan', ean, product: { ...product, name: name.value, ingredientId: ingredient.value.trim() } });
        await loadNames();
      });
      const refuse = el('button', { className: 'danger', textContent: 'Відхилити' });
      refuse.onclick = () => run(async () => {
        if (!confirm('Відхилити назву? Голоси за неї буде знято, а правильну назву телефони ще зможуть запропонувати.')) return;
        await call({ action: 'refuseName', ean: p.ean, name: p.name });
        await loadNames();
      });
      const block = el('button', { className: 'danger', textContent: 'Заблокувати всіх, хто так назвав' });
      block.onclick = () => run(async () => {
        if (!confirm(`Заблокувати телефони, що дали цю назву (${p.votes || '?'}), і відкликати всі їхні голоси?`)) return;
        const out = await call({ action: 'blockVoters', ean: p.ean, name: p.name });
        await loadNames();
        setStatus(`Заблоковано телефонів: ${out.blocked}, знято голосів: ${out.withdrawnVotes}`);
        return 'keep';
      });
      const ban = el('button', { className: 'secondary', textContent: 'Заборонити штрихкод' });
      ban.onclick = () => run(async () => {
        if (!confirm('Заборонити штрихкод? Для нього не буде жодної назви, доки ви не знімете рішення.')) return;
        await call({ action: 'banEan', ean: p.ean });
        await loadNames();
      });
      const n = p.nutrition;
      const label = [p.ingredients && `Склад: ${p.ingredients}`,
        n && `На 100 г/мл: ${Object.entries(n).map(([k, v]) => `${k} ${v}`).join(', ')}`].filter(Boolean).join('\n');
      box.append(el('div', { className: 'card' }, [
        el('div', { className: 'meta', textContent: `EAN ${p.ean} · ${p.quantity} ${UNIT[p.unit] || p.unit} · ${p.aisleId} · голосів: ${p.votes || '?'}` }),
        ...(label ? [el('div', { className: 'text', textContent: label })] : []),
        el('div', { className: 'row' }, [name, el('label', { className: 'meta' }, ['Продукт у застосунку: ', ingredient])]),
        el('div', { className: 'row' }, [approve, refuse, block, ban]),
      ]));
    }
    box.append(...pager(offset, PAGE, more, loadNames));
  }

  async function loadEan() {
    const ean = $('ean').value.trim();
    const d = await call({ action: 'eanDetails', ean });
    const box = $('eanDetails');
    box.replaceChildren();
    const accepted = d.accepted ? `Для всіх: ${d.accepted.name} (${d.accepted.quantity} ${d.accepted.unit})` : 'Для всіх: схваленої назви немає';
    box.append(el('p', { textContent: accepted + (d.admin ? ` · рішення адміна: ${d.admin.status}` : '') }));
    const rows = d.votes.map((v) => {
      const block = el('button', { className: 'danger', textContent: 'Блок' });
      block.onclick = () => run(async () => {
        if (!confirm('Заблокувати пристрій і відкликати всі його голоси?')) return;
        await call({ action: 'blockDevice', deviceId: v.deviceId });
        await loadEan();
      });
      return el('tr', {}, [
        el('td', { textContent: v.name }),
        el('td', { textContent: `${v.quantity} ${v.unit}` }),
        el('td', { textContent: v.ingredientId || '—' }),
        el('td', { textContent: String(v.deviceId).slice(0, 8) }),
        el('td', { textContent: String(v.net).slice(0, 6) }),
        el('td', {}, [block]),
      ]);
    });
    box.append(el('table', {}, [
      el('tr', {}, ['Назва', 'К-сть', 'Продукт', 'Пристрій', 'Мережа', ''].map((h) => el('th', { textContent: h }))),
      ...rows,
    ]));
  }

  $('saveToken').onclick = () => {
    sessionStorage.setItem(tokenKey, $('token').value.trim());
    $('token').value = '';
    run(async () => { await loadSuggestions(0); await loadNames(0); });
  };
  $('logout').onclick = () => { sessionStorage.removeItem(tokenKey); setStatus('Вийшли'); };
  $('loadSuggestions').onclick = () => run(() => loadSuggestions(0));
  $('loadNames').onclick = () => run(() => loadNames(0));
  $('loadEan').onclick = () => run(loadEan);
  $('banEan').onclick = () => run(async () => { await call({ action: 'banEan', ean: $('ean').value.trim() }); await loadEan(); });
  $('clearEan').onclick = () => run(async () => { await call({ action: 'clearEan', ean: $('ean').value.trim() }); await loadEan(); });
  $('lockEan').onclick = () => run(async () => {
    await call({
      action: 'lockEan',
      ean: $('ean').value.trim(),
      product: { name: $('lockName').value, quantity: Number($('lockQty').value) || 1, unit: $('lockUnit').value, aisleId: $('lockAisle').value },
    });
    await loadEan();
  });
})();
