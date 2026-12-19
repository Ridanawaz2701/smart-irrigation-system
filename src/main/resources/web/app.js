// Dashboard page. It only shows what the Java program reports: all parsing, rule
// evaluation and irrigation happen in Java (see irrigation.ui.DashboardServer).
'use strict';
const $ = id => document.getElementById(id);
const POLL_MS = 200;
const SVG = 'http://www.w3.org/2000/svg';

let rules = [];            // valid rules of the text in the editor
let errors = [];           // problems in the text in the editor
let selectedLine = null;   // rule shown as a tree
let fired = {};            // rule line -> how often it fired in this run
let lit = {};              // rule line -> time it last fired
let run = 0, nextEvent = 0, entries = [], timer = null;

/** Creates an element. Text is set as text, never as HTML. */
function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
}
function svg(tag, attrs, text) {
  const e = document.createElementNS(SVG, tag);
  for (const k in attrs) e.setAttribute(k, attrs[k]);
  if (text !== undefined) e.textContent = text;
  return e;
}
async function api(path, body) {
  const r = await fetch('/api/' + path, body === undefined ? {} : { method: 'POST', body });
  const data = await r.json();
  if (!r.ok) throw new Error(data.error);
  return data;
}
function say(text, bad) {
  $('status').textContent = text;
  $('status').className = bad ? 'bad' : '';
}
function fail(e) {
  say(e instanceof TypeError ? 'The Java program does not answer. Start it again, then reload this page.' : e.message, true);
}

// ---------------- farm ----------------

const zoneName = id => 'Zone ' + id.replace('zone', '');

function buildZone(id) {
  const z = el('div', 'zone');
  z.id = id;
  const spray = el('div', 'spray');
  for (let i = -3; i <= 3; i++) {
    const d = el('i');
    d.style.cssText = `left:${i * 5}px;--dx:${i * 22}px;animation-delay:${-((i + 3) * 0.23 % 0.7)}s`;
    spray.append(d);
  }
  const crops = svg('svg', { class: 'crops', viewBox: '0 0 400 102', 'aria-hidden': 'true' });
  for (let i = 0; i < 6; i++) {
    const g = svg('g', { transform: `translate(${42 + i * 63} 102) scale(${i % 2 ? 0.92 : 1.05})` });
    g.append(svg('path', { class: 'stem', d: 'M0 0V-66' }));
    for (const [y, side] of [[-20, 1], [-20, -1], [-42, 1], [-42, -1], [-62, 1], [-62, -1]]) {
      const at = svg('g', { transform: `translate(0 ${y}) scale(${side} 1)` });
      at.append(svg('path', { class: 'leaf', d: 'M0 0C5-13 18-17 29-14C24-3 12 3 0 0Z' }));
      g.append(at);
    }
    crops.append(g);
  }
  const soil = el('div', 'soil');
  const scale = el('div', 'scale');
  for (const v of [25, 50, 75]) {
    const s = el('span', '', v + ' %');
    s.style.bottom = v + '%';
    scale.append(s);
  }
  const facts = el('div', 'facts');
  facts.append(el('strong', 'moist'), el('p', 'got'), el('p', 'last'));
  soil.append(el('div', 'wet'), scale, facts);
  z.append(el('div', 'drop-pipe'), spray, el('h3', '', zoneName(id)), el('div', 'temp'), crops, soil);
  $('farm').append(z);
}

function showZone(zone) {
  const z = $(zone.id), m = zone.moisture;
  z.querySelector('.moist').textContent = m + ' %';
  z.querySelector('.wet').style.height = m + '%';
  z.querySelector('.got').textContent = `Soil moisture, ${zone.liters} L received`;
  const dry = Math.max(0, Math.min(1, (45 - m) / 35));            // only for the picture: 45 % fresh, 10 % wilted
  z.style.setProperty('--crop', `color-mix(in srgb, #2f7132 ${100 - dry * 100}%, #9c7a22)`);
  z.querySelectorAll('.leaf').forEach(l => { l.style.transform = `rotate(${dry * 62}deg)`; });
}
function showTank(level, capacity) {
  $('water').style.height = level / capacity * 100 + '%';
  $('level').textContent = level + ' L';
  $('capacity').textContent = `of ${capacity} L`;
}
function resetFarm() {
  showTank(Number($('tank').value) || 100, Number($('tank').value) || 100);
  [60, 45, 70].forEach((m, i) => {
    const id = 'zone' + (i + 1);
    showZone({ id, moisture: m, liters: 0 });
    $(id).querySelector('.temp').textContent = '';
    $(id).querySelector('.last').textContent = '';
  });
}

// ---------------- a run ----------------

const OUTCOME = {
  IRRIGATED: e => `Gave ${e.liters} L`,
  SKIPPED: e => `Skipped ${e.liters} L, tank too low`,
  ALERTED: e => `Alert: ${e.message}`,
};

async function poll() {
  clearTimeout(timer);
  try {
    let s = await api('state?from=' + nextEvent);
    if (s.run !== run) {                       // another run started, for example in a second tab
      newRun(s.run);
      s = await api('state?from=0');
    }
    if (s.status === 'READY') return;
    showTank(s.tankLevel, s.tankCapacity);
    s.events.forEach(addEvent);
    nextEvent = s.from + s.events.length;
    s.zones.forEach(showZone);
    if (s.events.length) { drawLog(); drawGutter(); }
    const running = s.status === 'RUNNING';
    $('start').hidden = running;
    $('stop').hidden = !running;
    if (running) {
      say('Running. Three zone threads share one tank.');
      timer = setTimeout(poll, POLL_MS);
    } else {
      const verdict = s.drawn === s.delivered
        ? `${s.drawn} L left the tank and ${s.delivered} L reached the zones.`
        : `Water accounting error: ${s.drawn} L left the tank but ${s.delivered} L reached the zones.`;
      say((s.status === 'FINISHED' ? 'Run finished. ' : 'Run stopped. ') + verdict, s.drawn !== s.delivered);
    }
  } catch (e) {
    $('start').hidden = false;
    $('stop').hidden = true;
    fail(e);
  }
}
function newRun(number) {
  run = number; nextEvent = 0; entries = []; fired = {}; lit = {};
  resetFarm();
  drawLog();
  drawGutter();
}
function addEvent(e) {
  const z = $(e.zone), last = z.querySelector('.last');
  if (e.line === undefined) {                  // a new reading
    entries.push({ ...e, results: [] });
    const t = z.querySelector('.temp');
    t.textContent = e.temperature + ' °C';
    t.classList.toggle('hot', e.temperature > 40);
    last.textContent = 'No rule fired';
    return;
  }
  for (let i = entries.length - 1; i >= 0; i--) {
    if (entries[i].zone === e.zone) {
      entries[i].results.push(e);
      last.textContent = summary(entries[i].results);
      break;
    }
  }
  fired[e.line] = (fired[e.line] || 0) + 1;
  if (Date.now() - e.time > 2000) return;      // the page was reloaded: do not replay old effects
  lit[e.line] = Date.now();
  setTimeout(drawGutter, 950);
  if (e.outcome === 'IRRIGATED') {
    z.classList.add('flow');
    clearTimeout(z.flowTimer);
    z.flowTimer = setTimeout(() => z.classList.remove('flow'), 900);
  }
}
function summary(results) {
  const sum = o => results.filter(r => r.outcome === o).reduce((n, r) => n + r.liters, 0);
  const alerts = results.filter(r => r.outcome === 'ALERTED').length;
  const parts = [];
  if (sum('IRRIGATED')) parts.push(`gave ${sum('IRRIGATED')} L`);
  if (sum('SKIPPED')) parts.push(`skipped ${sum('SKIPPED')} L`);
  if (alerts) parts.push(alerts === 1 ? '1 alert' : alerts + ' alerts');
  const text = parts.join(', ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
function drawLog() {
  const log = $('log'), want = $('filter').value;
  const rows = [];
  for (const e of entries) {
    const results = want === 'all' ? e.results : e.results.filter(r => r.outcome === want);
    if (want !== 'all' && !results.length) continue;
    const row = el('div', 'entry'), who = el('div', 'who', zoneName(e.zone)), list = el('ul');
    who.append(el('span', '', `${e.moisture} %, ${e.temperature} °C`));
    if (!results.length) list.append(el('li', 'quiet', 'No rule fired'));
    for (const r of results) {
      const li = el('li', r.outcome, OUTCOME[r.outcome](r));
      li.append(el('span', '', 'line ' + r.line));
      list.append(li);
    }
    row.title = `Handled by thread ${e.thread}`;
    row.append(who, list);
    rows.unshift(row);
  }
  if (!rows.length) {
    rows.push(el('p', 'empty', entries.length ? 'Nothing of this kind happened yet.'
      : 'Nothing yet. Start a run to see every reading and the rules it fires.'));
  }
  log.replaceChildren(...rows);
}

$('run').addEventListener('submit', async ev => {
  ev.preventDefault();
  if (!$('start').hidden) {
    const seed = $('weather').value === 'same' ? 1000 : Math.floor(Math.random() * 1e6);
    try {
      const r = await api(`start?tank=${$('tank').value}&readings=${$('readings').value}&delay=${$('delay').value}&seed=${seed}`, $('source').value);
      newRun(r.run);
      poll();
    } catch (e) { fail(e); }
  }
});
$('stop').addEventListener('click', () => api('stop', '').catch(fail));
$('filter').addEventListener('change', drawLog);
$('tank').addEventListener('input', () => { if (!entries.length) resetFarm(); });

// ---------------- editor ----------------

const TOKEN = /(#.*)|("[^"\n]*")|\b(IF|THEN|AND|OR)\b|\b(IRRIGATE|ALERT)\b/g;

function paint() {
  const text = $('source').value, out = [];
  let at = 0;
  for (const m of text.matchAll(TOKEN)) {
    out.push(text.slice(at, m.index), el('span', m[1] ? 'c' : m[2] ? 's' : m[3] ? 'k' : 'a', m[0]));
    at = m.index + m[0].length;
  }
  out.push(text.slice(at) + '\n');
  $('paint').replaceChildren(...out);
  syncScroll();
}
function drawGutter() {
  const bad = new Set(errors.map(e => e.line)), now = Date.now();
  $('gutter').replaceChildren(...$('source').value.split('\n').map((_, i) => {
    const n = i + 1, row = el('div', bad.has(n) ? 'err' : now - (lit[n] || 0) < 900 ? 'lit' : '');
    row.append(el('span', '', n));
    if (fired[n]) row.append(el('b', '', fired[n] + '×'));
    return row;
  }));
  syncScroll();
}
function syncScroll() {
  const s = $('source');
  $('paint').scrollTop = $('gutter').scrollTop = s.scrollTop;
  $('paint').scrollLeft = s.scrollLeft;
}
$('source').addEventListener('scroll', syncScroll);

let checkTimer, checkNumber = 0;
$('source').addEventListener('input', () => {
  fired = {}; lit = {};                        // the counts belong to the text that was run
  paint();
  drawGutter();
  clearTimeout(checkTimer);
  checkTimer = setTimeout(check, 250);
});

async function check() {
  const mine = ++checkNumber;
  try {
    const r = await api(`check?moisture=${$('mIn').value}&temperature=${$('tIn').value}`, $('source').value);
    if (mine !== checkNumber) return;          // a newer check is on its way
    rules = r.rules;
    errors = r.errors;
  } catch (e) { fail(e); return; }
  const n = rules.length, count = n === 1 ? '1 valid rule' : n + ' valid rules';
  const lines = errors.length
    ? [el('p', '', errors.length === 1 ? `1 problem. The other rules still run (${count}).`
        : `${errors.length} problems. The other rules still run (${count}).`),
       ...errors.map(e => el('p', '', (e.line ? `Line ${e.line}: ` : '') + e.message
         + (e.message.startsWith("missing ';'") ? ' (the rule before this has no semicolon)' : '')))]
    : [el('p', n ? 'fine' : '', n ? `${count}, no problems` : 'There is no rule yet. Example: IF moisture < 30 THEN IRRIGATE 20;')];
  $('problems').replaceChildren(...lines);
  drawGutter();
  drawRules();
}

async function loadPolicy(name) {
  try {
    $('source').value = (await api('policy?name=' + encodeURIComponent(name))).text.replace(/\r\n/g, '\n');
    fired = {}; lit = {}; selectedLine = null;
    paint();
    await check();
    const firstRule = rules.length ? rules[0].line : 1;
    $('source').scrollTo(0, (firstRule - 2) * 22);       // 22 = line height; skip a long header comment
  } catch (e) { fail(e); }
}
$('policy').addEventListener('change', () => loadPolicy($('policy').value));

// ---------------- test a reading ----------------

for (const id of ['mIn', 'tIn']) {
  $(id).addEventListener('input', () => {
    $('mOut').textContent = $('mIn').value + ' %';
    $('tOut').textContent = $('tIn').value + ' °C';
    check();
  });
}

function drawRules() {
  if (!rules.some(r => r.line === selectedLine)) {
    const interesting = rules.find(r => r.tree.children.some(c => c.children.length)) || rules[0];
    selectedLine = interesting ? interesting.line : null;
  }
  const focused = document.activeElement && document.activeElement.dataset.line;
  $('ruleList').replaceChildren(...rules.map(r => {
    const b = el('button');
    b.type = 'button';
    b.dataset.line = r.line;
    b.setAttribute('aria-pressed', r.line === selectedLine);
    b.append(el('span', 'line', 'Line ' + r.line), el('span', '', r.action), el('span', r.fires ? 'yes' : 'no', r.fires ? 'Fires' : 'Does not fire'));
    b.addEventListener('click', () => { selectedLine = r.line; drawRules(); });
    return b;
  }));
  if (focused) {
    const again = $('ruleList').querySelector(`[data-line="${focused}"]`);
    if (again) again.focus();
  }
  const rule = rules.find(r => r.line === selectedLine);
  $('treeTitle').textContent = rule ? `Line ${rule.line} ${rule.fires ? 'fires' : 'does not fire'}: ${rule.action}` : 'No valid rule to show.';
  $('tree').replaceChildren(...(rule ? [drawTree(rule.tree)] : []));
}

/** Draws a condition tree. Leaves get the next free column; a parent sits above its two children. */
function drawTree(root) {
  const W = 176, H = 88, BOX = 40;
  let columns = 0, depth = 0;
  const links = [], nodes = [];
  (function place(node, level) {
    depth = Math.max(depth, level);
    const kids = node.children.map(c => place(c, level + 1));
    const x = kids.length ? (kids[0].x + kids[1].x) / 2 : columns++ * W + W / 2;
    const y = level * H + BOX / 2 + 2;
    for (const k of kids) {
      links.push(svg('path', { class: String(k.value), d: `M${x} ${y + BOX / 2}V${y + H / 2 + 8}H${k.x}V${k.y - BOX / 2}` }));
    }
    const w = node.children.length ? 62 : W - 14;
    const g = svg('g', { class: String(node.value) });
    g.append(svg('rect', { x: x - w / 2, y: y - BOX / 2, width: w, height: BOX, rx: node.children.length ? 20 : 4 }),
      svg('text', { x, y: y - 2 }, node.label), svg('text', { x, y: y + 14, class: 'val' }, String(node.value)));
    nodes.push(g);
    return { x, y, value: node.value };
  })(root, 0);
  const width = columns * W, height = depth * H + BOX + 4;
  const out = svg('svg', { width, height, viewBox: `0 0 ${width} ${height}`, role: 'img', 'aria-label': 'Condition tree' });
  out.append(...links, ...nodes);
  return out;
}

// ---------------- start ----------------

(async function init() {
  ['zone1', 'zone2', 'zone3'].forEach(buildZone);
  resetFarm();
  drawLog();
  try {
    const names = await api('policies');
    $('policy').replaceChildren(...names.map(n => new Option(n, n)));
    if (names.length) {
      $('policy').value = names.includes('assignment2.rules') ? 'assignment2.rules' : names[0];
      await loadPolicy($('policy').value);
    } else {
      $('policy').append(new Option('No files found'));
      $('source').value = 'IF moisture < 30 THEN IRRIGATE 20;\n';
      paint();
      await check();
    }
    say('Ready. Start a run to put the rules to work in three zones.');
    poll();
  } catch (e) { fail(e); }
})();
