(() => {
  const form = document.getElementById('lookup-form');
  const urlSection = document.getElementById('section-url');
  const sqlSection = document.getElementById('section-sql');
  const headerList = document.getElementById('header-list');
  const outputList = document.getElementById('output-list');

  // ----- rows: add / remove / reindex (same pattern as tool-form.js) -----
  function reindex(list, itemClass, titleClass, title, prefix) {
    list.querySelectorAll('.' + itemClass).forEach((item, i) => {
      item.querySelector('.' + titleClass).textContent = title + ' ' + (i + 1);
      item.querySelectorAll('[name]').forEach(el => { el.name = el.name.replace(new RegExp(prefix + '\\[\\d+\\]'), prefix + '[' + i + ']'); });
    });
  }
  function wireRows(addId, templateId, list, itemClass, titleClass, title, prefix, removeAttr) {
    document.getElementById(addId).addEventListener('click', () => {
      list.insertAdjacentHTML('beforeend', document.getElementById(templateId).innerHTML.replaceAll('__i__', list.children.length));
      reindex(list, itemClass, titleClass, title, prefix);
      list.lastElementChild.querySelector('input').focus();
      applyType();
    });
    list.addEventListener('click', e => {
      if (e.target.matches('[' + removeAttr + ']')) {
        e.target.closest('.' + itemClass).remove();
        reindex(list, itemClass, titleClass, title, prefix);
      }
    });
  }
  wireRows('add-header', 'header-template', headerList, 'header', 'header-title', 'Header', 'headers', 'data-remove-header');
  wireRows('add-output', 'output-template', outputList, 'output', 'output-title', 'Output', 'outputs', 'data-remove-output');

  // a secret header's value is typed hidden, and never put back on the page
  form.addEventListener('change', e => {
    if (e.target.matches('[data-secret]')) {
      const value = e.target.closest('.header').querySelector('[name$=".value"]');
      value.type = e.target.checked ? 'password' : 'text';
      value.placeholder = e.target.checked ? '••••••' : '';
    }
  });

  // ----- type switch: show only the fields of the chosen type -----
  function currentType() {
    const hidden = form.querySelector('input[type=hidden][name=type]');
    if (hidden) return hidden.value;
    const checked = form.querySelector('input[type=radio][name=type]:checked');
    return checked ? checked.value : 'URL_GET';
  }
  function toggle(section, show) {
    section.hidden = !show;
    // fields of the hidden type are not posted
    section.querySelectorAll('input, select, textarea, button').forEach(el => { el.disabled = !show; });
  }
  function applyType() {
    const type = currentType();
    toggle(urlSection, type === 'URL_GET');
    toggle(sqlSection, type === 'SQL');
    document.getElementById('outputs-help').textContent = type === 'SQL'
      ? 'The path of each output is a column label of the first row, for example balance.'
      : 'The path of each output is a JsonPath into the JSON response, for example $.data.balance.amount.';
    form.querySelectorAll('.path-label').forEach(l => { l.textContent = type === 'SQL' ? 'Column' : 'JsonPath'; });
  }
  form.querySelectorAll('input[type=radio][name=type]').forEach(r => r.addEventListener('change', applyType));
  applyType();

  // ----- test panel -----
  const panel = document.getElementById('test-panel');
  if (!panel) return;
  const customer = document.getElementById('test-customer');
  const fields = [...panel.querySelectorAll('[data-input]')];
  const result = document.getElementById('test-result');

  function prefill() {
    const option = customer.selectedOptions[0];
    if (!option) return;
    const known = {
      customerId: option.value,
      msisdn: option.dataset.msisdn || '',
      account_number: option.dataset.account || '',
      package_name: option.dataset.package || '',
    };
    fields.forEach(f => { if (f.dataset.input in known) f.value = known[f.dataset.input]; });
  }
  customer.addEventListener('change', prefill);
  prefill();

  document.getElementById('test-run').addEventListener('click', async () => {
    const body = { arguments: {}, context: {} };
    fields.forEach(f => { (f.dataset.context === 'true' ? body.context : body.arguments)[f.dataset.input] = f.value; });
    result.textContent = 'Running…';
    try {
      const res = await fetch('/api/lookups/' + panel.dataset.lookupId + '/test', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      const text = await res.text();
      try { result.textContent = JSON.stringify(JSON.parse(text), null, 2); }
      catch (e) { result.textContent = 'HTTP ' + res.status + (text ? '\n' + text.slice(0, 500) : ''); }
    } catch (e) {
      result.textContent = 'Request failed: ' + e.message;
    }
  });
})();
