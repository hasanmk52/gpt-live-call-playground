/*
 * Ordered multi-select: numbered chips (with ×) plus a dropdown of checkbox rows.
 * The pick order is kept and submitted as repeated hidden inputs named data-name, so Spring binds a List<Long> in order.
 *
 *   <div class="ordered-select" data-name="systemIds" data-options='[{"id":1,"name":"A","summary":"..."}]'
 *        data-selected="1,3" data-create-url="/x/new" data-create-label="Create x" data-placeholder="Pick..."></div>
 *
 * Fires a bubbling "ordered-change" event ({detail: {name, selected: [option, ...]}}) whenever the selection changes.
 */
(() => {
  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function init(root) {
    const name = root.dataset.name;
    const numbered = root.dataset.unordered !== 'true';
    let options = [];
    try { options = JSON.parse(root.dataset.options || '[]'); } catch (e) { options = []; }
    const byId = new Map(options.map(o => [String(o.id), o]));
    let selected = (root.dataset.selected || '').split(',').map(s => s.trim()).filter(id => id && byId.has(id));

    const box = el('div', 'os-box');
    box.tabIndex = 0;
    box.setAttribute('role', 'combobox');
    box.setAttribute('aria-expanded', 'false');
    const chips = el('div', 'os-chips');
    const caret = el('span', 'os-caret', '▾');
    box.append(chips, caret);
    const menu = el('div', 'os-menu');
    menu.hidden = true;
    const hidden = el('div');
    root.append(box, menu, hidden);

    function toggle(id) {
      selected = selected.includes(id) ? selected.filter(s => s !== id) : [...selected, id];
      render();
    }

    function setOpen(open) {
      menu.hidden = !open;
      box.classList.toggle('open', open);
      box.setAttribute('aria-expanded', String(open));
    }

    function render() {
      chips.innerHTML = '';
      if (!selected.length) chips.append(el('span', 'os-placeholder', root.dataset.placeholder || 'Pick…'));
      selected.forEach((id, index) => {
        const chip = el('span', 'os-chip');
        if (numbered) chip.append(el('span', 'os-num', String(index + 1)));
        chip.append(el('span', null, byId.get(id).name));
        if (!numbered && byId.get(id).summary) chip.append(el('span', 'os-tag', byId.get(id).summary));
        const remove = el('button', 'os-x', '×');
        remove.type = 'button';
        remove.setAttribute('aria-label', 'Remove ' + byId.get(id).name);
        remove.addEventListener('click', e => { e.stopPropagation(); toggle(id); });
        chip.append(remove);
        chips.append(chip);
      });

      menu.innerHTML = '';
      options.forEach(o => {
        const id = String(o.id);
        const row = el('label', 'os-row' + (selected.includes(id) ? ' on' : ''));
        const cb = document.createElement('input');
        cb.type = 'checkbox';
        cb.checked = selected.includes(id);
        cb.addEventListener('change', () => { toggle(id); setOpen(true); });
        const text = el('span');
        text.append(el('strong', null, o.name));
        if (o.summary) text.append(el('small', null, o.summary));
        row.append(cb, text);
        menu.append(row);
      });
      if (!options.length) menu.append(el('div', 'os-empty', 'Nothing to pick yet.'));
      const foot = el('div', 'os-foot');
      if (root.dataset.createUrl) {
        const link = el('a', null, root.dataset.createLabel || 'Create');
        link.href = root.dataset.createUrl;
        foot.append(link);
      } else {
        foot.append(el('span'));
      }
      foot.append(el('span', 'os-count', selected.length + ' selected'));
      menu.append(foot);

      hidden.innerHTML = '';
      selected.forEach(id => {
        const input = document.createElement('input');
        input.type = 'hidden';
        input.name = name;
        input.value = id;
        hidden.append(input);
      });
      const fire = () => root.dispatchEvent(new CustomEvent('ordered-change', {
        bubbles: true, detail: { name, selected: selected.map(id => byId.get(id)) } }));
      // the first event is deferred so scripts loaded after this one can already listen for it
      if (initial) { initial = false; setTimeout(fire, 0); } else { fire(); }
    }
    let initial = true;
    root.getSelected = () => selected.map(id => byId.get(id));   // lets page scripts read the initial state

    box.addEventListener('click', () => setOpen(menu.hidden));
    box.addEventListener('keydown', e => {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); setOpen(menu.hidden); }
      if (e.key === 'Escape') setOpen(false);
    });
    document.addEventListener('click', e => { if (!root.contains(e.target)) setOpen(false); });
    render();
  }

  document.querySelectorAll('.ordered-select').forEach(init);
})();
