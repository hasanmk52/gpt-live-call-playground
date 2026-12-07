/* Renders session events as a filterable list of expandable rows. Used by the playground and the debug history. */
const DebugPanel = (() => {
  const CATEGORIES = ['ALL', 'SESSION', 'DELEGATION', 'TOOL', 'TRANSCRIPT', 'ERROR'];

  function create(container, filterBar) {
    let filter = 'ALL';
    let hideDeltas = true;
    const rows = [];

    function buildFilters() {
      filterBar.innerHTML = '';
      CATEGORIES.forEach(c => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'filter' + (c === filter ? ' on' : '');
        b.textContent = c === 'ALL' ? 'All' : c.charAt(0) + c.slice(1).toLowerCase();
        b.onclick = () => { filter = c; buildFilters(); apply(); };
        filterBar.appendChild(b);
      });
      const d = document.createElement('button');
      d.type = 'button';
      d.className = 'filter' + (hideDeltas ? ' on' : '');
      d.textContent = 'Hide deltas';
      d.onclick = () => { hideDeltas = !hideDeltas; buildFilters(); apply(); };
      filterBar.appendChild(d);
    }

    function visible(record) {
      if (filter !== 'ALL' && record.category !== filter) return false;
      if (hideDeltas && /\.delta$/.test(record.type)) return false;
      return true;
    }

    function apply() { rows.forEach(r => { r.el.hidden = !visible(r.record); }); }

    function add(record) {
      if (rows.length === 0) container.innerHTML = '';
      const el = document.createElement('details');
      el.className = 'ev ' + record.category;
      const time = new Date(record.time).toLocaleTimeString([], { hour12: false });
      const summary = document.createElement('summary');
      summary.innerHTML = '<span class="t"></span><span class="dir"></span><span class="type"></span>';
      summary.children[0].textContent = time;
      summary.children[1].textContent = record.direction;
      summary.children[1].classList.add(record.direction);
      summary.children[2].textContent = record.type;
      if (record.summary) {
        const s = document.createElement('span');
        s.className = 'sum';
        s.textContent = record.summary;
        summary.children[2].appendChild(s);
      }
      el.appendChild(summary);
      el.addEventListener('toggle', () => {
        if (el.open && !el.querySelector('.body') && record.payload) {
          const body = document.createElement('div');
          body.className = 'body';
          const pre = document.createElement('pre');
          pre.className = 'block';
          pre.textContent = JSON.stringify(record.payload, null, 2);
          body.appendChild(pre);
          el.appendChild(body);
        }
      });
      const nearBottom = container.scrollHeight - container.scrollTop - container.clientHeight < 80;
      container.appendChild(el);
      rows.push({ el, record });
      el.hidden = !visible(record);
      if (nearBottom && container.scrollHeight > container.clientHeight) container.scrollTop = container.scrollHeight;
    }

    buildFilters();
    return { add };
  }

  return { create };
})();
