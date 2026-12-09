/* 知玄创作工作台 —— 高保真交互原型（纯前端，数据示例）
 * 目标：把技术方案中“预览→校验→确认→可追溯”的状态机做成可点击的原型。
 * 所有数据均为示例，不写入任何真实内容。
 */
const store = {
  synced: true,
  offline: false,
  pendingOps: 0,
  conflicts: 0,
  routineConflicts: 1,   // 离线期间“两个设备改同一处”产生的冲突
  reorderConflict: 1,    // 事件占用旧序号的冲突
  saveState: 'saved',    // saved | saving | failed
  daemonCrash: false,
  inventoryShortage: false,
  dirtyRevision: false,
  editing: false,
  mode: 'write',
  view: 'editor',
  asideTab: 'state',
  searchScope: 'book',
  books: [
    { id: 'we', title: '诸天玄途，知玄问道', words: 486_320, chapters: 186, status: 'active' },
    { id: 'ink', title: '墨雨行香录', words: 122_450, chapters: 48, status: 'active' },
    { id: 'old', title: '旧稿 · 秋山别', words: 9_820, chapters: 6, status: 'archived' },
  ],
  currentBook: 'we',
  currentChapter: 's3c1',
  timepoint: { chapterId: 's3c1', boundary: 'AFTER_EVENT', eventId: 'ev1' },
  timelineRevision: 41,
  catalog: {
    we: [
      { vol: '卷一 · 玄桥初渡', chapters: [
        { id: 's1c1', no: '一', title: '雨夜叩门', words: 3210 },
        { id: 's1c2', no: '二', title: '药堂旧约', words: 2980 },
      ]},
      { vol: '卷二 · 丹火三试', chapters: [
        { id: 's2c1', no: '三', title: '丹火初试', words: 3440 },
        { id: 's2c2', no: '四', title: '玉髓藏锋', words: 3110 },
      ]},
      { vol: '卷三 · 玄桥试剑', chapters: [
        { id: 's3c1', no: '五', title: '玄桥试剑', words: 3620 },
        { id: 's3c2', no: '六', title: '雪夜封山', words: 2870 },
        { id: 's3c3', no: '七', title: '归墟来信', words: 3050 },
      ]},
    ],
    ink: [
      { vol: '卷一 · 墨雨', chapters: [
        { id: 'i1c1', no: '一', title: '纸伞入城', words: 2600 },
        { id: 'i1c2', no: '二', title: '香灰未冷', words: 2410 },
      ]},
    ],
    old: [
      { vol: '卷一 · 秋山', chapters: [
        { id: 'o1c1', no: '一', title: '枯山别', words: 1600 },
      ]},
    ],
  },
  events: {
    s3c1: [
      { id: 'ev1', seq: 1, time: '章初之后', desc: '顾长歌破境至通玄三重，灵压外泄。', changes: '顾长歌 · 境界 = 通玄三重', risk: 'low', occursAfterChapter: null },
      { id: 'ev2', seq: 2, time: '当夜', desc: '借尹家炉火炼制回阳丹，耗去三品灵芝一株。', changes: '库存 · 三品灵芝 −1；回阳丹 +1', risk: 'medium', occursAfterChapter: null },
      { id: 'ev3', seq: 3, time: '次日', desc: '将回阳丹转赠尹青衡，换取玄桥引路。', changes: '回阳丹：顾长歌 → 尹青衡', risk: 'medium', occursAfterChapter: null },
      { id: 'ev4', seq: 4, time: '三日后', desc: '在玄桥北岸触发旧剑意，识海受扰。', changes: '顾长歌 · 识海状态 = 扰（三日）', risk: 'medium', occursAfterChapter: 's3c2' },
    ],
    s3c2: [
      { id: 'ev5', seq: 1, time: '当夜', desc: '雪夜封山，玄桥与外界断联。', changes: '地点 · 玄桥 = 隔绝', risk: 'low', occursAfterChapter: null },
    ],
  },
  stateAtTimepoint: [
    { label: '境界', value: '通玄三重', src: 'ev1' },
    { label: '识海', value: '清（未见扰动）', src: '基线' },
    { label: '持有 · 三品灵芝', value: '1 株', src: '开局库存' },
    { label: '持有 · 回阳丹', value: '0 枚', src: 'ev2 产出 1 · 当日转赠' },
  ],
  entities: [
    { id: 'e1', name: '顾长歌', cat: '人物', aliases: ['长歌', '顾三郎'], state: '活跃', note: '玄桥旧主遗孤，通玄三重。', viewpoint: 'truth' },
    { id: 'e2', name: '尹青衡', cat: '人物', aliases: ['青衡', '尹公子'], state: '活跃', note: '尹家少掌柜，善炼器。', viewpoint: 'truth' },
    { id: 'e3', name: '回阳丹', cat: '丹药', aliases: ['回阳丹', '续命丹'], state: '存量 0', note: '三品，火候极难。', viewpoint: 'truth' },
    { id: 'e4', name: '玄桥', cat: '地点', aliases: ['玄桥', '北岸断桥'], state: '隔绝', note: '通往归墟的唯一陆路。', viewpoint: 'truth' },
  ],
  rules: [
    { id: 'r1', name: '回阳丹 · 炼法', kind: '配方', rev: 'v3', status: '生效', inputs: '三品灵芝 ×1 · 玄桥雪水 ×2斗', outputs: '回阳丹 ×1', cond: '火候 ≥ 通玄三重的丹火' },
    { id: 'r2', name: '玄桥试剑 · 风险评估', kind: '战斗', rev: 'v2', status: '生效', inputs: '顾长歌 通玄三重 / 玄桥残阵', outputs: '风险：中', cond: '剑意强度 7 > 识海韧性 5' },
  ],
  backups: [
    { id: 'b0', at: '2026-12-08 21:02', state: '生成成功 · 可下载', email: '未发送', keep: '7 天' },
  ],
  devices: [
    { id: 'd1', name: '书房 · MacBook', last: '当前会话', current: true },
    { id: 'd2', name: '手机 · 通勤查看', last: '3 小时前', current: false },
    { id: 'd3', name: '旧平板（已撤销）', last: '11 月 2 日', current: false, revoked: true },
  ],
  chapter: {
    s3c1: {
      title: '第三章　玄桥试剑',
      outline: [
        { h: '本章目标', p: '顾长歌借丹换路，第一次站上玄桥，试探旧剑意。' },
        { h: '明线', p: '炼丹 → 换路 → 试剑；结果：识海受扰，但拿到北岸旧印。' },
        { h: '暗线', p: '尹青衡在丹药里留了印记，为后文“被跟踪”埋伏笔。' },
        { h: '节奏', p: '铺垫 30% / 高潮 55% / 余韵 15%' },
      ],
      body: [
        '雨停了。玄桥下的水声却没有停，像是有人在夜里反复磨一柄看不见的剑。',
        '顾长歌把最后半株灵芝收进玉匣，指腹上还留着丹火的余温。三品灵芝只剩这一株，回阳丹也只炼得一枚——刚好够换一次过桥的引路。',
        '尹青衡在桥头等他。这位尹家少掌柜今日换了身素色的衣裳，腰间挂着一只旧铜铃，走一步，响一声。',
        '“丹带来了？”尹青衡问。',
        '“带来了。”顾长歌把瓷瓶递过去，“你答应的玄桥呢？”',
        '尹青衡没有接瓷瓶，只抬手往桥北一指：“过了桥，就是归墟的地界。可桥上的剑意不认人，只认剑。你若迈不过去，这枚丹……我便替你收着。”',
        '话是笑着说出来的，顾长歌却听见了另一层意思。他握紧剑柄，踏上了桥面。',
        '玄桥无栏，桥面窄得只容一人。走出七步，识海深处忽然传来一声极轻的剑鸣——像是有人在很远的地方，用指尖拨了一下他的念头。',
      ],
    },
  },
};
/* ---------------- 工具 ---------------- */
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? '').replace(/[&<>]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;' }[c]));
function toast(msg, kind = '') {
  const el = document.createElement('div');
  el.className = 'toast ' + kind;
  el.innerHTML = msg;
  $('toasts').appendChild(el);
  setTimeout(() => { el.style.opacity = '0'; el.style.transition = 'opacity .3s'; }, 3200);
  setTimeout(() => el.remove(), 3600);
}
function openModal(title, body, foot = '', wide = false) {
  $('modalTitle').textContent = title;
  $('modalBody').innerHTML = body;
  $('modalFoot').innerHTML = foot;
  $('modal').classList.toggle('wide', wide);
  $('overlay').classList.add('on');
}
function closeModal() { $('overlay').classList.remove('on'); }
function toggleRail() { $('rail').classList.toggle('open'); }
function toggleOutlinePane() { $('editorSplit').classList.toggle('no-outline'); }
const nowLabel = () => new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
const revisedLabel = () => '时间线版本 ' + store.timelineRevision;

/* ---------------- 顶栏 / 左栏 ---------------- */
function renderBooks() {
  $('bookSelect').innerHTML = store.books
    .map((b) => `<option value="${b.id}" ${b.id === store.currentBook ? 'selected' : ''}>${esc(b.title)}${b.status === 'archived' ? '（已归档）' : ''}</option>`)
    .join('');
  const book = store.books.find((b) => b.id === store.currentBook);
  $('bookWordCount').textContent = (book.words / 10000).toFixed(1) + ' 万字';
}
function switchBook(id) {
  if (id === store.currentBook) return;
  store.currentBook = id;
  const first = (store.catalog[id]?.[0]?.chapters?.[0]?.id) || null;
  if (first) selectChapter(first, true);
  if (store.editing) endEdit(false);
  renderAll();
  toast('已切换到《' + esc(store.books.find((b) => b.id === id).title) + '》，其他书籍内容不会出现在这里。');
}

const NAV = [
  { key: 'editor', label: '写作台', icon: '✎' },
  { key: 'timeline', label: '时间线', icon: '⌁', badge: () => store.routineConflicts + store.reorderConflict },
  { key: 'knowledge', label: '设定库', icon: '◈' },
  { key: 'rules', label: '规则与推演', icon: '⚗' },
  { key: 'search', label: '搜索', icon: '⌕' },
  { key: 'stats', label: '统计', icon: '▤' },
  { key: 'data', label: '数据保护', icon: '⛨' },
];
function renderNav() {
  $('railNav').innerHTML = NAV.map((n) => {
    const b = n.badge ? n.badge() : 0;
    return `<button class="${store.view === n.key ? 'active' : ''}" onclick="setView('${n.key}')"><span>${n.icon}</span>${n.label}${b ? `<span class="badge">${b}</span>` : ''}</button>`;
  }).join('');
}
function setView(key) {
  store.view = key;
  document.querySelectorAll('.workspace').forEach((el) => el.classList.toggle('active', el.dataset.view === key));
  renderNav();
  ({ timeline: renderTimeline, knowledge: renderKnowledge, rules: renderRules, search: renderSearch, stats: renderStats, data: renderData }[key] || (() => {}))();
  $('rail').classList.remove('open');
}
function renderTree() {
  const vols = store.catalog[store.currentBook] || [];
  $('chapterTree').innerHTML = vols.map((v, vi) => `
    <div class="vol-group" id="vol${vi}">
      <div class="vol-title" onclick="document.getElementById('vol${vi}').classList.toggle('collapsed')">
        <span class="caret">▼</span><span>${esc(v.vol)}</span>
      </div>
      <div class="chapter-list">
        ${v.chapters.map((c) => `
          <button class="chapter ${c.id === store.currentChapter ? 'active' : ''}" onclick="openChapter('${c.id}')">
            <span class="no">${c.no}</span><span>${esc(c.title)}</span><span class="words">${(c.words / 1000).toFixed(1)}k</span>
          </button>`).join('')}
      </div>
    </div>`).join('');
  const book = store.books.find((b) => b.id === store.currentBook);
  const ch = currentChapter();
  $('railFoot').innerHTML = `<div>当前：${esc(ch?.title || '—')}</div>
    <div>共 ${book.chapters} 章 · 约 ${(book.words / 10000).toFixed(1)} 万字</div>
    <div style="margin-top:6px;color:var(--ink-3)">离线副本为明文（O-02），可随时导出。</div>`;
}
function currentChapter() {
  for (const v of store.catalog[store.currentBook] || []) {
    const c = v.chapters.find((x) => x.id === store.currentChapter);
    if (c) return c;
  }
  return null;
}
function openChapter(id) {
  if (id === store.currentChapter) { setView('editor'); return; }
  if (store.editing) { toast('修复冲突后才能切换章节。', 'warn'); return; }
  selectChapter(id, false);
  setView('editor');
  renderAll();
}
function selectChapter(id, silent) {
  store.currentChapter = id;
  const ch = store.chapter[id];
  if (ch) {
    $('docTitle').textContent = ch.title;
    $('docMeta').innerHTML = `<span>第 ${currentChapter()?.words || 0} 字</span><span>最后编辑：今天 21:14</span><span>历史版本：28</span>`;
    $('docBody').innerHTML = ch.body.map((p, i) => `<p style="margin-bottom:.7em">${markup(p, i)}</p>`).join('');
    $('outlineBody').innerHTML = ch.outline.map((o) => `<h4>${esc(o.h)}</h4><p>${esc(o.p)}</p>`).join('');
  } else {
    $('docTitle').textContent = currentChapter()?.title || '（未命名章节）';
    $('docMeta').innerHTML = `<span>本章为新建，尚无正文</span><span>本地草稿：尚未保存</span>`;
    $('docBody').innerHTML = '<p style="color:var(--ink-3)">从细纲开始，或直接在此落笔。新章不会覆盖任何现有正文。</p>';
    $('outlineBody').innerHTML = '<h4>本章目标</h4><p>（未填写细纲）</p>';
  }
  $('docTitle').contentEditable = store.mode === 'write';
  $('docBody').contentEditable = store.mode === 'write';
}
function markup(p, i) {
  let t = esc(p);
  t = t.replace(/顾长歌/g, '<span class="entity-hit" data-entity="e1" onclick="openEntityCard(\'e1\', event)">顾长歌</span>');
  t = t.replace(/尹青衡/g, '<span class="entity-hit ambiguous" data-entity="e2" onclick="openEntityCard(\'e2\', event)">尹青衡</span>');
  t = t.replace(/回阳丹/g, '<span class="entity-hit" data-entity="e3" onclick="openEntityCard(\'e3\', event)">回阳丹</span>');
  t = t.replace(/玄桥(?!下|的)/g, '<span class="entity-hit" data-entity="e4" onclick="openEntityCard(\'e4\', event)">玄桥</span>');
  if (i === 7) t = t.replace(/剑鸣/g, '<span class="risk-hit" onclick="openRiskDetail(event)">剑鸣</span>');
  return t;
}

/* ---------------- 保存与同步 ---------------- */
function setSaveState(s) {
  store.saveState = s;
  const el = $('saveState');
  el.className = 'save-state ' + (s === 'saving' ? 'saving' : s === 'failed' ? 'failed' : '');
  el.innerHTML = s === 'saving' ? '<span class="dot"></span>保存中…'
    : s === 'failed' ? '<span class="dot"></span>保存失败 · 重试'
    : '<span class="dot"></span>已保存到本机 · 待同步';
  if (s === 'failed') el.onclick = retrySave;
}
function markDirty() {
  if (store.editing) { toast('先处理冲突，编辑内容已锁定。', 'bad'); return; }
  store.pendingOps = Math.max(1, store.pendingOps);
  store.synced = false;
  store.saveState = 'saving';
  setSaveState('saving');
  clearTimeout(markDirty._t);
  markDirty._t = setTimeout(() => {
    store.saveState = 'saved';
    setSaveState('saved');
    renderSyncPill();
    toast('已保存到本机（IndexedDB）· 等待同步到服务器', 'ok');
  }, 800);
}
function retrySave() {
  toast('重新写入本地存储成功。');
  markDirty();
}
function renderSyncPill() {
  const el = $('syncPill');
  if (store.offline) {
    el.className = 'sync-pill warn';
    $('syncText').textContent = '离线 · ' + localPending();
    return;
  }
  if (store.conflicts > 0) {
    el.className = 'sync-pill bad';
    $('syncText').textContent = '待处理冲突 ' + store.conflicts;
    return;
  }
  if (!store.synced || store.pendingOps > 0) {
    el.className = 'sync-pill busy';
    $('syncText').textContent = '同步中…';
    return;
  }
  el.className = 'sync-pill';
  $('syncText').textContent = '已同步';
}
function localPending() {
  const n = store.pendingOps || 0;
  return n ? n + ' 条待推送' : '未联网也能编辑';
}
/* ---------------- 右栏：时点 / 设定 / 大纲 ---------------- */
function renderAside() {
  $('asideTabs').innerHTML = `
    <button class="${store.asideTab === 'state' ? 'on' : ''}" onclick="setAside('state')">此情景</button>
    <button class="${store.asideTab === 'entity' ? 'on' : ''}" onclick="setAside('entity')">设定卡</button>
    <button class="${store.asideTab === 'outline' ? 'on' : ''}" onclick="setAside('outline')">大纲</button>`;
  if (store.asideTab === 'state') return renderStateAside();
  if (store.asideTab === 'entity') return renderEntityAside();
  renderOutlineAside();
}
function setAside(t) { store.asideTab = t; renderAside(); }

function renderStateAside() {
  const tp = store.timepoint;
  const boundaryName = { START: '章初', END: '章末', AFTER_EVENT: '事件后' }[tp.boundary];
  const ev = (store.events[tp.chapterId] || []).find((e) => e.id === tp.eventId);
  $('asideBody').innerHTML = `
    <div class="timepoint">
      <span class="tp-chip ${tp.boundary === 'START' ? 'on' : ''}" onclick="setTimepoint('START')">章初</span>
      <span class="tp-chip ${tp.boundary === 'AFTER_EVENT' ? 'on' : ''}" onclick="setTimepoint('ev1')">事件后</span>
      <span class="tp-chip ${tp.boundary === 'END' ? 'on' : ''}" onclick="setTimepoint('END')">章末</span>
      <div class="tp-note">当前：<b>${boundaryName}${ev ? ' · ' + esc(ev.desc.slice(0, 14)) + '…' : ''}</b>　·　${revisedLabel()}</div>
    </div>
    <div class="card">
      <h5>可见状态 <span class="tag gray">视角：作者 / 真实</span></h5>
      <dl class="kv">
        ${store.stateAtTimepoint.map((s) => `<dt>${esc(s.label)}</dt><dd>${esc(s.value)} <span class="muted">← ${esc(s.src)}</span></dd>`).join('')}
      </dl>
    </div>
    ${tp.boundary === 'AFTER_EVENT' && ev?.occursAfterChapter ? `
      <div class="banner warn"><b>位置提示：</b>「${esc(ev.desc.slice(0, 16))}…」在正文里发生在
        <b>${esc(chapterTitle(ev.occursAfterChapter))}</b> 之后，但当前记录在${esc(chapterTitle(tp.chapterId))}章内。
        重新排序或调整事件前，系统会先展示时间线差异。</div>` : ''}
    <div class="card">
      <h5>危险提示</h5>
      <p class="muted" style="margin:0 0 8px">基于当前时点与已启用规则，不自动改写正文。</p>
      <div class="issue warning"><b>!</b><span>「越级凡俗」力量差 3 层，属提示不阻断；可在写作台忽略。</span></div>
      <div class="issue blocking"><b>×</b><span>「回阳丹」在事件 ev3 后归属尹青衡，此段再写“顾长歌服用”将冲突。<br>
        <button class="icon-btn ghost" style="padding:0;height:auto;margin-top:4px;color:var(--danger)" onclick="setView('timeline');toast('已定位到事件 ev3。')">去看事件 ev3 →</button></span></div>
    </div>
    <div class="card">
      <h5>歧义名称</h5>
      <div class="issue warning"><b>?</b><span><b>尹青衡</b> 匹配到 2 个候选：人物「尹青衡」、器物「青衡灯」。正文高亮为蓝色虚线，点选后才建立关联。</span></div>
      <button class="icon-btn" onclick="openEntityCard('e2')">打开候选</button>
    </div>`;
}
function setTimepoint(kind, eventId) {
  const tp = store.timepoint;
  if (kind === 'START') store.timepoint = { chapterId: tp.chapterId, boundary: 'START' };
  else if (kind === 'END') store.timepoint = { chapterId: tp.chapterId, boundary: 'END' };
  else store.timepoint = { chapterId: tp.chapterId, boundary: 'AFTER_EVENT', eventId: eventId || 'ev1' };
  renderAside();
}
function chapterTitle(id) {
  for (const v of Object.values(store.catalog).flat()) {
    const c = v.chapters.find((x) => x.id === id);
    if (c) return c.title;
  }
  return id;
}

function renderEntityAside() {
  const e = store.entities[0];
  $('asideBody').innerHTML = `
    <div class="card">
      <h5><span class="tag solid">${e.cat}</span>${esc(e.name)}</h5>
      <dl class="kv">
        <dt>别名</dt><dd>${e.aliases.map((a) => `<span class="tag">${esc(a)}</span>`).join(' ')}</dd>
        <dt>状态</dt><dd>${esc(e.state)}</dd>
        <dt>来源</dt><dd>第一章 · 雨夜叩门（片段已校验）</dd>
      </dl>
      <p class="muted" style="margin:10px 0 0">${esc(e.note)}</p>
    </div>
    <div class="card">
      <h5>按视角查看</h5>
      <div class="seg" style="display:flex">
        <button class="on">真实</button><button onclick="toast('伪装视角：展示「无名少年」外观。')">伪装</button><button onclick="toast('角色所知：尹青衡只知道他姓顾。')">所知</button><button onclick="toast('未来设定：不进入当前搜索与 AI 上下文。')">未来</button>
      </div>
      <p class="muted" style="margin:10px 0 0">真实值、伪装值与“角色所知”分开保存；切换视角不会改正文。</p>
    </div>
    <div class="card">
      <h5>关系</h5>
      <div class="issue"><b>→</b><span>尹青衡：旧识（有向）· 适用时点：二章后</span></div>
      <div class="issue"><b>→</b><span>玄桥：触发者（无向）· 适用时点：三章后</span></div>
    </div>`;
}
function renderOutlineAside() {
  $('asideBody').innerHTML = `
    <div class="card">
      <h5>卷三 · 玄桥试剑 <span class="tag amber">高潮</span></h5>
      <p class="muted" style="margin:0">总纲 → 卷纲 → 细纲，层级可拖动调整；调整顺序会先进入“时间线影响预览”。</p>
    </div>
    <div class="list">
      <div class="list-item"><div class="grow"><div class="title">细纲 · 玄桥试剑</div><div class="meta">已关联第五章 · 状态：进行中</div></div></div>
      <div class="list-item"><div class="grow"><div class="title">细纲 · 雪夜封山</div><div class="meta">已关联第六章 · 状态：待写</div></div></div>
      <div class="list-item"><div class="grow"><div class="title">细纲 · 归墟来信</div><div class="meta">未关联章节 · 节奏：铺垫</div></div></div>
    </div>
    <button class="icon-btn" style="margin-top:12px" onclick="openOutlineBoard()">打开看板</button>`;
}

/* ---------------- 设定卡（点正文高亮） ---------------- */
function openEntityCard(id, ev) {
  ev?.stopPropagation?.();
  const e = store.entities.find((x) => x.id === id) || store.entities[0];
  openModal('设定卡 · ' + e.name, `
    <div class="banner info">该卡片按<b>当前时点与视角</b>过滤，只展示此时能知道的信息；插入正文前会标明来源。</div>
    <dl class="kv" style="font-size:13px">
      <dt>分类</dt><dd>${esc(e.cat)}</dd>
      <dt>别名</dt><dd>${e.aliases.map((a) => `<span class="tag">${esc(a)}</span>`).join(' ')}</dd>
      <dt>状态</dt><dd>${esc(e.state)}</dd>
      <dt>来源</dt><dd>第一章 · 雨夜叩门</dd>
    </dl>
    <p style="margin-top:10px">${esc(e.note)}</p>
    ${id === 'e3' ? '<div class="banner warn">此时点（事件 ev1 后）回阳丹尚未炼成，卡片标注“无有效来源”，不能插入正文。</div>' : ''}
    ${id === 'e2' ? '<div class="banner warn"><b>歧义：</b>“尹青衡”还可能是器物「青衡灯」。请选择实体后再插入，系统不会静默绑定。</div>' : ''}
  `, `
    <span class="note">只插入你选中的描述，且遵守当前视角。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="closeModal();toast('已插入 1 段设定描述，正文未覆盖。','ok')">插入正文</button>`);
}

/* ---------------- 风险 / 时点卡片 ---------------- */
function openRiskList() {
  openModal('写作台中的提示', `
    <p style="margin-top:0;color:var(--ink-3)">提示只做辅助，可以忽略；所有“错误”都带来源与时点。</p>
    <div class="issue blocking"><b>×</b><span><b>归属冲突</b>：事件 ev3 后「回阳丹」归尹青衡；正文第 8 段未涉及服用，可忽略。</span></div>
    <div class="issue warning"><b>!</b><span><b>境界差</b>：顾长歌 vs 桥北剑影，差 3 层。属“战力悬殊”提示，不自动判错。</span></div>
    <div class="issue warn" style="border-color:var(--rule)"><b>?</b><span><b>未知</b>：剑影是否受人操控，此时点无记录，不补造事实。</span></div>`,
    '<button class="icon-btn" onclick="closeModal()">知道了</button>');
}
function openRiskDetail(ev) {
  ev?.stopPropagation?.();
  openModal('提示来源 · 「剑鸣」', `
    <dl class="kv" style="font-size:13px">
      <dt>触发</dt><dd>识海 + 玄桥旧剑意（规则 r2 评估）</dd>
      <dt>时点</dt><dd>当前：事件后 · ${revisedLabel()}</dd>
      <dt>结论</dt><dd><span class="tag amber">警告</span> 剑意强度 7 高于识海韧性 5</dd>
    </dl>
    <div class="banner ok">这不是“作者写错了”，而是根据已录入设定算出的风险。忽略提示可直接继续写作。</div>`,
    '<button class="icon-btn" onclick="closeModal()">继续写</button><button class="icon-btn primary" onclick="closeModal();toast(\'已写入“忽略此行提示”，不会修改正文。\')">忽略此提示</button>');
}
function openTimeCard() {
  const evs = store.events[store.currentChapter] || [];
  openModal('时点卡片 · ' + (currentChapter()?.title || ''), `
    <div class="timepoint">
      <span class="tp-chip on">章初</span>
      ${evs.map((e) => `<span class="tp-chip" onclick="setTimepoint('AFTER_EVENT','${e.id}');closeModal();openTimeCard()">${e.seq}. ${esc(e.desc.slice(0, 12))}…</span>`).join('')}
      <span class="tp-chip" onclick="setTimepoint('END');closeModal();openTimeCard()">章末</span>
      <div class="tp-note">章内顺序由你维护，不按叙事日期推断。</div>
    </div>
    <table class="impact-table">
      <tr><th style="width:44%">事件</th><th>变化</th><th style="width:80px">位置</th></tr>
      ${evs.map((e) => `<tr><td>${e.seq}. ${esc(e.desc)}</td><td>${esc(e.changes)}</td><td>${e.occursAfterChapter ? '<span class="tag amber">跨章</span>' : '<span class="tag teal">本章</span>'}</td></tr>`).join('')}
    </table>`, '<button class="icon-btn primary" onclick="closeModal()">完成</button>');
}
/* ---------------- 时间线视图 ---------------- */
function renderTimeline() {
  const evs = store.events[store.currentChapter] || [];
  $('viewTimeline').innerHTML = `
    <div class="view-inner">
      <div class="view-head">
        <h1>时间线</h1><span class="sub">${esc(currentChapter()?.title || '')} · ${revisedLabel()}</span><span class="spacer"></span>
        <button class="icon-btn" onclick="openReorderPreview()">调整章节顺序</button>
        <button class="icon-btn" onclick="openDeletePreview()">删除本章…</button>
      </div>
      <div class="banner ${store.reorderConflict || store.routineConflicts ? 'warn' : 'ok'}">
        ${store.reorderConflict ? `<b>排序冲突：</b>事件「三日后 · 玄桥北岸」在正文里晚于「雪夜封山」，但序号排在它前面。 ` : ''}
        ${store.routineConflicts ? '<b>内容冲突：</b>手机端与桌面端分别改了同一段正文。' : '当前没有待处理冲突。'}
        <button class="icon-btn ghost" style="height:auto;padding:0;margin-left:6px" onclick="openSync()">处理 →</button>
      </div>
      <div class="banner info"><b>规则：</b>每条事件有稳定 ID 与章内顺序；时点 = 章初 / 某事件后 / 章末。修改或删除前先展示后续影响。</div>
      <div class="section-title">章内事件</div>
      <div class="list">
        ${evs.map((e) => `
          <div class="list-item click" onclick="openEvent('\'${e.id}\'')">
            <span class="actor">${e.seq}</span>
            <div class="grow">
              <div class="title">${esc(e.desc)} ${e.occursAfterChapter ? '<span class="tag amber">跨章</span>' : ''} ${e.risk === 'medium' ? '<span class="tag cinnabar">影响库存</span>' : ''}</div>
              <div class="meta">${esc(e.changes)} · ${esc(e.time)}</div>
            </div>
            <button class="icon-btn ghost" onclick="event.stopPropagation();openEvent('\'${e.id}\'')">编辑</button>
          </div>`).join('')}
      </div>
      <div class="section-title">按时点查看</div>
      <div class="list">
        <div class="list-item click" onclick="setTimepoint('START');openTimeCard()"><div class="grow"><div class="title">章初</div><div class="meta">所有事件之前</div></div></div>
        ${evs.map((e) => `<div class="list-item click" onclick="setTimepoint('AFTER_EVENT','${e.id}');openTimeCard()"><div class="grow"><div class="title">事件 ${e.seq} 后</div><div class="meta">${esc(e.desc)}</div></div></div>`).join('')}
        <div class="list-item click" onclick="setTimepoint('END');openTimeCard()"><div class="grow"><div class="title">章末</div><div class="meta">应用全部事件之后</div></div></div>
      </div>
    </div>`;
}
function openEvent(id) {
  const evs = store.events[store.currentChapter] || [];
  const e = evs.find((x) => x.id === id);
  if (!e) return;
  openModal('事件 · ' + e.seq, `
    <label class="field"><span>描述</span><input type="text" id="evDesc" value="${esc(e.desc)}"></label>
    <label class="field"><span>章内顺序</span><input type="number" id="evSeq" min="1" value="${e.seq}"></label>
    <div class="banner warn"><b>不成对转移会拒绝：</b>库存转移必须在一笔事件中同时写明转出（−1）与转入（+1），否则记录不进入时间线。</div>
    ${store.inventoryShortage ? '<div class="issue blocking"><b>×</b><span>库存不足：三品灵芝只剩 1 株，无法再次扣减。请先修正或补齐库存。</span></div>' : ''}
  `, `
    <span class="note">修改会提交影响预览，确认前不生效。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="confirmEventEdit()">提交并查看影响</button>`);
}
function confirmEventEdit() {
  const seq = Number($('evSeq').value);
  const evs = store.events[store.currentChapter] || [];
  if (store.inventoryShortage) {
    closeModal();
    return toast('存在库存不足，影响预览被标记为「不可确认」。修正后再试。', 'bad');
  }
  if (seq !== 1) {
    store.reorderConflict = 1;
    closeModal();
    return toast('顺序「' + seq + '」被事件 ev2 占用。请先处理冲突：系统不会自动重排。', 'warn');
  }
  store.timelineRevision++;
  closeModal();
  renderAll();
  toast('已更新事件，时间线版本 → ' + store.timelineRevision + '；旧预览与候选将失效。', 'ok');
}

/* ---------------- 重排预览 ---------------- */
function openReorderPreview() {
  const order = [
    { id: 's3c2', title: '雪夜封山', old: 6 },
    { id: 's3c1', title: '玄桥试剑', old: 5 },
    { id: 's3c3', title: '归墟来信', old: 7 },
  ];
  openModal('章节重排 · 影响预览', `
    <div class="banner info">新顺序基于 <b>${revisedLabel()}</b>。确认前，正式章节顺序与状态保持不变。</div>
    <div class="banner warn"><b>依赖提醒：</b>事件「三日后 · 玄桥北岸」挂在「玄桥试剑」下，但文本写明发生在「雪夜封山」之后。重排后它会排到后者之前，需你决定是否移动事件。</div>
    <table class="impact-table">
      <tr><th>章节</th><th>原序</th><th>新序</th></tr>
      ${order.map((c, i) => `<tr><td>${esc(c.title)}</td><td class="before">${c.old}</td><td class="after">${i + 1 + 3}</td></tr>`).join('')}
    </table>
    <div class="section-title">受影响状态（前后对比）</div>
    <table class="impact-table">
      <tr><th>对象</th><th>重排前</th><th>重排后</th></tr>
      <tr><td>玄桥 · 是否隔绝</td><td class="before">未隔绝（章末）</td><td class="after">隔绝（雪夜封山提前）</td></tr>
      <tr><td>顾长歌 · 识海</td><td class="before">扰（事件后）</td><td class="after">扰（事件后，来源事件不变）</td></tr>
      <tr><td>库存 · 回阳丹</td><td class="before">尹青衡 1 枚</td><td class="after">同前；但消耗与转赠顺序受跨章影响</td></tr>
    </table>
    <div class="issue blocking"><b>×</b><span>事件「玄桥北岸」需人工移动：重排后其章节归属与正文描述矛盾，预览标记为 <b>不可直接确认</b>。</span></div>
    <div class="issue warning"><b>!</b><span>预览指纹 ${store.timelineRevision}-7c1e，确认时将再次校验依赖版本。</span></div>
  `, `
    <span class="note">取消后正式数据不变。</span>
    <button class="icon-btn" onclick="closeModal();toast('已取消，正式章节顺序未改变。')">取消</button>
    <button class="icon-btn" disabled title="存在阻断问题">确认重排</button>
    <button class="icon-btn primary" onclick="moveEventFromPreview()">移动事件后再试</button>`, true);
}
function moveEventFromPreview() {
  const evs = store.events[store.currentChapter];
  const e = evs.find((x) => x.id === 'ev4');
  e.occursAfterChapter = null;
  store.timelineRevision++;
  closeModal();
  renderAll();
  toast('已移动该事件，重新计算完成：预览可确认。', 'ok');
  openReorderPreviewReady();
}
function openReorderPreviewReady() {
  openModal('章节重排 · 已可确认', `
    <div class="banner ok">依赖已修正，预览指纹 ${store.timelineRevision}-a9d2 有效。</div>
    <table class="impact-table">
      <tr><th>章节</th><th>原序</th><th>新序</th></tr>
      <tr><td>雪夜封山</td><td class="before">6</td><td class="after">4</td></tr>
      <tr><td>玄桥试剑</td><td class="before">5</td><td class="after">5</td></tr>
      <tr><td>归墟来信</td><td class="before">7</td><td class="after">6</td></tr>
    </table>
    <div class="issue"><b>i</b><span>确认会原子更新顺序并递增时间线版本；所有旧预览、推演候选会失效。</span></div>
  `, `
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="confirmReorder()">确认重排</button>`, true);
}
function confirmReorder() {
  store.timelineRevision++;
  closeModal();
  renderAll();
  toast('重排已生效（mutation 1 次）：章节顺序与新版本已写入；旧预览已失效。', 'ok');
}

/* ---------------- 删除章节预览 ---------------- */
function openDeletePreview() {
  const ch = currentChapter();
  openModal('删除章节 · ' + (ch?.title || ''), `
    <div class="banner warn"><b>这会进入回收站（默认 30 天）。</b>正文、历史版本、伏笔引用都不会被物理删除；章节专属事件将<b>停用</b>，不再参与时间线。</div>
    <table class="impact-table">
      <tr><th>内容</th><th>影响</th></tr>
      <tr><td>正文 <b>3,620</b> 字</td><td>进入回收站，保留 30 天</td></tr>
      <tr><td>正文历史 <b>28</b> 个版本</td><td>保留；手动 pin 的版本不受期限影响</td></tr>
      <tr><td>事件 <b>${(store.events[store.currentChapter] || []).length}</b> 条</td><td>停用：时间线版本将递增</td></tr>
      <tr><td>伏笔 <b>2</b> 条</td><td>仍保留，提示“所属章节已删除”</td></tr>
      <tr><td>来源引用 <b>6</b> 处</td><td>标为 stale，需要你处理或重新指向</td></tr>
    </table>
    <label class="field" style="margin-top:12px"><span>请输入「删除」以确认</span><input type="text" id="delConfirm" placeholder="删除"></label>
  `, `
    <span class="note">取消不会改动任何数据。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn danger" onclick="doDeleteChapter()">提交删除</button>`, true);
}
function doDeleteChapter() {
  if ($('delConfirm').value.trim() !== '删除') return toast('请输入“删除”以确认。', 'warn');
  store.timelineRevision++;
  closeModal();
  toast('章节已移入回收站；可在「数据保护 → 回收站」中恢复。', 'ok');
  renderAll();
}
/* ---------------- 设定库 / 规则 ---------------- */
function renderKnowledge() {
  $('viewKnowledge').innerHTML = `
    <div class="view-inner">
      <div class="view-head"><h1>设定库</h1><span class="sub">按书隔离 · 4 类实体 · 视角与来源可追溯</span><span class="spacer"></span><button class="icon-btn primary" onclick="toast('新建实体（原型）')">+ 新实体</button></div>
      <div class="banner info">实体按“真实 / 伪装 / 角色所知 / 读者已知 / 未来设定”分别保存；正文高亮只是候选，作者点选后才建立关联。</div>
      <div class="list">
        ${store.entities.map((e) => `
          <div class="list-item click" onclick="openEntityCard('\'${e.id}\'')">
            <span class="tag solid">${esc(e.cat)}</span>
            <div class="grow">
              <div class="title">${esc(e.name)} ${e.aliases.map((a) => `<span class="tag">${esc(a)}</span>`).join(' ')}</div>
              <div class="meta">${esc(e.note)}</div>
            </div>
            <span class="tag ${e.state === '活跃' ? 'teal' : 'gray'}">${esc(e.state)}</span>
          </div>`).join('')}
      </div>
      <div class="section-title">关系与地点</div>
      <div class="list">
        <div class="list-item"><div class="grow"><div class="title">顾长歌 → 尹青衡 · 旧识</div><div class="meta">有向 · 来源：第二章 · 药堂旧约</div></div></div>
        <div class="list-item"><div class="grow"><div class="title">玄桥 ⊂ 北境 · 地点层级</div><div class="meta">父级调整会阻止成环</div></div></div>
      </div>
    </div>`;
}
function renderRules() {
  $('viewRules').innerHTML = `
    <div class="view-inner">
      <div class="view-head"><h1>规则与推演</h1><span class="sub">首版只支持固定表单 + 有限比较</span><span class="spacer"></span>
        <button class="icon-btn" onclick="openRuleForm()">新建规则</button>
        <button class="icon-btn primary" onclick="openSimulation()">运行推演</button></div>
      <div class="banner warn"><b>边界：</b>配方 = 材料/条件/产物；战斗 = 数值比较与加权求和。不开放公式、脚本，越界保存会返回 <code>RULE_SCHEMA_VALIDATION_FAILED</code>。</div>
      <div class="list">
        ${store.rules.map((r) => `
          <div class="list-item">
            <span class="tag ${r.kind === '配方' ? 'teal' : 'amber'}">${r.kind}</span>
            <div class="grow">
              <div class="title">${esc(r.name)} <span class="tag gray">${r.rev}</span></div>
              <div class="meta">输入：${esc(r.inputs)}　→　${esc(r.outputs)}</div>
              <div class="meta">条件：${esc(r.cond)}</div>
            </div>
            <span class="tag teal">${esc(r.status)}</span>
          </div>`).join('')}
      </div>
      ${store.inventoryShortage ? '<div class="issue blocking"><b>×</b><span>回阳丹配方需要三品灵芝 ×1，但当前库存为 0。推演按钮将返回「库存不足」，不会把未知当作零。</span></div>' : ''}
    </div>`;
}
function openRuleForm() {
  openModal('新建配方 · 固定表单', `
    <label class="field"><span>名称</span><input type="text" value="回阳丹 · 炼法"></label>
    <div class="setting-grid">
      <label class="field"><span>输入材料</span><input type="text" value="三品灵芝 ×1 · 玄桥雪水 ×2斗"></label>
      <label class="field"><span>产物</span><input type="text" value="回阳丹 ×1"></label>
    </div>
    <label class="field"><span>条件（只允许 == != > >= < <= between in exists 与加权求和）</span>
      <input type="text" id="ruleCond" value="火候 >= 通玄三重的丹火">
    </label>
    <label class="field"><span>尝试写入公式（演示越界）</span><input type="text" id="ruleBad" placeholder="例如：IF(火候*1.5) > 9"></label>
  `, `
    <span class="note">保存即做 schema 校验。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="saveRule()">保存规则</button>`);
}
function saveRule() {
  const bad = $('ruleBad').value.trim();
  if (bad) {
    closeModal();
    return toast('422 RULE_SCHEMA_VALIDATION_FAILED：首版不支持公式，规则未保存。', 'bad');
  }
  closeModal();
  toast('规则已保存为 v4（旧版本不可变，推演始终引用当时版本）。', 'ok');
}
function openSimulation() {
  openModal('推演 · 回阳丹 · v3', `
    <div class="banner info">输入：时点 = 章初 · 顾长歌 · 规则 v3。推演无副作用，不会改动库存与剧情。</div>
    ${store.inventoryShortage
      ? '<div class="issue blocking"><b>×</b><span>库存不足：三品灵芝 0 株。系统不会把未知当作 0 或无限；请先修正库存或选择章初时点。</span></div>'
      : '<div class="issue"><b>i</b><span>材料检查通过：三品灵芝 1 → 0；产物：回阳丹 0 → 1。</span></div>'}
    <label class="field" style="margin-top:8px"><span>种子（规则含随机因素时必须填写）</span><input type="number" value="20261209" disabled></label>
  `, `
    <span class="note">相同输入 + 规则版本 + 种子 = 相同结果。</span>
    <button class="icon-btn" onclick="closeModal()">返回</button>
    <button class="icon-btn primary" onclick="${store.inventoryShortage ? '' : 'activateSimulation()'}">确认入账…</button>`);
}
function activateSimulation() {
  openModal('确认入账', `
    <div class="banner ok">候选已通过所有前置检查，expectedTimelineRevision = ${store.timelineRevision}。</div>
    <div class="banner warn"><b>入账是原子的：</b>事件、库存扣减与产出、审计记录会在同一事务中写入；同一 <code>mutation_id</code> 重放只返回原收据。</div>
  `, `
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="postSimulation()">确认写入</button>`);
}
function postSimulation() {
  store.timelineRevision++;
  closeModal();
  renderAll();
  toast('入账完成：材料只扣一次、产物只增加一次；再次点击不会重复记账。', 'ok');
  setTimeout(() => openSimulation(), 400);
}

/* ---------------- 搜索与统计 ---------------- */
function renderSearch() {
  $('viewSearch').innerHTML = `
    <div class="view-inner">
      <div class="view-head"><h1>搜索</h1><span class="sub">PostgreSQL 内置全文检索</span></div>
      <div class="banner info" style="display:flex;gap:10px;align-items:center">
        <span>范围：</span>
        <div class="seg">
          <button class="${store.searchScope === 'book' ? 'on' : ''}" onclick="store.searchScope='book';renderSearch()">当前书《诸天玄途》</button>
          <button class="${store.searchScope === 'workspace' ? 'on' : ''}" onclick="store.searchScope='workspace';renderSearch()">全部书籍</button>
        </div>
        <span class="muted" style="margin-left:auto">切换范围是显式操作，不会改编辑器时点。</span>
      </div>
      <div style="display:flex;gap:8px;margin-bottom:12px">
        <input type="text" value="回阳丹" placeholder="搜索正文、大纲、设定、事件">
        <button class="icon-btn primary" onclick="toast('已按当前范围搜索。')">搜索</button>
      </div>
      <div class="list">
        <div class="list-item click"><span class="tag teal">正文</span><div class="grow"><div class="title">第三章 · 玄桥试剑</div><div class="meta">…回阳丹也只炼得<b>一枚</b>——刚好够换一次过桥的引路。</div></div><span class="actor">v5</span></div>
        <div class="list-item click"><span class="tag blue">设定</span><div class="grow"><div class="title">回阳丹</div><div class="meta">丹药 · 别名「续命丹」· 三品</div></div><span class="actor">v2</span></div>
        <div class="list-item click"><span class="tag amber">事件</span><div class="grow"><div class="title">事件 2 · 借尹家炉火炼制回阳丹</div><div class="meta">三品灵芝 −1；回阳丹 +1</div></div><span class="actor">ev2</span></div>
        ${store.searchScope === 'workspace' ? `
          <div class="list-item click"><span class="tag cinnabar">跨书</span><div class="grow"><div class="title">《墨雨行香录》· 第六章 · 香尽</div><div class="meta">…也提到一枚<b>回阳丹</b>，仅为同名词，不能当作本书设定使用。</div></div><span class="actor">v3</span></div>` : ''}
      </div>
      ${store.searchScope === 'workspace' ? '<div class="banner warn">跨书结果的来源是另一本书；点击只打开对应书籍，不会把它的设定当作本书事实。</div>' : ''}
    </div>`;
}
function renderStats() {
  $('viewStats').innerHTML = `
    <div class="view-inner">
      <div class="view-head"><h1>统计</h1><span class="sub">${esc(store.books[0].title)} · 计算于 21:10</span></div>
      <div class="banner info">口径：全书字数、章节数；离线未同步的本地修改<b>未计入</b>。节奏曲线只反映标签分布，不代表质量。</div>
      <div class="setting-grid">
        <div class="card"><h5>字数</h5><div style="font-family:var(--serif);font-size:30px">48.6<span style="font-size:14px;color:var(--ink-3)"> 万字</span></div><p class="muted" style="margin:4px 0 0">186 章 · 近 30 天 +2.1 万</p></div>
        <div class="card"><h5>伏笔</h5><div style="font-family:var(--serif);font-size:30px">9 <span style="font-size:14px;color:var(--ink-3)">条待回收</span></div><p class="muted" style="margin:4px 0 0">其中 2 条已超过预计回收章节</p></div>
      </div>
      <div class="section-title">节奏标签分布</div>
      <div class="card">
        <div style="display:flex;align-items:flex-end;gap:6px;height:110px">
          ${[38, 55, 72, 90, 100, 64, 42, 78, 95, 60, 34, 50].map((h) => `<div style="flex:1;background:var(--cinnabar);opacity:.55;height:${h}%;border-radius:4px 4px 0 0"></div>`).join('')}
        </div>
        <p class="muted" style="margin:8px 0 0">按章节顺序，标签来源：细纲 · 可编辑</p>
      </div>
    </div>`;
}
/* ---------------- 数据保护：备份 / 恢复 / 回收站 / 设备 ---------------- */
function renderData() {
  $('viewData').innerHTML = `
    <div class="view-inner">
      <div class="view-head"><h1>数据保护</h1><span class="sub">手动完整备份 · 隔离恢复 · 回收站</span></div>
      <div class="banner ${store.pendingOps ? 'warn' : 'ok'}">
        ${store.pendingOps ? '<b>存在待同步修改：</b>发起备份前需先同步或解决冲突，避免产生不完整快照。' : '当前设备已同步；其他离线设备的修改不会包含在备份中。'}
      </div>
      <div class="section-title">备份</div>
      <div class="list">
        ${store.backups.map((b) => `
          <div class="list-item"><div class="grow"><div class="title">${esc(b.at)} <span class="tag teal">${esc(b.state)}</span></div>
            <div class="meta">${esc(b.email)} · 加密包保留 ${esc(b.keep)}</div></div>
            <button class="icon-btn" onclick="toast('需要登录并再次验证才能下载（原型）。')">下载</button>
          </div>`).join('')}
      </div>
      <div style="display:flex;gap:8px;margin-top:10px">
        <button class="icon-btn primary" onclick="openBackup()">发起完整备份</button>
        <button class="icon-btn" onclick="openRestore()">恢复备份包…</button>
      </div>
      <div class="section-title">回收站（默认 30 天）</div>
      <div class="list">
        <div class="list-item"><div class="grow"><div class="title">章节 · 雪夜封山（草稿）</div><div class="meta">删除于 12 月 6 日 · 剩余 27 天 · 事件停用 2 条</div></div>
          <button class="icon-btn" onclick="toast('恢复前会列出重新启用的事件与引用影响（原型）。')">恢复…</button></div>
      </div>
      <div class="section-title">登录与设备</div>
      <div class="list">
        ${store.devices.map((d) => `
          <div class="list-item"><div class="grow"><div class="title">${esc(d.name)} ${d.current ? '<span class="tag teal">当前</span>' : ''}${d.revoked ? '<span class="tag gray">已撤销</span>' : ''}</div><div class="meta">最近活跃：${esc(d.last)}</div></div>
            ${!d.revoked ? '<button class="icon-btn danger" onclick="toast(\'该设备会话已立即失效（原型）。\')">撤销</button>' : ''}
          </div>`).join('')}
      </div>
      <div class="banner warn" style="margin-top:14px">本地离线副本首版不做加密。设备共享、丢失或浏览器清理会导致明文数据丢失/泄露；请定期备份。</div>
    </div>`;
}

function openBackup() {
  const blocked = store.pendingOps > 0;
  openModal('完整工作区备份', `
    ${blocked ? '<div class="banner bad"><b>暂不能生成：</b>当前设备有 ' + store.pendingOps + ' 条待同步修改或冲突。请先在同步面板处理，备份不会自动包含。</div>' : '<div class="banner ok">当前设备已同步。其他离线设备的修改不在本次快照内，界面会明确说明。</div>'}
    <label class="field"><span>恢复口令（本次专用，服务器不保存）</span><input type="password" id="bkPass" placeholder="至少 12 位，务必自行保管"></label>
    <label class="checkbox"><input type="checkbox" id="bkEmail"> 加密包生成后尝试发送到已配置邮箱（超过 20MB 会失败并保留下载）</label>
    <div class="banner warn" style="margin-top:12px"><b>口令丢失 = 备份不可恢复。</b>口令不会进入日志、备份包或邮件；系统不提供找回。</div>
  `, `
    <span class="note">包保留 7 天（可配 1~30 天）。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" ${blocked ? 'disabled' : 'onclick="startBackup()"'}>开始加密</button>`);
}
function startBackup() {
  const pass = $('bkPass').value;
  const email = $('bkEmail').checked;
  if (pass.length < 12) return toast('恢复口令至少 12 位。', 'warn');
  closeModal();
  openModal('正在生成加密包', `
    <div class="progress"><i id="bkBar" style="width:6%"></i></div>
    <p class="muted" id="bkStep" style="margin-top:10px">读取一致性快照…</p>
    <div class="banner info">口令仅在本任务内存中使用，任务结束即清空。</div>
  `, '<button class="icon-btn" disabled>请稍候</button>');
  const steps = ['读取一致性快照…', '加密分块（Argon2id + AEAD）…', '写入 manifest 与分段校验和…', email ? '尝试发送邮件…' : '生成下载链接…'];
  let k = 0;
  const timer = setInterval(() => {
    k++;
    $('bkBar').style.width = Math.min(100, 6 + k * 24) + '%';
    $('bkStep').textContent = steps[Math.min(k, steps.length - 1)];
    if (k >= steps.length) {
      clearInterval(timer);
      const emailFailed = email;
      setTimeout(() => {
        openModal('备份完成', `
          <div class="banner ok"><b>包生成成功</b>：${store.books.length} 本书 · 正文历史 · 回收站 · 事件与规则。</div>
          <div class="banner ${emailFailed ? 'bad' : 'info'}">${emailFailed
            ? '<b>邮件失败：</b>附件超过 20MB / 邮件服务不可用。任务标记失败，加密包已保留，可登录下载。'
            : '加密包已生成，可登录下载。'}</div>
          <div class="banner warn">口令不在包内；请确认已离线保存。</div>
        `, `
          <button class="icon-btn" onclick="closeModal()">关闭</button>
          <button class="icon-btn primary" onclick="closeModal();openRestore()">试试恢复</button>`);
        store.backups.unshift({ id: 'b' + Date.now(), at: '刚刚', state: '生成成功 · 可下载', email: emailFailed ? '邮件失败' : '未发送', keep: '7 天' });
        renderData();
      }, 500);
    }
  }, 380);
}

function openRestore() {
  openModal('恢复备份包', `
    <div class="banner info">默认恢复为<b>独立工作区副本</b>，当前工作区保留；你核对后才会切换。</div>
    <label class="field"><span>选择加密包</span><input type="text" value="zhi-xuan-backup-20261209.zxbackup"></label>
    <label class="field"><span>恢复口令</span><input type="password" id="rsPass" placeholder="备份时设置的口令"></label>
    <label class="checkbox"><input type="checkbox"> 仅校验，不导入（原型）</label>
  `, `
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="doRestore()">校验并恢复</button>`);
}
function doRestore() {
  const bad = !$('rsPass').value.trim();
  closeModal();
  openModal(bad ? '恢复失败 · 口令错误' : '恢复完成 · 独立副本', bad ? `
    <div class="banner bad"><b>口令错误：</b>校验在解密前失败。现有工作区保持不变，没有部分成功。</div>
  ` : `
    <div class="banner ok">已导入隔离副本「恢复副本 · 2026-12-09」，全部校验通过。</div>
    <table class="impact-table">
      <tr><th>检查项</th><th>结果</th></tr>
      <tr><td>格式 / 完整性</td><td>通过</td></tr>
      <tr><td>书籍结构 · 章节 · 设定 · 事件 · 库存 · 规则</td><td>通过</td></tr>
      <tr><td>回收站与正文历史</td><td>通过（32 个版本，含 3 个手动保留）</td></tr>
      <tr><td>需重新配置</td><td>AI 连接、邮件地址（凭据不随包）</td></tr>
    </table>
    <div class="banner warn">当前设备有 1 处本地待处理冲突；切换前需先处理，否则可能覆盖本机修改。原工作区将保留。</div>
  `, bad ? `<button class="icon-btn" onclick="closeModal()">关闭</button><button class="icon-btn primary" onclick="closeModal();openRestore()">重新输入</button>`
    : `<button class="icon-btn" onclick="closeModal()">稍后核对</button><button class="icon-btn primary" onclick="closeModal();openSync()">处理本地冲突并切换…</button>`, true);
}
/* ---------------- 同步与冲突裁决 ---------------- */
function isInConflict() { return !!(store.reorderConflict || store.routineConflicts); }
function openSync() {
  if (!isInConflict()) {
    openModal('同步', `
      <div class="banner ok">全部已同步。离线编辑的内容会在联网后自动推送，失败会显示原因并保留本地内容。</div>
      <div class="list">
        <div class="list-item"><div class="grow"><div class="title">模拟断网</div><div class="meta">用于体验“离线编辑 + 恢复联网”</div></div><button class="icon-btn" onclick="goOffline()">断网</button></div>
        <div class="list-item"><div class="grow"><div class="title">模拟两设备改同一段</div><div class="meta">产生基准 + 双方版本，绝不会自动覆盖</div></div><button class="icon-btn" onclick="makeConflict()">生成冲突</button></div>
      </div>`, '<button class="icon-btn" onclick="closeModal()">关闭</button>');
    return;
  }
  openModal('同步 · 待处理', `
    ${store.reorderConflict ? `
      <div class="card"><h5><span class="tag amber">排序冲突</span>事件序号被占用</h5>
        <p class="muted" style="margin:0 0 8px">你在桌面把事件调到第 1 位，但手机端已先把另一个事件放在第 1 位。两方都保留。</p>
        <button class="icon-btn" onclick="resolveOrderConflict()">查看并选择</button></div>` : ''}
    ${store.routineConflicts ? `
      <div class="card"><h5><span class="tag cinnabar">正文冲突</span>同一段被两端修改</h5>
        <div class="diff-grid">
          <div class="diff-col"><h6>桌面端（本地）</h6><pre>丹带来了。<span class="add">顾长歌把瓷瓶放在桥栏上。</span></pre></div>
          <div class="diff-col"><h6>手机端（服务端）</h6><pre>丹带来了。<span class="add">尹青衡先把铜铃摘了下来。</span></pre></div>
        </div>
        <p class="muted" style="margin:10px 0 0">确认前草稿锁定，避免一边合并一边继续改。</p>
        <div style="display:flex;gap:8px;margin-top:10px">
          <button class="icon-btn" onclick="resolveText('merge')">进入合并编辑</button>
          <button class="icon-btn primary" onclick="resolveText('both')">两段都保留（生成冲突副本）</button>
        </div>
      </div>` : ''}
  `, `<span class="note">冲突未解决前不会标记为已同步。</span><button class="icon-btn" onclick="closeModal()">稍后</button>
    ${isInConflict() ? '<button class="icon-btn primary" onclick="syncAll()">全部重试</button>'
      : '<button class="icon-btn primary" onclick="syncAll()">立即同步</button>'}`);
}
function syncAll() {
  if (isInConflict()) return toast('仍有未解决冲突，不能标记为已同步。', 'warn');
  store.synced = true; store.pendingOps = 0; store.conflicts = 0;
  closeModal(); renderAll();
  if (store.offline) return toast('仍处于离线状态，恢复网络后才会推送。', 'warn');
  toast('同步完成：已确认的内容全部到达服务器。', 'ok');
}
function makeConflict() {
  store.routineConflicts = 1; store.conflicts = 1; store.synced = false;
  store.reorderConflict = 0;
  renderAll();
  toast('已生成冲突副本：基准 + 桌面端 + 手机端三方保留。', 'warn');
  openSync();
}
function resolveText(mode) {
  store.editing = true;
  store.conflicts = store.reorderConflict ? 1 : 0;
  if (mode === 'both') {
    const ch = store.chapter[store.currentChapter];
    ch.body[3] = '“丹带来了？”尹青衡先把铜铃摘了下来。';
    ch.body[4] = '“带来了。”顾长歌把瓷瓶放在桥栏上。';
  }
  store.routineConflicts = 0;
  closeModal(); renderAll();
  if (mode === 'merge') openMergeEditor();
  else toast('已保留双方内容并生成本地副本；合并完成前不会覆盖任何一侧。', 'ok');
}
function openMergeEditor() {
  openModal('合并编辑', `
    <div class="banner warn">以下两段都来自作者本人。编辑合并结果后，仍需手动确认；刷新不会丢失草稿。</div>
    <div class="diff-grid">
      <div class="diff-col"><h6>桌面端</h6><pre>“带来了。”<b>顾长歌把瓷瓶放在桥栏上。</b></pre></div>
      <div class="diff-col"><h6>手机端</h6><pre>“带来了。”<b>尹青衡先把铜铃摘了下来。</b></pre></div>
    </div>
    <label class="field" style="margin-top:12px"><span>合并结果</span><textarea id="mergeText">尹青衡先把铜铃摘了下来。“带来了。”顾长歌把瓷瓶放在桥栏上。</textarea></label>
  `, `
    <button class="icon-btn" onclick="closeModal()">保存草稿</button>
    <button class="icon-btn primary" onclick="finishMerge()">确认合并</button>`);
}
function finishMerge() {
  store.editing = false; store.conflicts = 0; store.synced = false; store.pendingOps = 1;
  closeModal(); renderAll();
  toast('已确认合并结果；等待同步到服务器。另一侧版本仍保留在历史中。', 'ok');
}
function resolveOrderConflict() {
  openModal('排序冲突 · 两个候选', `
    <div class="banner info">两个操作都涉及章内序号 1，无法自动合并。请选择保留哪个，或改成其他序号。</div>
    <div class="list">
      <div class="list-item click" onclick="pickOrder('a')"><div class="grow"><div class="title">桌面：洞府静修 → 1</div><div class="meta">来源：MacBook · 今天 21:08</div></div></div>
      <div class="list-item click" onclick="pickOrder('b')"><div class="grow"><div class="title">手机：玄桥北岸 → 1</div><div class="meta">来源：手机 · 今天 18:40</div></div></div>
    </div>`, '<button class="icon-btn" onclick="closeModal()">关闭</button>', true);
}
function pickOrder(which) {
  store.reorderConflict = 0;
  store.conflicts = store.routineConflicts ? 1 : 0;
  store.timelineRevision++;
  closeModal(); renderAll();
  toast('已保留' + (which === 'a' ? '桌面' : '手机') + '版本，另一侧记为待合并副本。', 'ok');
}

function goOffline() {
  store.offline = true;
  store.pendingOps = 0;
  closeModal(); renderAll();
  toast('已断开网络：仍可查看/编辑已下载的书，保存到本机。', 'warn');
  setTimeout(() => {
    openModal('离线编辑', `
      <div class="banner warn">现在处于离线状态。正文、大纲、设定可继续编辑；AI、同步、完整备份不可用。</div>
      <label class="field"><span>试试在写作台继续改一段</span><textarea id="offText">顾长歌走上桥面，第七步时识海忽然一响。</textarea></label>
      <div class="banner info">保存状态会先显示“保存中 → 已保存到本机”，联网后才变成“已同步”。</div>
    `, `<button class="icon-btn" onclick="closeModal()">知道了</button>
      <button class="icon-btn primary" onclick="saveOfflineDraft()">保存到本机</button>`);
  }, 500);
}
function saveOfflineDraft() {
  store.pendingOps += 1; store.synced = false;
  closeModal(); renderSyncPill();
  toast('已离线保存到本机（' + store.pendingOps + ' 条待推送）。', 'ok');
}
function goOnline() {
  store.offline = false;
  renderAll();
  toast('网络恢复，开始自动同步…', 'ok');
  setTimeout(() => {
    if (store.routineConflicts) toast('同步发现冲突，已保留双方版本。', 'warn');
    else toast('同步完成。', 'ok');
    renderAll();
  }, 1200);
}

/* ---------------- AI ---------------- */
function openAiTask() {
  openModal('AI 辅助 · 显式触发', `
    <div class="banner info">在你确认资料清单前，<b>不会向任何外部服务发送正文</b>。默认只用当前时点及以前、适合当前视角的资料。</div>
    <label class="field"><span>任务</span><select id="aiKind"><option>按本章续写</option><option>润色选中段落</option><option>提取设定候选</option><option>逻辑检查（暴躁编辑）</option></select></label>
    <label class="field"><span>目标时点</span><input type="text" value="事件 1 后 · 通玄三重" disabled></label>
    <label class="checkbox"><input type="checkbox" id="aiFuture" onchange="aiRelax(this.checked)"> 放宽到未来章节（会让你确认剧透范围）</label>
  `, `<span class="note">调用前会展示将发送的资料。</span><button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn primary" onclick="aiContext()">生成资料清单</button>`);
}
function aiRelax(on) {
  if (on) toast('放宽会新增未来资料，稍后需确认。', 'warn');
}
function aiContext() {
  openModal('资料清单 · 发送前确认', `
    <div class="banner warn"><b>${$('aiFuture').checked ? '已放宽到未来' : '默认边界'}：</b>
      ${$('aiFuture').checked ? '将新增第六章后半段（含「旧印」身份揭示），这是剧透。' : '未包含任何未来章节与角色未知秘密。'}</div>
    <table class="impact-table">
      <tr><th>来源</th><th>内容</th><th>版本</th><th></th></tr>
      <tr><td>正文</td><td>第五章已写 8 段（约 3,620 字）</td><td>v5</td><td><span class="tag teal">已选</span></td></tr>
      <tr><td>大纲</td><td>卷三细纲 + 本章目标</td><td>v2</td><td><span class="tag teal">已选</span></td></tr>
      <tr><td>设定</td><td>顾长歌、玄桥（真实视角 5 项）</td><td>v4</td><td><span class="tag teal">已选</span></td></tr>
      <tr><td>事件</td><td>ev1 破境、ev2 炼丹</td><td>v1</td><td><span class="tag teal">已选</span></td></tr>
      ${$('aiFuture').checked ? '<tr><td>未来章节</td><td>第六章后半 · <span class="tag cinnabar">剧透</span></td><td>v3</td><td><span class="tag amber">已放宽</span></td></tr>' : ''}
    </table>
    <div class="banner info">发送的是资料摘要，不是整个工作区。任务记录模型、时点与来源，用于追溯。</div>
  `, `<span class="note">不追加不需要的正文与设定。</span>
    <button class="icon-btn" onclick="closeModal()">取消</button>
    <button class="icon-btn" onclick="toast('已取消本次发送。','warn')">移除未来资料</button>
    <button class="icon-btn primary" onclick="aiRun()">确认并发送</button>`, true);
}
function aiRun() {
  openModal('AI 结果 · 候选（未写入）', `
    <div class="banner info">候选不会修改正式内容；确认后仅写入你选中的条目。</div>
    <div class="diff-grid">
      <div class="diff-col"><h6>现有段落</h6><pre>走出七步，识海深处忽然传来一声极轻的剑鸣。</pre></div>
      <div class="diff-col"><h6>候选</h6><pre>走出七步，识海深处忽然传来一声极轻的剑鸣——<span class="add">像有人在很远处拨动了他的一根念头。</span></pre></div>
    </div>
    <div class="banner warn" style="margin-top:12px">目标章节在你发起任务后被修改过（v5 → v6），接受前需重新确认差异。</div>
    <div class="banner"><b>模型：</b>默认模型 · <b>费用：</b>未知（服务商未返回）· 状态：已完成</div>
  `, `<button class="icon-btn" onclick="aiDiscard()">丢弃</button>
    <button class="icon-btn" onclick="aiAccept()">部分接受…</button>`, true);
}
function aiAccept() {
  store.timelineRevision++;
  closeModal(); renderAll();
  toast('已接受 1 处候选并写入正文；其余保持原样。目标变化已重新确认。', 'ok');
}
function aiDiscard() { closeModal(); toast('候选已丢弃，正式内容未改变。'); }

function openRevisions() {
  openModal('历史版本', `
    <div class="banner info">未 pin 版本默认保留 30 天；手动保留的版本超过 30 天仍可恢复。</div>
    <div class="list">
      <div class="list-item"><div class="grow"><div class="title">今天 21:14 <span class="tag teal">当前</span></div><div class="meta">3,620 字</div></div></div>
      <div class="list-item"><div class="grow"><div class="title">今天 20:02 <span class="tag gray">自动</span></div><div class="meta">3,588 字</div></div><button class="icon-btn" onclick="toast('恢复会生成新版本，不覆写历史。')">对比</button></div>
      <div class="list-item"><div class="grow"><div class="title">12 月 6 日 · 手动保留 <span class="tag amber">pin</span></div><div class="meta">3,502 字</div></div><button class="icon-btn" onclick="toast('恢复为新的正文版本。')">恢复</button></div>
    </div>`, '<button class="icon-btn" onclick="closeModal()">关闭</button>');
}
function openDevices() { setView('data'); closeModal(); toast('数据保护页包含会话与设备撤销。'); }
function openSearch() { setView('search'); }
function openOutlineBoard() {
  openModal('细纲看板', `
    <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:10px">
      ${['待写', '进行中', '完成'].map((s, i) => `
        <div class="card" style="margin:0"><h5>${s}</h5>
          ${['玄桥试剑', '雪夜封山', '归墟来信'].slice(0, 3 - i).map((t) => `<div class="list-item" style="margin-bottom:6px;padding:8px 10px"><div class="grow"><div class="title">${t}</div><div class="meta">${['高潮', '铺垫', '日常'][i]}</div></div></div>`).join('') || '<div class="empty">—</div>'}
        </div>`).join('')}
    </div>
  `, '<button class="icon-btn" onclick="closeModal()">关闭</button>', true);
}
function setMode(btn, mode) {
  [...btn.parentElement.children].forEach((b) => b.classList.remove('on'));
  btn.classList.add('on');
  store.mode = mode;
  $('docTitle').contentEditable = mode === 'write';
  $('docBody').contentEditable = mode === 'write';
  toast(mode === 'read' ? '只读模式：移动端也可查看。' : '写作模式。');
}
function endEdit(save) {
  store.editing = false;
  renderAll();
}
/* ---------------- 演示控制 ---------------- */
function openDemo() {
  openModal('原型说明 · 演示开关', `
    <p style="margin-top:0;color:var(--ink-3)">这些开关用于演示边界行为，真实产品中对应失败注入与人为操作。</p>
    <div class="list">
      <div class="list-item"><div class="grow"><div class="title">离线 / 联网</div><div class="meta">离线保存只在本机，联网后自动推送</div></div>
        <button class="icon-btn" onclick="${store.offline ? 'goOnline()' : 'goOffline()'}">${store.offline ? '联网' : '断网'}</button></div>
      <div class="list-item"><div class="grow"><div class="title">两设备改同一段</div><div class="meta">产生基准 + 双方版本，交作者裁决</div></div>
        <button class="icon-btn" onclick="makeConflict()">生成冲突</button></div>
      <div class="list-item"><div class="grow"><div class="title">库存不足</div><div class="meta">推演与入账被阻断，不把未知当零</div></div>
        <button class="icon-btn" onclick="store.inventoryShortage=!store.inventoryShortage;closeModal();renderAll();toast(store.inventoryShortage?'已模拟库存不足':'已恢复库存')">${store.inventoryShortage ? '恢复' : '触发'}</button></div>
      <div class="list-item"><div class="grow"><div class="title">本地保存失败</div><div class="meta">显示失败并可重试，不伪装为成功</div></div>
        <button class="icon-btn" onclick="simulateSaveFail()">模拟</button></div>
    </div>
    <div class="banner info">提示：按 <b>Ctrl/⌘ + K</b> 搜索；点击正文里的“顾长歌 / 尹青衡 / 回阳丹”打开设定卡。</div>
  `, '<button class="icon-btn primary" onclick="closeModal()">关闭</button>', true);
}
function simulateSaveFail() {
  closeModal();
  store.saveState = 'failed'; setSaveState('failed');
  toast('本地存储失败（配额或浏览器清理）：草稿仍在编辑器中，请重试或导出。', 'bad');
}

/* ---------------- 启动 ---------------- */
function renderAll() {
  renderBooks();
  renderNav();
  renderTree();
  renderSyncPill();
  renderAside();
  if (store.view === 'editor') selectChapter(store.currentChapter, true);
  if (store.view !== 'editor') ({ timeline: renderTimeline, knowledge: renderKnowledge, rules: renderRules, search: renderSearch, stats: renderStats, data: renderData }[store.view] || (() => {}))();
}
document.addEventListener('keydown', (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') { e.preventDefault(); openSearch(); }
  if (e.key === 'Escape') closeModal();
});
document.addEventListener('click', (e) => {
  const t = e.target.closest('[data-entity]');
  if (t) openEntityCard(t.dataset.entity, e);
});
setTimeout(() => {
  renderAll();
  toast('原型已载入：点右栏「此情景」、或右上的同步状态开始体验。');
}, 30);
