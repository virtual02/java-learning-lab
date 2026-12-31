// 用前端真实的 md() 渲染全部知识点内容，校验代码块、表格与标记配对
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const app = fs.readFileSync(path.join(root, 'src/main/resources/static/app.js'), 'utf8');
const names = ['esc', 'inline', 'splitRow', 'renderTable', 'md'];
let code = '';
for (const n of names) {
  const m = app.match(new RegExp('function ' + n + '\\([^)]*\\)[\\s\\S]*?\\n  \\}'));
  if (!m) { console.error('cannot extract function', n); process.exit(1); }
  code += m[0] + '\n';
}
const f = eval('(function(){' + code + '; return { md: md }; })()');
const c = JSON.parse(fs.readFileSync(path.join(root, 'src/main/resources/learning/content.json'), 'utf8'));
let ok = true, codeBlocks = 0, tables = 0;
for (const [id, p] of Object.entries(c.points)) {
  for (const d of p.deep) {
    const fences = (d.body.match(/```/g) || []).length / 2;
    const html = f.md(d.body);
    codeBlocks += fences;
    tables += (html.match(/<table>/g) || []).length;
    const opens = (html.match(/<pre class="code">/g) || []).length;
    if (opens !== fences) { console.log('PRE MISMATCH', id, d.title, fences, opens); ok = false; }
    if (html.includes('```')) { console.log('STRAY FENCE', id, d.title); ok = false; }
    if (html.includes('<p><pre')) { console.log('WRAPPED PRE', id, d.title); ok = false; }
    if (html.includes('|---') || html.includes('<p>|')) { console.log('RAW TABLE', id, d.title); ok = false; }
    if ((d.body.match(/`/g) || []).length % 2 !== 0) { console.log('ODD BACKTICKS', id, d.title); ok = false; }
    if ((d.body.match(/\*\*/g) || []).length % 2 !== 0) { console.log('ODD BOLD', id, d.title); ok = false; }
  }
  if ((p.concept.match(/`/g) || []).length % 2 !== 0) { console.log('ODD BACKTICKS concept', id); ok = false; }
  if ((p.concept.match(/\*\*/g) || []).length % 2 !== 0) { console.log('ODD BOLD concept', id); ok = false; }
  if (f.md(p.concept).includes('<pre')) { console.log('PRE IN CONCEPT', id); ok = false; }
  for (const q of p.quiz) {
    const h = f.md(q.explain);
    if (!h || h.includes('`')) { console.log('QUIZ EXPLAIN', id); ok = false; }
  }
}
console.log('points:', Object.keys(c.points).length, '| deep code blocks:', codeBlocks, '| tables:', tables, '| all ok:', ok);
if (!ok) process.exit(1);
