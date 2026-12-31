// 合并 content-src/points/*.json 与 meta.json，生成 resources/learning/content.json
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const meta = JSON.parse(fs.readFileSync(path.join(__dirname, 'meta.json'), 'utf8'));
const out = { phases: [], points: {} };

let errors = 0;
for (const ph of meta.phases) {
  const phase = { id: ph.id, title: ph.title, week: ph.week, summary: ph.summary, points: [] };
  for (const id of ph.pointIds) {
    const file = path.join(__dirname, 'points', id + '.json');
    if (!fs.existsSync(file)) {
      console.error('MISSING point file:', id);
      errors++;
      continue;
    }
    let p;
    try {
      p = JSON.parse(fs.readFileSync(file, 'utf8'));
    } catch (e) {
      console.error('BAD JSON', id, e.message);
      errors++;
      continue;
    }
    if (p.id !== id) { console.error('ID mismatch', id, p.id); errors++; }
    p.phase = ph.title;
    const check = [];
    if (!p.concept || p.concept.length < 800) check.push('concept too short (' + (p.concept || '').length + ')');
    if (!Array.isArray(p.deep) || p.deep.length < 2) check.push('deep < 2');
    if (!Array.isArray(p.pitfalls) || p.pitfalls.length < 3) check.push('pitfalls < 3');
    if (!p.code || p.code.length < 80) check.push('code too short');
    if (!Array.isArray(p.interview) || p.interview.length < 5) check.push('interview < 5');
    if (!Array.isArray(p.quiz) || p.quiz.length < 3) check.push('quiz < 3');
    (p.quiz || []).forEach((q, i) => {
      if (!Array.isArray(q.options) || q.options.length !== 4) check.push('quiz ' + i + ' options != 4');
      if (typeof q.answer !== 'number' || q.answer < 0 || q.answer > 3) check.push('quiz ' + i + ' answer invalid');
    });
    if (check.length) { console.error('QUALITY', id, check.join('; ')); errors++; }
    phase.points.push({ id: p.id, title: p.title, tagline: p.tagline, demoKey: p.demoKey || null });
    out.points[id] = p;
    console.log('ok', id.padEnd(16), 'concept=' + p.concept.length, 'deep=' + p.deep.length,
      'pitfalls=' + p.pitfalls.length, 'interview=' + p.interview.length, 'quiz=' + p.quiz.length,
      'code=' + p.code.length);
  }
  out.phases.push(phase);
}

if (errors) {
  console.error('BUILD FAILED, errors=' + errors);
  process.exit(1);
}
const target = path.join(root, 'src/main/resources/learning/content.json');
fs.writeFileSync(target, JSON.stringify(out, null, 2) + '\n', 'utf8');

// 统计
let total = 0, codeChars = 0, qaChars = 0;
for (const k of Object.keys(out.points)) {
  const p = out.points[k];
  total += p.concept.length + p.deep.reduce((a, d) => a + d.body.length, 0);
  codeChars += p.code.length;
  qaChars += p.interview.reduce((a, q) => a + q.a.length, 0);
}
console.log('WROTE', target);
console.log('points=' + Object.keys(out.points).length,
  '正文(概念+深入)=' + total + '字',
  '代码=' + codeChars + '字符',
  '面试答案=' + qaChars + '字',
  '面试题=' + Object.values(out.points).reduce((a, p) => a + p.interview.length, 0),
  '自测题=' + Object.values(out.points).reduce((a, p) => a + p.quiz.length, 0));
