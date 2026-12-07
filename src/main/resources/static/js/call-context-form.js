/* "What the agent gets" panel of the AI Agent Call Context form, built from the ordered selections. */
(() => {
  const sectionsBox = document.getElementById('sections-summary');
  const toolsBox = document.getElementById('tools-summary');
  const picks = { systemIds: [], customerInfoIds: [], faqIds: [], toolIds: [] };
  const kinds = { systemIds: 'System', customerInfoIds: 'Customer info', faqIds: 'FAQ' };

  function render() {
    sectionsBox.innerHTML = '';
    let n = 0;
    Object.keys(kinds).forEach(key => picks[key].forEach(option => {
      const row = document.createElement('div');
      row.className = 'subcard summary-row';
      row.innerHTML = '<span class="num"></span><span><strong></strong><small></small></span>';
      row.querySelector('.num').textContent = ++n;
      row.querySelector('strong').textContent = option.name;
      row.querySelector('small').textContent = kinds[key];
      sectionsBox.appendChild(row);
    }));
    if (!n) sectionsBox.innerHTML = '<span class="hint">Nothing picked yet.</span>';

    toolsBox.innerHTML = '';
    picks.toolIds.forEach(option => {
      const line = document.createElement('div');
      line.textContent = option.name;
      toolsBox.appendChild(line);
    });
    if (!picks.toolIds.length) toolsBox.innerHTML = '<span class="hint">none</span>';
  }

  document.querySelectorAll('.ordered-select').forEach(root => {
    if (root.dataset.name in picks && root.getSelected) picks[root.dataset.name] = root.getSelected();
  });
  render();

  document.addEventListener('ordered-change', e => {
    if (e.detail.name in picks) { picks[e.detail.name] = e.detail.selected; render(); }
  });
})();
