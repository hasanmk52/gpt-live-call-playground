/* Shared behaviour of the System / Customer info / FAQ context forms: variable chips, FAQ rows, template preview. */
(() => {
  const form = document.getElementById('context-form');
  if (!form) return;

  // --- dynamic variable chips: insert at the cursor of the last focused template textarea ---------------------
  let lastFocus = form.querySelector('[data-insertable]');
  form.querySelectorAll('[data-insertable]').forEach(t => t.addEventListener('focus', () => { lastFocus = t; }));
  form.querySelectorAll('.chip[data-var]').forEach(chip => chip.addEventListener('click', () => {
    const t = lastFocus; if (!t) return;
    const v = chip.dataset.var;
    const s = t.selectionStart ?? t.value.length, e = t.selectionEnd ?? t.value.length;
    t.value = t.value.slice(0, s) + v + t.value.slice(e);
    t.focus();
    t.selectionStart = t.selectionEnd = s + v.length;
    t.dispatchEvent(new Event('input', { bubbles: true }));
  }));

  // --- FAQ rows (only on the FAQ form) ---------------------------------------------------------------------------
  const faqList = document.getElementById('faq-list');
  if (faqList) {
    const reindex = () => faqList.querySelectorAll('.faq-item').forEach((item, i) => {
      item.querySelector('.num').textContent = i + 1;
      const title = item.querySelector('.faq-title');
      if (title) title.textContent = 'Question ' + (i + 1);
      item.querySelectorAll('[name]').forEach(el => { el.name = el.name.replace(/items\[\d+\]/, 'items[' + i + ']'); });
    });
    document.getElementById('add-faq').addEventListener('click', () => {
      faqList.insertAdjacentHTML('beforeend', document.getElementById('faq-template').innerHTML.replaceAll('__i__', faqList.children.length));
      reindex();
      faqList.lastElementChild.querySelector('input').focus();
    });
    faqList.addEventListener('click', e => {
      if (e.target.matches('[data-remove-faq]')) { e.target.closest('.faq-item').remove(); reindex(); }
    });
  }

  // --- template preview for a sample customer (only on the customer info form) -------------------------------------
  const preview = document.getElementById('template-preview');
  if (preview) {
    const template = document.getElementById('template');
    const customer = document.getElementById('previewCustomer');
    let timer;
    const refresh = async () => {
      try {
        const body = new URLSearchParams({ template: template.value });
        if (customer.value) body.set('customerId', customer.value);
        const res = await fetch('/api/customer-info/preview', { method: 'POST', body });
        if (res.ok) preview.textContent = (await res.json()).text;
      } catch (e) { /* preview is best-effort */ }
    };
    const schedule = () => { clearTimeout(timer); timer = setTimeout(refresh, 250); };
    template.addEventListener('input', schedule);
    customer.addEventListener('change', schedule);
    refresh();
  }
})();
