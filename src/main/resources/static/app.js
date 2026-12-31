(function () {
  var state = { catalog: [], flat: [], visited: new Set(), current: null };
  var LS_KEY = 'java-lab-visited-v1';

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function inline(text) {
    return text
      .replace(/`([^`]+?)`/g, '<code>$1</code>')
      .replace(/\*\*([^*]+?)\*\*/g, '<strong>$1</strong>');
  }

  function splitRow(line) {
    return line.replace(/^\s*\|/, '').replace(/\|\s*$/, '').split('|').map(function (c) { return c.trim(); });
  }

  function renderTable(lines) {
    var head = splitRow(lines[0]);
    var html = '<div class="md-table"><table><thead><tr>' + head.map(function (c) {
      return '<th>' + inline(c) + '</th>';
    }).join('') + '</tr></thead><tbody>';
    lines.slice(2).forEach(function (line) {
      html += '<tr>' + splitRow(line).map(function (c) {
        return '<td>' + inline(c) + '</td>';
      }).join('') + '</tr>';
    });
    return html + '</tbody></table></div>';
  }

  function md(text) {
    if (!text) return '';
    var s = esc(text);
    s = s.replace(/```([\s\S]*?)```/g, function (m, code) {
      return '<pre class="code">' + code.replace(/^\n+|\n+$/g, '') + '</pre>';
    });
    return s.split(/\n{2,}/).map(function (p) { return p.trim(); }).filter(Boolean).map(function (p) {
      if (p.indexOf('<pre class="code">') === 0) return p;
      var lines = p.split('\n');
      if (lines.length >= 2 && lines[0].charAt(0) === '|'
          && /^\|?[\s:|-]+\|?$/.test(lines[1]) && lines[1].indexOf('-') >= 0) {
        return renderTable(lines);
      }
      return '<p>' + inline(p.replace(/\n/g, '<br>')) + '</p>';
    }).join('');
  }

  function api(url, body) {
    var opt = body === undefined ? {} : {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    };
    return fetch(url, opt).then(function (res) {
      if (!res.ok) throw new Error('请求失败 ' + res.status);
      return res.json();
    });
  }

  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  window.esc = esc;
  window.api = api;
  window.sleep = sleep;

  function renderSidebar() {
    var nav = document.getElementById('sidebar-nav');
    nav.innerHTML = state.catalog.map(function (ph) {
      return '<div class="nav-phase">' +
        '<div class="nav-phase-title"><span class="phase-dot"></span>' + esc(ph.title) + '<span class="nav-week">' + esc(ph.week) + '</span></div>' +
        ph.points.map(function (pt) {
          return '<a class="nav-item' + (state.current === pt.id ? ' active' : '') + '" href="#/p/' + pt.id + '">' +
            '<span class="nav-idx">' + esc(pt.no || '') + '</span>' +
            '<span class="nav-name">' + esc(pt.title) + '</span>' +
            (state.visited.has(pt.id) ? '<span class="nav-check"></span>' : '') +
            '</a>';
        }).join('') +
        '</div>';
    }).join('');
    var total = state.flat.length;
    var done = state.flat.filter(function (p) { return state.visited.has(p.id); }).length;
    document.getElementById('progress-text').textContent = done + ' / ' + total;
    document.getElementById('progress-fill').style.width = total ? (done / total * 100) + '%' : '0%';
  }

  function demoCount() {
    return state.flat.filter(function (p) { return p.demoKey; }).length;
  }

  function renderHome() {
    state.current = null;
    renderSidebar();
    var view = document.getElementById('view');
    view.innerHTML =
      '<section class="hero">' +
        '<div class="hero-eyebrow">JAVA · LEARNING LAB</div>' +
        '<h1>Java 学习实验室</h1>' +
        '<p class="hero-sub">把每个知识点做成可交互的实时演示：改参数、点按钮，看后端真实 Java 代码跑给你看。概念、代码、面试追问和自测，都放在同一条学习路径上。</p>' +
        '<div class="hero-stats">' +
          '<div class="stat"><b>4</b><span>学习阶段</span></div>' +
          '<div class="stat"><b>' + state.flat.length + '</b><span>知识点</span></div>' +
          '<div class="stat"><b>' + demoCount() + '</b><span>实时演示</span></div>' +
          '<div class="stat"><b>' + demoCount() + '</b><span>手写子项目</span></div>' +
        '</div>' +
      '</section>' +
      '<section class="phase-grid">' +
        state.catalog.map(function (ph) {
          return '<div class="phase-card">' +
            '<div class="phase-head"><span class="phase-title">' + esc(ph.title) + '</span><span class="phase-week">' + esc(ph.week) + '</span></div>' +
            '<div class="phase-desc">' + esc(ph.summary || '') + '</div>' +
            '<div class="phase-points">' +
              ph.points.map(function (pt) {
                return '<a class="phase-point" href="#/p/' + pt.id + '">' +
                  '<div><span class="pp-title">' + esc(pt.title) + '</span><span class="pp-tag">' + esc(pt.tagline) + '</span></div>' +
                  (pt.demoKey ? '<span class="pp-badge">实时演示</span>' : '<span class="pp-badge plain">概念 + 自测</span>') +
                  '</a>';
              }).join('') +
            '</div>' +
          '</div>';
        }).join('') +
      '</section>' +
      '<section class="how">' +
        '<h2>怎么用这个实验室</h2>' +
        '<ol class="how-steps">' +
          '<li>先读「概念」，用自己的话复述一遍本质；</li>' +
          '<li>在「实时演示」里改参数反复试，观察每一步输出，而不是死记结论；</li>' +
          '<li>对着「面试追问」自问自答，能讲清楚再进入下一节；</li>' +
          '<li>做「自测」题，答错的回到演示里再验证一次。</li>' +
        '</ol>' +
      '</section>';
    window.scrollTo(0, 0);
  }

  function renderQuiz(pt, root) {
    var items = pt.quiz || [];
    if (!items.length) {
      root.innerHTML = '<p class="hint">暂无自测题</p>';
      return;
    }
    root.innerHTML = items.map(function (q, qi) {
      return '<div class="quiz-item" data-q="' + qi + '">' +
        '<div class="quiz-q">' + (qi + 1) + '. ' + esc(q.q) + '</div>' +
        '<div class="quiz-opts">' + q.options.map(function (o, oi) {
          return '<button class="quiz-opt" data-q="' + qi + '" data-o="' + oi + '" type="button">' + esc(o) + '</button>';
        }).join('') + '</div>' +
        '<div class="quiz-explain" hidden></div>' +
        '</div>';
    }).join('');
    root.querySelectorAll('.quiz-opt').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var qi = Number(btn.getAttribute('data-q'));
        var oi = Number(btn.getAttribute('data-o'));
        var q = items[qi];
        var item = root.querySelector('.quiz-item[data-q="' + qi + '"]');
        if (!item || item.classList.contains('done')) return;
        item.classList.add('done');
        item.querySelectorAll('.quiz-opt').forEach(function (b, bi) {
          if (bi === q.answer) b.classList.add('correct');
          else if (bi === oi) b.classList.add('wrong');
          b.disabled = true;
        });
        var ex = item.querySelector('.quiz-explain');
        ex.hidden = false;
        ex.innerHTML = (oi === q.answer ? '<b class="ok">回答正确</b> ' : '<b class="no">再想一下</b> ') + md(q.explain || '');
      });
    });
  }

  function openPoint(id) {
    return api('/api/point/' + id).then(function (pt) {
      var meta = state.flat.filter(function (p) { return p.id === id; })[0] || {};
      pt.no = meta.no || '';
      pt.phaseTitle = meta.phaseTitle || '';
      state.current = id;
      if (!state.visited.has(id)) {
        state.visited.add(id);
        try { localStorage.setItem(LS_KEY, JSON.stringify(Array.from(state.visited))); } catch (e) { /* ignore */ }
      }
      renderSidebar();

      var idx = state.flat.map(function (p) { return p.id; }).indexOf(id);
      var prev = idx > 0 ? state.flat[idx - 1] : null;
      var next = idx >= 0 && idx < state.flat.length - 1 ? state.flat[idx + 1] : null;
      var view = document.getElementById('view');
      view.innerHTML =
        '<div class="point-head">' +
          '<div class="crumbs">' + esc(pt.phase || pt.phaseTitle) + '<span>/</span>' + esc(pt.no) + '</div>' +
          '<h1>' + esc(pt.title) + '</h1>' +
          '<p class="tagline">' + esc(pt.tagline) + '</p>' +
          '<div class="chips">' +
            (pt.tags || []).map(function (t) { return '<span class="chip">' + esc(t) + '</span>'; }).join('') +
            (pt.project ? '<span class="chip chip-project">' + esc(pt.project) + '</span>' : '') +
          '</div>' +
        '</div>' +
        '<section class="card concept">' +
          '<h2 class="sec-title">概念</h2>' +
          '<div class="md">' + md(pt.concept) + '</div>' +
        '</section>' +
        (pt.deep && pt.deep.length ? '<section class="card deep">' +
          '<h2 class="sec-title">深入理解</h2>' +
          pt.deep.map(function (d) {
            return '<div class="deep-block"><h3>' + esc(d.title) + '</h3><div class="md">' + md(d.body) + '</div></div>';
          }).join('') +
        '</section>' : '') +
        '<section class="card demo-card">' +
          '<h2 class="sec-title"><span class="live-dot"></span>' + esc(pt.demoTitle || '实时演示') + '</h2>' +
          '<div id="demo-root"></div>' +
        '</section>' +
        '<section class="card">' +
          '<h2 class="sec-title">关键结论</h2>' +
          '<ul class="keypoints">' + (pt.points || []).map(function (p) { return '<li>' + md(p) + '</li>'; }).join('') + '</ul>' +
        '</section>' +
        (pt.code ? '<section class="card"><h2 class="sec-title">核心代码</h2><pre class="code">' + esc(pt.code) + '</pre></section>' : '') +
        (pt.pitfalls && pt.pitfalls.length ? '<section class="card pitfalls">' +
          '<h2 class="sec-title">常见误区</h2>' +
          '<ul class="pitfall-list">' + pt.pitfalls.map(function (p) {
            return '<li>' + md(p) + '</li>';
          }).join('') + '</ul>' +
        '</section>' : '') +
        '<section class="card">' +
          '<h2 class="sec-title">面试追问</h2>' +
          '<div class="qa-list">' + (pt.interview || []).map(function (q) {
            return '<details class="qa"><summary>' + esc(q.q) + '</summary><div class="qa-a md">' + md(q.a) + '</div></details>';
          }).join('') + '</div>' +
        '</section>' +
        '<section class="card">' +
          '<h2 class="sec-title">自测</h2>' +
          '<div id="quiz-root"></div>' +
        '</section>' +
        '<div class="pager">' +
          (prev ? '<a class="pager-btn" href="#/p/' + prev.id + '"><span>上一节</span><b>' + esc(prev.title) + '</b></a>' : '<span></span>') +
          (next ? '<a class="pager-btn right" href="#/p/' + next.id + '"><span>下一节</span><b>' + esc(next.title) + '</b></a>' : '') +
        '</div>';

      var demoRoot = document.getElementById('demo-root');
      if (pt.demoKey && window.Demos && typeof window.Demos[pt.demoKey] === 'function') {
        window.Demos[pt.demoKey](demoRoot, pt);
      } else {
        demoRoot.innerHTML = '<p class="hint">本节以概念、面试追问和自测为主，交互演示会在后续版本补充。</p>';
      }
      renderQuiz(pt, document.getElementById('quiz-root'));
      window.scrollTo(0, 0);
    }).catch(function () {
      document.getElementById('view').innerHTML = '<div class="card"><p>知识点加载失败，请确认服务正在运行。</p></div>';
    });
  }

  function route() {
    if (window.__cleanup) {
      try { window.__cleanup(); } catch (e) { /* ignore */ }
      window.__cleanup = null;
    }
    var hash = location.hash || '#/';
    var m = hash.match(/^#\/p\/([\w-]+)/);
    if (m) openPoint(m[1]);
    else renderHome();
  }

  function init() {
    try {
      var saved = JSON.parse(localStorage.getItem(LS_KEY) || '[]');
      state.visited = new Set(Array.isArray(saved) ? saved : []);
    } catch (e) { state.visited = new Set(); }

    api('/api/catalog').then(function (catalog) {
      state.catalog = catalog || [];
      state.flat = [];
      state.catalog.forEach(function (ph) {
        ph.points.forEach(function (pt) {
          pt.phaseTitle = ph.title;
          state.flat.push(pt);
        });
      });
      state.flat.forEach(function (pt, i) {
        pt.no = String(i + 1).padStart(2, '0');
      });
      renderSidebar();
      window.addEventListener('hashchange', route);
      var menuBtn = document.getElementById('menu-btn');
      if (menuBtn) menuBtn.addEventListener('click', function () { document.body.classList.toggle('nav-open'); });
      var nav = document.getElementById('sidebar-nav');
      if (nav) nav.addEventListener('click', function (e) {
        if (e.target.closest && e.target.closest('.nav-item')) document.body.classList.remove('nav-open');
      });
      route();
    }).catch(function () {
      document.getElementById('view').innerHTML = '<div class="card"><p>无法连接后端服务，请确认 java-learning-lab 已在 8090 端口启动。</p></div>';
    });
  }

  document.addEventListener('DOMContentLoaded', init);
})();
