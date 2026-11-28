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
      await fn();
      setStatus('Готово');
    } catch (e) {
      setStatus(e.message, true);
    }
  }

  const KIND = {
    recipe_photo: 'Фото не відповідає',
    recipe_fix: 'Виправити рецепт',
    new_recipe: 'Новий рецепт',
    barcode: 'Штрихкод',
    other: 'Інше',
  };

  async function loadSuggestions() {
    const { items } = await call({ action: 'listSuggestions', limit: 100 });
    const box = $('suggestions');
    box.replaceChildren();
    if (!items.length) box.append(el('p', { className: 'meta', textContent: 'Немає нових пропозицій' }));
    for (const s of items) {
      const meta = [KIND[s.kind] || s.kind, s.recipeId && `рецепт ${s.recipeId}`, s.ean && `EAN ${s.ean}`, s.lang,
        new Date(s.createdAt).toLocaleString(), `пристрій ${String(s.deviceId).slice(0, 8)}`].filter(Boolean).join(' · ');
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
        el('div', { className: 'text', textContent: s.text }),
        el('div', { className: 'row' }, [done, block]),
      ]));
    }
  }

  async function loadEan() {
    const ean = $('ean').value.trim();
    const d = await call({ action: 'eanDetails', ean });
    const box = $('eanDetails');
    box.replaceChildren();
    const accepted = d.accepted ? `Для всіх: ${d.accepted.name} (${d.accepted.quantity} ${d.accepted.unit})` : 'Для всіх: ще немає консенсусу';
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
        el('td', { textContent: String(v.deviceId).slice(0, 8) }),
        el('td', { textContent: String(v.net).slice(0, 6) }),
        el('td', {}, [block]),
      ]);
    });
    box.append(el('table', {}, [
      el('tr', {}, ['Назва', 'К-сть', 'Пристрій', 'Мережа', ''].map((h) => el('th', { textContent: h }))),
      ...rows,
    ]));
  }

  $('saveToken').onclick = () => {
    sessionStorage.setItem(tokenKey, $('token').value.trim());
    $('token').value = '';
    run(loadSuggestions);
  };
  $('logout').onclick = () => { sessionStorage.removeItem(tokenKey); setStatus('Вийшли'); };
  $('loadSuggestions').onclick = () => run(loadSuggestions);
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
