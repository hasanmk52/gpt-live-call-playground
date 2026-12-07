/* AI Agent Call form: live "What the agent gets" preview for the picked call contexts, and the model check. */
(() => {
  const form = document.getElementById('agent-form');
  const contextsBox = document.getElementById('preview-contexts');
  const customer = document.getElementById('previewCustomer');
  let timer;

  function schedulePreview() { clearTimeout(timer); timer = setTimeout(refreshPreview, 200); }

  function addLines(parent, label, names) {
    const wrap = document.createElement('div');
    wrap.className = 'kv';
    const key = document.createElement('span');
    key.className = 'k';
    key.textContent = label;
    const value = document.createElement('span');
    value.textContent = names.length ? names.join(', ') : '—';
    wrap.append(key, value);
    parent.appendChild(wrap);
  }

  async function refreshPreview() {
    const body = new URLSearchParams();
    form.querySelectorAll('input[name="callContextIds"]').forEach(i => body.append('callContextIds', i.value));
    if (customer.value) body.set('customerId', customer.value);
    try {
      const res = await fetch('/api/agents/preview', { method: 'POST', body });
      if (!res.ok) return;
      const data = await res.json();
      contextsBox.innerHTML = '';
      data.contexts.forEach((c, i) => {
        const card = document.createElement('div');
        card.className = 'dashed ctx-card';
        const title = document.createElement('div');
        title.className = 'ctx-title';
        title.innerHTML = '<span class="num"></span><strong></strong>';
        title.querySelector('.num').textContent = i + 1;
        title.querySelector('strong').textContent = c.name;
        card.appendChild(title);
        addLines(card, 'System', c.systems);
        addLines(card, 'Customer info', c.customerInfos);
        addLines(card, 'FAQ', c.faqs);
        addLines(card, 'Tools', c.tools);
        contextsBox.appendChild(card);
      });
      if (!data.contexts.length) contextsBox.innerHTML = '<span class="hint">Pick a call context to see what the agent gets.</span>';
      document.getElementById('preview-instructions').textContent = data.instructions;
      document.getElementById('preview-backend').textContent = data.backendInstructions;
    } catch (e) { /* preview is best-effort */ }
  }

  document.addEventListener('ordered-change', schedulePreview);
  customer.addEventListener('change', schedulePreview);
  schedulePreview();   // initial render for the already picked contexts

  // --- check models ---------------------------------------------------------------------------------------------
  document.getElementById('check-models').addEventListener('click', async () => {
    const out = document.getElementById('check-result');
    const ids = ['gpt-live-1', document.getElementById('backendModel').value];
    out.textContent = 'Checking…';
    try {
      const res = await fetch('/api/openai/models/check?' + ids.map(i => 'id=' + encodeURIComponent(i)).join('&'));
      if (!res.ok) { out.textContent = (await res.json()).error || 'Check failed'; return; }
      const list = await res.json();
      out.textContent = list.map(m => m.id + ': ' + (m.ok ? 'available' : 'not available (HTTP ' + m.status + ')')).join('  ·  ');
    } catch (e) { out.textContent = 'Check failed: ' + e.message; }
  });
})();
