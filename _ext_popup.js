const KEY = 'banned';
const cand = document.getElementById('cand');
const list = document.getElementById('list');

async function tabId() {
  const [t] = await chrome.tabs.query({ active: true, currentWindow: true });
  return t && t.id;
}

function banRow(host, family, extra) {
  const li = document.createElement('li');
  const s = document.createElement('span');
  s.textContent = host;
  s.title = host;
  if (extra) {
    const sc = document.createElement('span');
    sc.className = 'sc' + (extra < 5 ? ' low' : '');
    sc.textContent = extra;
    li.append(sc);
  }
  const b = document.createElement('button');
  b.textContent = family ? 'ban family' : 'ban';
  b.onclick = async () => {
    const id = await tabId();
    await chrome.runtime.sendMessage({ type: 'ban', host, tabId: id, family });
    setTimeout(render, 250);
  };
  li.append(s, b);
  return li;
}

async function renderCand() {
  const id = await tabId();
  cand.textContent = '';
  if (!id) return;
  let items = [];
  try {
    const r = await chrome.tabs.sendMessage(id, { type: 'inspect' });
    items = (r && r.items) || [];
  } catch { /* no content script on this page */ }
  if (!items.length) {
    const li = document.createElement('li');
    li.className = 'empty';
    li.textContent = 'nothing suspicious found';
    cand.appendChild(li);
    return;
  }
  for (const it of items) {
    const row = banRow(it.host, it.score >= 8, it.score);
    const tag = document.createElement('span');
    tag.className = 'sc low';
    tag.textContent = it.tag;
    row.insertBefore(tag, row.lastChild);
    cand.appendChild(row);
  }
}

async function renderList() {
  const o = await chrome.storage.local.get(KEY);
  const items = o[KEY] || [];
  list.textContent = '';
  if (!items.length) {
    const li = document.createElement('li');
    li.className = 'empty';
    li.textContent = 'nothing banned';
    list.appendChild(li);
    return;
  }
  for (const d of items) {
    const li = document.createElement('li');
    const s = document.createElement('span');
    const isFam = d.startsWith('*.');
    s.textContent = isFam ? d + ' (family)' : d;
    if (isFam) s.className = 'fam';
    s.title = d;
    const b = document.createElement('button');
    b.textContent = 'unban';
    b.onclick = async () => {
      const o2 = await chrome.storage.local.get(KEY);
      await chrome.storage.local.set({ [KEY]: (o2[KEY] || []).filter(x => x !== d) });
      renderList();
    };
    li.append(s, b);
    list.appendChild(li);
  }
}

function render() { renderCand(); renderList(); }
render();
