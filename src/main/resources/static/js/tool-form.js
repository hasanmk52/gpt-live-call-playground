(() => {
  const form = document.getElementById('tool-form');
  const list = document.getElementById('param-list');

  function reindex() {
    list.querySelectorAll('.param').forEach((item, i) => {
      item.querySelector('.param-title').textContent = 'Parameter ' + (i + 1);
      item.querySelectorAll('[name]').forEach(el => { el.name = el.name.replace(/parameters\[\d+\]/, 'parameters[' + i + ']'); });
    });
  }
  document.getElementById('add-param').addEventListener('click', () => {
    list.insertAdjacentHTML('beforeend', document.getElementById('param-template').innerHTML.replaceAll('__i__', list.children.length));
    reindex();
    list.lastElementChild.querySelector('input').focus();
    update();
  });
  list.addEventListener('click', e => {
    if (e.target.matches('[data-remove-param]')) { e.target.closest('.param').remove(); reindex(); update(); }
  });
  form.querySelectorAll('input[name=toolType]').forEach(r => r.addEventListener('change', () => {
    form.querySelectorAll('.radios .radio').forEach(l => l.classList.toggle('selected', l.querySelector('input').checked));
  }));

  const TYPES = { text: 'text', number: 'number', whole_number: 'whole number', yes_no: 'yes/no' };
  const EXAMPLE = { text: 'Premium', number: 12.5, whole_number: 3, yes_no: true };

  function refresh() {
    const val = id => (document.getElementById(id) || {}).value || '';
    const name = val('technicalName') || 'tool_name';
    const params = [...list.querySelectorAll('.param')].map(p => ({
      name: p.querySelector('[name$=".name"]').value.trim(),
      type: p.querySelector('select').value,
      required: p.querySelector('[name$=".required"]').checked,
      allowed: p.querySelector('[name$=".allowedValues"]').value.split(/[,\n]/).map(s => s.trim()).filter(Boolean),
    })).filter(p => p.name);
    let told = name + ': ' + val('whatItDoes').trim();
    if (val('useWhen').trim()) told += ' Use it when: ' + val('useWhen').trim();
    told += params.length
      ? ' Needs: ' + params.map(p => p.name + ' (' + TYPES[p.type] + ', ' + (p.required ? 'required' : 'optional') + ')').join(', ') + '.'
      : ' Needs nothing.';
    document.getElementById('preview-told').textContent = told;
    const args = {};
    params.forEach(p => { args[p.name] = p.allowed.length ? p.allowed[0] : EXAMPLE[p.type]; });
    document.getElementById('preview-sends').textContent = JSON.stringify({ tool: name, arguments: args }, null, 2);
  }
  // What the selected lookup needs, next to the parameters: model inputs must have a parameter of the same name.
  const lookupInputs = JSON.parse(document.getElementById('lookup-inputs').dataset.lookups || '{}');
  const inputsBox = document.getElementById('lookup-inputs-list');
  function badge(kind, text) {
    const b = document.createElement('span');
    b.className = 'badge ' + kind;
    b.textContent = text;
    return b;
  }
  function renderLookupInputs() {
    const id = (document.getElementById('lookupId') || {}).value;
    const inputs = id ? (lookupInputs[id] || []) : null;
    const names = new Set([...list.querySelectorAll('.param [name$=".name"]')].map(el => el.value.trim()).filter(Boolean));
    inputsBox.replaceChildren();
    if (inputs === null) { inputsBox.textContent = 'No lookup selected: the agent will not be offered this tool.'; return; }
    if (!inputs.length) { inputsBox.textContent = 'This lookup needs no inputs.'; return; }
    inputs.forEach(input => {
      const row = document.createElement('div');
      row.style.margin = '6px 0';
      const code = document.createElement('span');
      code.className = 'mono';
      code.textContent = input.name + ' ';
      row.append(code);
      if (input.context) row.append(badge('ok', 'from call'));
      else if (names.has(input.name)) row.append(badge('ok', 'matches parameter'));
      else row.append(badge('warn', 'no matching parameter'));
      inputsBox.append(row);
    });
  }

  function update() { refresh(); renderLookupInputs(); }
  form.addEventListener('input', update);
  form.addEventListener('change', update);
  update();
})();
