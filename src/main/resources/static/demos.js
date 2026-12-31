(function () {
  var D = window.Demos = {};
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function q(root, sel) { return root.querySelector(sel); }
  function post(url, body) { return window.api(url, body); }
  function sleep(ms) { return window.sleep(ms); }
  function pad(s) { return String(s).replace(/[&<>"']/g, function (c) { return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]; }); }
  function cssVar(name) {
    var el = document.createElement('span');
    el.style.color = 'var(' + name + ')';
    document.body.appendChild(el);
    var v = getComputedStyle(el).color;
    el.remove();
    return v;
  }

  /* ============ 1. String ============ */
  D.string = function (root) {
    root.innerHTML =
      '<p class="demo-desc">点击按钮，下面每一行的结果都由后端 JVM 现场执行得到（返回真实布尔值），不是写死的答案。</p>' +
      '<div class="demo-actions"><button class="btn primary" id="str-run" type="button">运行全部实验</button><span class="hint" id="str-status">等待运行</span></div>' +
      '<div id="str-results" class="str-results"></div>';
    q(root, '#str-run').addEventListener('click', function () {
      var status = q(root, '#str-status');
      status.textContent = '执行中…';
      post('/api/demos/string/run', {}).then(function (data) {
        status.textContent = '共 ' + data.items.length + ' 个实验';
        q(root, '#str-results').innerHTML = data.items.map(function (it) {
          return '<div class="str-row">' +
            '<div class="str-code"><code>' + esc(it.code) + '</code></div>' +
            '<div class="str-out"><span class="bool ' + it.result + '">' + it.result + '</span><span class="str-explain">' + esc(it.explain) + '</span></div>' +
            '</div>';
        }).join('');
      }).catch(function (e) { status.textContent = '执行失败：' + e.message; });
    });
  };

  /* ============ 2. ArrayList ============ */
  D.arraylist = function (root) {
    root.innerHTML =
      '<p class="demo-desc">模拟 JDK 8 的 ArrayList：空列表首次 add 扩容到 10，之后每次 ×1.5。调整插入数量，逐步看容量什么时候变。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">插入元素个数 <input type="number" id="al-adds" min="1" max="64" value="25"></label>' +
        '<button class="btn primary" id="al-run" type="button">逐步插入</button>' +
        '<button class="btn" id="al-fast" type="button">直接看结果</button>' +
        '<span class="hint" id="al-status"></span>' +
      '</div>' +
      '<div class="al-view">' +
        '<div class="al-caption"><span>数组容量 <b id="al-cap">0</b></span><span>已用位置 <b id="al-size">0</b></span></div>' +
        '<div class="al-grid" id="al-grid"></div>' +
        '<div class="al-log" id="al-log"></div>' +
      '</div>';

    var token = 0;
    var grid = q(root, '#al-grid'), log = q(root, '#al-log');
    window.__cleanup = function () { token++; };

    function draw(cap, size) {
      var html = '';
      for (var i = 0; i < cap; i++) html += '<div class="al-cell' + (i < size ? ' filled' : '') + '"></div>';
      grid.innerHTML = html;
      q(root, '#al-cap').textContent = cap;
      q(root, '#al-size').textContent = size;
    }
    function addLog(text, cls) {
      var d = document.createElement('div');
      d.className = 'al-log-line ' + (cls || '');
      d.textContent = text;
      log.appendChild(d);
      log.scrollTop = log.scrollHeight;
    }

    function run(fast) {
      var adds = Math.max(1, Math.min(64, parseInt(q(root, '#al-adds').value, 10) || 25));
      var my = ++token;
      log.innerHTML = '';
      draw(0, 0);
      var status = q(root, '#al-status');
      status.textContent = '运行中…';
      post('/api/demos/arraylist/run', { adds: adds }).then(function (data) {
        if (my !== token) return;
        var growAt = {};
        data.events.forEach(function (ev) { growAt[ev.atSize] = ev; });
        var cap = 0, s = 1;
        function step() {
          if (my !== token) return;
          if (s > adds) {
            status.textContent = '插入 ' + adds + ' 个元素，最终 capacity = ' + data.finalCapacity + '，共扩容 ' + data.growCount + ' 次';
            return;
          }
          if (growAt[s]) {
            var ev = growAt[s];
            addLog('第 ' + s + ' 个元素插入前：capacity ' + ev.from + ' → ' + ev.to + '，复制旧元素 ' + ev.from + ' 个', 'grow');
            cap = ev.to;
          }
          draw(cap, s);
          s++;
          if (fast) step(); else setTimeout(step, 70);
        }
        step();
      }).catch(function (e) { status.textContent = '请求失败：' + e.message; });
    }
    q(root, '#al-run').addEventListener('click', function () { run(false); });
    q(root, '#al-fast').addEventListener('click', function () { run(true); });
  };

  /* ============ 3. HashMap ============ */
  D.hashmap = function (root) {
    root.innerHTML =
      '<p class="demo-desc">这里运行的是本项目手写的 MiniHashMap（数组 + 链表，负载因子 0.75）。每一步都展示 hashCode、扰动后的 hash、桶下标，以及是否触发扩容。可点「上一步 / 下一步」逐帧看。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">初始容量 <select id="hm-cap"><option value="4" selected>4</option><option value="8">8</option></select></label>' +
        '<label class="field">key <input id="hm-key" type="text" placeholder="例如 apple" maxlength="16"></label>' +
        '<label class="field">value <input id="hm-val" type="text" placeholder="1" maxlength="16"></label>' +
        '<button class="btn primary" id="hm-put" type="button">put 插入</button>' +
        '<button class="btn" id="hm-preset" type="button">演示：冲突 + 扩容</button>' +
        '<button class="btn" id="hm-reset" type="button">清空重来</button>' +
      '</div>' +
      '<div class="hm-stage">' +
        '<div class="hm-controls">' +
          '<button class="btn icon" id="hm-prev" type="button">◀ 上一步</button>' +
          '<button class="btn icon" id="hm-next" type="button">下一步 ▶</button>' +
          '<button class="btn" id="hm-play" type="button">自动播放</button>' +
          '<span class="hm-progress" id="hm-progress">0 / 0</span>' +
        '</div>' +
        '<div class="hm-info" id="hm-info">正在初始化…</div>' +
        '<div class="hm-buckets" id="hm-buckets"></div>' +
      '</div>';

    var PRESET = [['apple', '1'], ['banana', '2'], ['Aa', '3'], ['BB', '4'], ['cat', '5'], ['dog', '6']];
    var ops = [], steps = [], idx = -1, playTimer = null, token = 0;

    window.__cleanup = function () {
      if (playTimer) { clearInterval(playTimer); playTimer = null; }
      token++;
    };

    function stopPlay() {
      if (playTimer) { clearInterval(playTimer); playTimer = null; }
      q(root, '#hm-play').textContent = '自动播放';
    }

    function recompute() {
      var my = ++token;
      stopPlay();
      if (!ops.length) {
        steps = []; idx = -1;
        render();
        q(root, '#hm-info').textContent = '空表：还没有任何节点，点击「put 插入」或「演示：冲突 + 扩容」开始';
        return;
      }
      var cap = parseInt(q(root, '#hm-cap').value, 10);
      post('/api/demos/hashmap/put', { initialCapacity: cap, ops: ops.map(function (o) { return { key: o[0], value: o[1] }; }) })
        .then(function (data) {
          if (my !== token) return;
          steps = data.steps || [];
          idx = steps.length - 1;
          render();
        }).catch(function (e) { q(root, '#hm-info').textContent = '请求失败：' + e.message; });
    }

    function render() {
      var buckets = q(root, '#hm-buckets');
      var progress = q(root, '#hm-progress');
      var info = q(root, '#hm-info');
      if (!steps.length || idx < 0) {
        buckets.innerHTML = '';
        progress.textContent = '0 / 0';
        return;
      }
      var st = steps[idx];
      progress.textContent = (idx + 1) + ' / ' + steps.length;
      var badge = { INSERT: '新增节点', UPDATE: '覆盖 value', RESIZE: '触发扩容' }[st.action] || st.action;
      var formula = 'hashCode = ' + st.hashRaw + ' → h ^ (h >>> 16) = ' + st.hash;
      if (st.action !== 'RESIZE') formula += ' → 下标 (' + st.capacity + ' - 1) & hash = ' + st.index;
      info.innerHTML = '<span class="hm-badge hm-' + st.action.toLowerCase() + '">' + esc(badge) + '</span> <code>' + esc(formula) + '</code>' +
        '<div class="hm-msg">' + esc(st.message) + '</div>';
      buckets.innerHTML = st.table.map(function (chain, bi) {
        var active = (bi === st.index && st.action !== 'RESIZE');
        var nodes = '';
        if (!chain.length) {
          nodes = '<span class="hm-none">null</span>';
        } else {
          nodes = chain.map(function (node, ci) {
            var isNew = st.action === 'INSERT' && bi === st.index && ci === chain.length - 1;
            return '<span class="hm-node' + (isNew ? ' new' : '') + '"><b>' + esc(node[0]) + '</b><i>=</i><em>' + esc(node[1]) + '</em></span>' +
              (ci < chain.length - 1 ? '<span class="hm-arrow">→</span>' : '');
          }).join('');
        }
        return '<div class="hm-bucket' + (active ? ' active' : '') + '"><span class="hm-idx">' + bi + '</span><div class="hm-chain">' + nodes + '</div></div>';
      }).join('');
    }

    function go(delta) {
      if (!steps.length) return;
      stopPlay();
      idx = Math.max(0, Math.min(steps.length - 1, idx + delta));
      render();
    }

    q(root, '#hm-prev').addEventListener('click', function () { go(-1); });
    q(root, '#hm-next').addEventListener('click', function () { go(1); });
    q(root, '#hm-play').addEventListener('click', function () {
      if (playTimer) { stopPlay(); return; }
      if (!steps.length) return;
      idx = 0; render();
      q(root, '#hm-play').textContent = '暂停';
      playTimer = setInterval(function () {
        if (idx >= steps.length - 1) { stopPlay(); return; }
        idx++; render();
      }, 900);
    });
    q(root, '#hm-put').addEventListener('click', function () {
      var key = (q(root, '#hm-key').value || '').trim();
      if (!key) { q(root, '#hm-info').textContent = '请先输入 key'; return; }
      if (ops.length >= 24) { q(root, '#hm-info').textContent = '演示最多 24 个键，点「清空重来」重新开始'; return; }
      var value = (q(root, '#hm-val').value || '').trim() || '1';
      ops.push([key, value]);
      q(root, '#hm-key').value = '';
      q(root, '#hm-val').value = '';
      recompute();
    });
    q(root, '#hm-preset').addEventListener('click', function () {
      q(root, '#hm-cap').value = '4';
      ops = PRESET.map(function (x) { return x.slice(); });
      recompute();
    });
    q(root, '#hm-reset').addEventListener('click', function () { ops = []; recompute(); });
    q(root, '#hm-cap').addEventListener('change', function () { if (ops.length) recompute(); });

    ops = PRESET.map(function (x) { return x.slice(); });
    recompute();
  };

  /* ============ 4. Concurrency counter ============ */
  D.counter = function (root) {
    root.innerHTML =
      '<p class="demo-desc">真实创建多线程并发自增同一个计数器，对比无锁、synchronized、AtomicInteger（CAS）三种写法，看最终结果有没有少。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">线程数 <select id="cc-threads"><option>4</option><option selected>8</option><option>16</option></select></label>' +
        '<label class="field">每线程自增 <select id="cc-inc"><option value="10000">10000</option><option value="50000" selected>50000</option><option value="100000">100000</option></select></label>' +
        '<button class="btn primary" id="cc-run" type="button">运行三种写法</button>' +
        '<span class="hint" id="cc-status"></span>' +
      '</div>' +
      '<div class="cc-grid" id="cc-results"></div>';

    q(root, '#cc-run').addEventListener('click', function () {
      var btn = q(root, '#cc-run');
      var status = q(root, '#cc-status');
      btn.disabled = true;
      status.textContent = '多线程运行中…';
      post('/api/demos/concurrency/counter', {
        threads: parseInt(q(root, '#cc-threads').value, 10),
        increments: parseInt(q(root, '#cc-inc').value, 10)
      }).then(function (data) {
        btn.disabled = false;
        status.textContent = '期望值 ' + data.expected + '（' + data.threads + ' 线程 × ' + data.increments + ' 次）';
        q(root, '#cc-results').innerHTML = data.modes.map(function (m) {
          return '<div class="cc-card">' +
            '<div class="cc-mode">' + esc(m.name) + '</div>' +
            '<div class="cc-nums">' +
              '<div><span>实际结果</span><b class="' + (m.lost > 0 ? 'bad' : 'good') + '">' + m.actual + '</b></div>' +
              '<div><span>丢失更新</span><b class="' + (m.lost > 0 ? 'bad' : 'good') + '">' + m.lost + '</b></div>' +
              '<div><span>耗时</span><b>' + m.costMs + ' ms</b></div>' +
              '<div><span>正确？</span><b class="' + (m.lost > 0 ? 'bad' : 'good') + '">' + (m.lost > 0 ? '否' : '是') + '</b></div>' +
            '</div>' +
            '<div class="cc-note">' + esc(m.note) + '</div>' +
          '</div>';
        }).join('');
      }).catch(function (e) {
        btn.disabled = false;
        status.textContent = '运行失败：' + e.message;
      });
    });
  };

  /* ============ 5. Thread pool ============ */
  D.pool = function (root) {
    root.innerHTML =
      '<p class="demo-desc">真实等待几秒：用本项目手写的 MiniThreadPool 提交任务，观察任务依次进入核心线程、队列、临时线程，以及什么时候被拒绝。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">核心线程 <input id="pl-core" type="number" min="1" max="4" value="2"></label>' +
        '<label class="field">最大线程 <input id="pl-max" type="number" min="1" max="8" value="4"></label>' +
        '<label class="field">队列容量 <input id="pl-queue" type="number" min="0" max="6" value="2"></label>' +
        '<label class="field">任务数量 <input id="pl-tasks" type="number" min="1" max="12" value="9"></label>' +
        '<label class="field">任务耗时(ms) <input id="pl-dur" type="number" min="300" max="3000" step="100" value="1500"></label>' +
        '<button class="btn primary" id="pl-run" type="button">提交任务</button>' +
        '<span class="hint" id="pl-status"></span>' +
      '</div>' +
      '<div class="pool-stats" id="pl-stats"></div>' +
      '<div class="pool-board">' +
        '<div class="pool-col"><div class="pool-col-title"><span>核心线程</span><span class="muted" id="pl-core-count"></span></div><div class="pool-slots" id="pl-core-slots"></div></div>' +
        '<div class="pool-col"><div class="pool-col-title"><span>任务队列</span><span class="muted" id="pl-queue-count"></span></div><div class="pool-queue" id="pl-queue-slots"></div></div>' +
        '<div class="pool-col"><div class="pool-col-title"><span>临时线程</span><span class="muted" id="pl-extra-count"></span></div><div class="pool-slots" id="pl-extra-slots"></div></div>' +
      '</div>' +
      '<div class="pool-log" id="pl-log"></div>';

    var timer = null, token = 0;
    function stop() {
      if (timer) { clearInterval(timer); timer = null; }
      token++;
    }
    window.__cleanup = stop;

    var LABELS = {
      CREATE_CORE_WORKER: '创建核心线程', CREATE_EXTRA_WORKER: '创建临时线程',
      ENQUEUE: '任务入队', DEQUEUE: '线程取走任务', TASK_START: '开始执行', TASK_END: '执行完成',
      REJECT: '拒绝任务（触发拒绝策略）', WORKER_EXIT: '临时线程空闲回收'
    };

    function buildState(events) {
      var workers = {}, queue = [], rejected = 0, completed = 0;
      events.forEach(function (ev) {
        if (ev.type === 'CREATE_CORE_WORKER' || ev.type === 'CREATE_EXTRA_WORKER') {
          workers[ev.worker] = { kind: ev.type === 'CREATE_CORE_WORKER' ? 'core' : 'extra', task: null, exited: false };
        } else if (ev.type === 'ENQUEUE') {
          queue.push(ev.task);
        } else if (ev.type === 'DEQUEUE') {
          var i = queue.indexOf(ev.task);
          if (i >= 0) queue.splice(i, 1);
        } else if (ev.type === 'TASK_START') {
          if (workers[ev.worker]) workers[ev.worker].task = ev.task;
        } else if (ev.type === 'TASK_END') {
          if (workers[ev.worker]) workers[ev.worker].task = null;
          completed++;
        } else if (ev.type === 'WORKER_EXIT') {
          if (workers[ev.worker]) { workers[ev.worker].exited = true; workers[ev.worker].task = null; }
        } else if (ev.type === 'REJECT') {
          rejected++;
        }
      });
      return { workers: workers, queue: queue, rejected: rejected, completed: completed };
    }

    function taskChip(id) { return '<span class="task-chip">T' + id + '</span>'; }

    function render(data) {
      var st = buildState(data.events || []);
      var coreHtml = [], extraHtml = [];
      Object.keys(st.workers).map(Number).sort(function (a, b) { return a - b; }).forEach(function (id) {
        var w = st.workers[id];
        var html = '<div class="pool-slot' + (w.exited ? ' exited' : '') + (w.task ? ' busy' : '') + '">' +
          '<span class="slot-id">W' + id + '</span>' +
          (w.exited ? '<span class="slot-state">已回收</span>' : (w.task ? taskChip(w.task) : '<span class="slot-state">空闲</span>')) +
          '</div>';
        (w.kind === 'core' ? coreHtml : extraHtml).push(html);
      });
      q(root, '#pl-core-slots').innerHTML = coreHtml.join('') || '<div class="pool-empty">未创建</div>';
      q(root, '#pl-extra-slots').innerHTML = extraHtml.join('') || '<div class="pool-empty">未创建（队列满且未达最大线程时才会创建）</div>';

      var cap = Math.max(0, data.config.queueCapacity);
      var qHtml = '';
      for (var i = 0; i < cap; i++) {
        qHtml += st.queue[i] ? '<div class="queue-slot filled">' + taskChip(st.queue[i]) + '</div>' : '<div class="queue-slot">空</div>';
      }
      q(root, '#pl-queue-slots').innerHTML = cap === 0
        ? '<div class="pool-empty">队列容量为 0：不排队，直接创建临时线程或拒绝</div>'
        : qHtml;
      q(root, '#pl-core-count').textContent = '配置 ' + data.config.corePoolSize + ' 个';
      q(root, '#pl-extra-count').textContent = '上限 ' + (data.config.maxPoolSize - data.config.corePoolSize) + ' 个';
      q(root, '#pl-queue-count').textContent = st.queue.length + ' / ' + cap;

      var busy = Object.keys(st.workers).filter(function (k) { return st.workers[k].task; }).length;
      var tiles = [
        ['已提交', data.config.taskCount, ''],
        ['待执行（排队）', st.queue.length, ''],
        ['执行中', busy, ''],
        ['已完成', st.completed, ''],
        ['被拒绝', st.rejected, st.rejected > 0 ? 'warn' : '']
      ];
      q(root, '#pl-stats').innerHTML = tiles.map(function (t) {
        return '<div class="stat-tile ' + t[2] + '"><b>' + t[1] + '</b><span>' + t[0] + '</span></div>';
      }).join('');

      var log = q(root, '#pl-log');
      log.innerHTML = (data.events || []).map(function (ev) {
        return '<div class="log-line' + (ev.type === 'REJECT' ? ' log-reject' : '') + '">' +
          '<span class="log-t">+' + ev.t + 'ms</span>' +
          (ev.worker > 0 ? '<span class="log-w">W' + ev.worker + '</span>' : '') +
          (ev.task > 0 ? '<span class="log-task">T' + ev.task + '</span>' : '') +
          '<span>' + (LABELS[ev.type] || ev.type) + '</span></div>';
      }).join('');
      log.scrollTop = log.scrollHeight;
    }

    q(root, '#pl-run').addEventListener('click', function () {
      stop();
      var cfg = {
        core: parseInt(q(root, '#pl-core').value, 10) || 2,
        max: parseInt(q(root, '#pl-max').value, 10) || 4,
        queue: parseInt(q(root, '#pl-queue').value, 10),
        tasks: parseInt(q(root, '#pl-tasks').value, 10) || 6,
        durationMs: parseInt(q(root, '#pl-dur').value, 10) || 1500
      };
      if (isNaN(cfg.queue)) cfg.queue = 0;
      if (cfg.max < cfg.core) { q(root, '#pl-status').textContent = '最大线程数不能小于核心线程数'; return; }
      var status = q(root, '#pl-status');
      status.textContent = '提交中…';
      q(root, '#pl-log').innerHTML = '';
      var my = ++token;
      post('/api/demos/pool/run', cfg).then(function (job) {
        if (my !== token) return;
        function poll() {
          if (my !== token || !root.isConnected) return;
          fetch('/api/demos/pool/' + job.jobId).then(function (r) { return r.json(); }).then(function (data) {
            if (my !== token || !data || !data.config) return;
            render(data);
            if (data.status === 'DONE') {
              status.textContent = '全部任务处理完毕，总耗时 ' + data.elapsedMs + ' ms';
              if (timer) { clearInterval(timer); timer = null; }
            } else {
              status.textContent = '运行中… 已用 ' + data.elapsedMs + ' ms';
            }
          }).catch(function () { /* ignore single poll error */ });
        }
        poll();
        timer = setInterval(poll, 120);
      }).catch(function (e) { status.textContent = '提交失败：' + e.message; });
    });
  };

  /* ============ 6. JVM runtime ============ */
  D.jvm = function (root) {
    root.innerHTML =
      '<p class="demo-desc">下面的数字来自当前运行的 JVM 的 MXBean，是实时数据而不是示意图：堆已用、各内存池占用、线程数、GC 次数都会随操作变化。</p>' +
      '<div class="demo-actions wrap">' +
        '<button class="btn primary" id="jv-alloc" type="button">分配 16MB（保留引用）</button>' +
        '<button class="btn" id="jv-free" type="button">释放全部引用</button>' +
        '<button class="btn" id="jv-gc" type="button">执行 System.gc()</button>' +
        '<button class="btn" id="jv-so" type="button">触发 StackOverflowError</button>' +
        '<span class="hint" id="jv-note"></span>' +
      '</div>' +
      '<div class="jvm-tiles" id="jv-tiles"></div>' +
      '<div class="jvm-pools" id="jv-pools"></div>';

    var timer = null, alive = true;
    window.__cleanup = function () { alive = false; if (timer) { clearInterval(timer); timer = null; } };

    function draw(d) {
      q(root, '#jv-tiles').innerHTML = [
        ['堆已用', d.heapUsedMb + ' MB'],
        ['堆最大', d.heapMaxMb >= 0 ? d.heapMaxMb + ' MB' : '无上限'],
        ['非堆已用（含元空间）', d.nonHeapUsedMb + ' MB'],
        ['活跃线程', d.threadCount + ' 个']
      ].map(function (t) {
        return '<div class="stat-tile"><b>' + t[1] + '</b><span>' + t[0] + '</span></div>';
      }).join('');

      var maxUsed = 1;
      (d.pools || []).forEach(function (p) { if (p.usedMb > maxUsed) maxUsed = p.usedMb; });
      q(root, '#jv-pools').innerHTML = (d.pools || []).map(function (p) {
        var pct = Math.min(100, Math.round(p.usedMb / maxUsed * 100));
        var cap = p.maxMb != null ? p.maxMb + ' MB' : (p.committedMb + ' MB');
        return '<div class="jvm-pool' + (p.type === 'HEAP' ? '' : ' nonheap') + '">' +
          '<div class="jvm-pool-head"><span>' + esc(p.name) + '</span><span class="muted">' + p.usedMb + ' / ' + cap + '</span></div>' +
          '<div class="bar"><div class="bar-fill" style="width:' + pct + '%"></div></div>' +
          '</div>';
      }).join('') +
      '<div class="jvm-gc">GC 统计：' + (d.gcs || []).map(function (g) {
        return esc(g.name) + ' 次数 ' + g.count + ' / 耗时 ' + g.timeMs + ' ms';
      }).join(' · ') + (d.holdCount ? ' ｜ 已保留 ' + d.holdCount + ' 组 byte 数组' : '') + '</div>';
    }

    function refresh() {
      if (!alive) return;
      fetch('/api/demos/jvm/runtime').then(function (r) { return r.json(); }).then(function (d) {
        if (alive) draw(d);
      }).catch(function () { /* ignore */ });
    }

    q(root, '#jv-alloc').addEventListener('click', function () {
      q(root, '#jv-note').textContent = '分配中…';
      post('/api/demos/jvm/allocate', { mb: 16 }).then(function (d) {
        draw(d);
        q(root, '#jv-note').textContent = '已分配并保留 16MB，观察堆已用上升';
      }).catch(function (e) { q(root, '#jv-note').textContent = '分配失败：' + e.message; });
    });
    q(root, '#jv-free').addEventListener('click', function () {
      post('/api/demos/jvm/free', {}).then(function (d) {
        draw(d);
        q(root, '#jv-note').textContent = '已释放引用，再点「执行 System.gc()」观察回收';
      });
    });
    q(root, '#jv-gc').addEventListener('click', function () {
      q(root, '#jv-note').textContent = 'GC 执行中…';
      post('/api/demos/jvm/gc', {}).then(function (d) {
        draw(d);
        q(root, '#jv-note').textContent = '已调用 System.gc()（只是建议，JVM 不保证立刻回收）';
      });
    });
    q(root, '#jv-so').addEventListener('click', function () {
      q(root, '#jv-note').textContent = '递归调用中…';
      post('/api/demos/jvm/stackoverflow', {}).then(function (r) {
        q(root, '#jv-note').textContent = '递归到第 ' + r.depth + ' 层时抛出 StackOverflowError（栈帧耗尽）';
      });
    });

    refresh();
    timer = setInterval(refresh, 1500);
  };

  /* ============ 7. MySQL index ============ */
  D.index = function (root) {
    root.innerHTML =
      '<p class="demo-desc">表 users 共 240 行，联合索引 idx_name_age_city(name, age, city)。勾选 WHERE 条件、切换查询列，看优化器怎么选、扫描多少行、要不要回表。</p>' +
      '<div class="ix-form">' +
        '<div>' +
          '<div class="ix-label">WHERE 条件</div>' +
          '<label class="ix-cond"><input type="checkbox" id="ix-name-on" checked> name = <input type="text" id="ix-name" value="张伟"></label>' +
          '<label class="ix-cond"><input type="checkbox" id="ix-age-on"> age = <input type="text" id="ix-age" value="25"></label>' +
          '<label class="ix-cond"><input type="checkbox" id="ix-city-on"> city = <input type="text" id="ix-city" value="深圳"></label>' +
        '</div>' +
        '<div>' +
          '<div class="ix-label">SELECT 列表</div>' +
          '<label class="ix-radio"><input type="radio" name="ix-sel" value="cover" checked> id, name, age, city（都在索引里）</label>' +
          '<label class="ix-radio"><input type="radio" name="ix-sel" value="phone"> id, name, age, city, phone（需要回表）</label>' +
        '</div>' +
        '<div class="demo-actions">' +
          '<button class="btn primary" id="ix-run" type="button">执行查询</button>' +
          '<button class="btn" id="ix-p1" type="button">预设：覆盖索引</button>' +
          '<button class="btn" id="ix-p2" type="button">预设：回表查询</button>' +
          '<button class="btn" id="ix-p3" type="button">预设：跳过 name</button>' +
        '</div>' +
      '</div>' +
      '<div id="ix-result"></div>';

    function setRadio(val) {
      root.querySelectorAll('input[name="ix-sel"]').forEach(function (r) { r.checked = (r.value === val); });
    }
    function run() {
      var body = {
        name: q(root, '#ix-name-on').checked ? q(root, '#ix-name').value : null,
        age: q(root, '#ix-age-on').checked ? q(root, '#ix-age').value : null,
        city: q(root, '#ix-city-on').checked ? q(root, '#ix-city').value : null,
        selectPhone: root.querySelector('input[name="ix-sel"]:checked').value === 'phone'
      };
      post('/api/demos/index/query', body).then(function (r) {
        var tiles = [
          ['使用索引', r.indexUsed ? '是' : '否（全表扫描）', r.indexUsed ? 'good' : 'bad'],
          ['命中的最左前缀', r.prefix.length ? r.prefix.join(' → ') : '—', ''],
          ['扫描行数', r.rowsExamined + ' / ' + r.rowsTotal, ''],
          ['匹配行数', r.matched, ''],
          ['回表次数', r.backToTable, r.backToTable > 0 ? 'warn' : 'good'],
          ['覆盖索引', r.covering ? '是' : '否', r.covering ? 'good' : '']
        ];
        var html = '<div class="ix-tiles">' + tiles.map(function (t) {
          return '<div class="stat-tile ' + t[2] + '"><b>' + esc(t[1]) + '</b><span>' + t[0] + '</span></div>';
        }).join('') + '</div>' +
          '<ol class="ix-steps">' + r.steps.map(function (s) { return '<li>' + esc(s) + '</li>'; }).join('') + '</ol>';
        if (r.sample && r.sample.length) {
          html += '<table class="ix-table"><thead><tr><th>id</th><th>name</th><th>age</th><th>city</th><th>phone</th></tr></thead><tbody>' +
            r.sample.map(function (row) {
              return '<tr><td>' + row.id + '</td><td>' + esc(row.name) + '</td><td>' + row.age + '</td><td>' + esc(row.city) + '</td><td>' + esc(row.phone) + '</td></tr>';
            }).join('') + '</tbody></table>';
        }
        q(root, '#ix-result').innerHTML = html;
      }).catch(function (e) { q(root, '#ix-result').innerHTML = '<p class="hint">查询失败：' + esc(e.message) + '</p>'; });
    }

    q(root, '#ix-run').addEventListener('click', run);
    q(root, '#ix-p1').addEventListener('click', function () {
      q(root, '#ix-name-on').checked = true; q(root, '#ix-age-on').checked = false; q(root, '#ix-city-on').checked = false;
      q(root, '#ix-name').value = '张伟'; setRadio('cover'); run();
    });
    q(root, '#ix-p2').addEventListener('click', function () {
      q(root, '#ix-name-on').checked = true; q(root, '#ix-age-on').checked = false; q(root, '#ix-city-on').checked = false;
      q(root, '#ix-name').value = '李伟'; setRadio('phone'); run();
    });
    q(root, '#ix-p3').addEventListener('click', function () {
      q(root, '#ix-name-on').checked = false; q(root, '#ix-age-on').checked = true; q(root, '#ix-city-on').checked = true;
      q(root, '#ix-age').value = '25'; q(root, '#ix-city').value = '深圳'; setRadio('cover'); run();
    });
    run();
  };

  /* ============ 8. IoC / AOP ============ */
  D.ioc = function (root) {
    root.innerHTML =
      '<p class="demo-desc">这是本项目手写的 mini-Spring 容器：注解标记组件、反射实例化、字段注入、JDK 动态代理实现 AOP、三级缓存解决循环依赖。勾选开关启动容器，看它每一步做了什么。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="check"><input type="checkbox" id="io-circ" checked> 开启三级缓存（允许循环依赖）</label>' +
        '<label class="check"><input type="checkbox" id="io-aop" checked> 开启 AOP 日志代理</label>' +
        '<button class="btn primary" id="io-run" type="button">启动容器</button>' +
        '<span class="hint" id="io-status"></span>' +
      '</div>' +
      '<div id="io-banner"></div>' +
      '<div class="ioc-layout">' +
        '<div class="ioc-steps" id="io-steps"></div>' +
        '<div class="ioc-side">' +
          '<div class="ioc-panel"><div class="ioc-panel-title">容器中的单例（一级缓存）</div><div id="io-beans"></div></div>' +
          '<div class="ioc-panel"><div class="ioc-panel-title">代理调用结果</div><div id="io-call"></div></div>' +
        '</div>' +
      '</div>';

    var token = 0, animTimer = null;
    window.__cleanup = function () { token++; if (animTimer) { clearInterval(animTimer); animTimer = null; } };
    var TYPE_LABEL = {
      REGISTER: '注册', INSTANTIATE: '实例化', EXPOSE_EARLY: '提前暴露', EARLY_REF: '早期引用',
      INJECT: '依赖注入', PROXY: 'AOP 代理', INIT: '放入单例池', ERROR: '异常'
    };

    q(root, '#io-run').addEventListener('click', function () {
      token++;
      if (animTimer) { clearInterval(animTimer); animTimer = null; }
      var my = token;
      q(root, '#io-banner').innerHTML = '';
      q(root, '#io-steps').innerHTML = '';
      q(root, '#io-beans').innerHTML = '';
      q(root, '#io-call').innerHTML = '';
      var status = q(root, '#io-status');
      status.textContent = '启动中…';
      post('/api/demos/ioc/run', { circular: q(root, '#io-circ').checked, aop: q(root, '#io-aop').checked })
        .then(function (res) {
          if (my !== token) return;
          status.textContent = '';
          var steps = res.steps || [];
          q(root, '#io-banner').innerHTML = res.success
            ? '<div class="banner ok">容器启动成功：' + (res.beans || []).length + ' 个单例 Bean 已就绪</div>'
            : '<div class="banner err">启动失败：' + esc(res.error || '未知错误') + '</div>';
          q(root, '#io-beans').innerHTML = (res.beans || []).map(function (b) {
            return '<div class="io-bean"><span class="io-bean-name">' + esc(b.name) + '</span>' +
              '<span class="io-bean-meta">' + esc(b.className) + (b.proxied ? ' · 已代理' : '') + '</span></div>';
          }).join('') || '<span class="muted">尚无完成的单例</span>';
          if (res.call) {
            q(root, '#io-call').innerHTML =
              '<div class="io-call-target"><code>' + esc(res.call.target) + '</code></div>' +
              '<div class="io-call-result">返回：' + esc(res.call.result) + '</div>' +
              '<div class="io-logs">' + (res.call.logs || []).map(function (l) { return '<div class="io-log">' + esc(l) + '</div>'; }).join('') + '</div>';
          } else {
            q(root, '#io-call').innerHTML = '<span class="muted">未执行调用（容器启动失败，或未代理）</span>';
          }
          var i = 0;
          function show() {
            if (my !== token) return;
            if (i >= steps.length) {
              if (animTimer) { clearInterval(animTimer); animTimer = null; }
              return;
            }
            var s = steps[i++];
            var d = document.createElement('div');
            d.className = 'ioc-step step-' + String(s.type || '').toLowerCase();
            d.innerHTML = '<span class="step-seq">' + s.seq + '</span><span class="step-type">' + esc(TYPE_LABEL[s.type] || s.type) + '</span>' +
              '<span class="step-bean">' + esc(s.bean) + '</span>' +
              '<div class="step-msg">' + esc(s.message) + '</div>';
            q(root, '#io-steps').appendChild(d);
            q(root, '#io-steps').scrollTop = q(root, '#io-steps').scrollHeight;
          }
          show();
          if (steps.length > 1) animTimer = setInterval(show, 420);
        }).catch(function (e) { status.textContent = '请求失败：' + e.message; });
    });
  };

  /* ============ 9. Rate limiter ============ */
  D.ratelimit = function (root) {
    root.innerHTML =
      '<p class="demo-desc">用后端真实实现的三种限流算法模拟请求流：选好算法和参数，看哪些请求被放行、哪些被拒绝，以及算法内部状态怎么变化。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">算法 <select id="rl-algo"><option value="token">令牌桶</option><option value="sliding">滑动窗口（日志）</option><option value="fixed">固定窗口</option></select></label>' +
        '<label class="field">速率/上限（每秒） <input id="rl-rate" type="number" min="1" max="50" value="10"></label>' +
        '<label class="field">桶容量 <input id="rl-cap" type="number" min="1" max="20" value="5"></label>' +
        '<label class="field">模拟时长(ms) <input id="rl-dur" type="number" min="500" max="5000" step="500" value="2000"></label>' +
        '<label class="field">请求间隔(ms) <input id="rl-int" type="number" min="20" max="200" step="10" value="50"></label>' +
        '<button class="btn primary" id="rl-run" type="button">开始模拟</button>' +
        '<span class="hint" id="rl-status"></span>' +
      '</div>' +
      '<div class="rl-stats" id="rl-stats"></div>' +
      '<div class="rl-chart-wrap"><canvas id="rl-canvas" height="220"></canvas></div>' +
      '<div class="rl-legend"><span><i class="dot ok"></i>放行</span><span><i class="dot no"></i>拒绝</span><span><i class="line"></i>算法内部状态（令牌数 / 窗口内计数）</span></div>';

    var last = null;
    var ALGO_NOTE = {
      token: '令牌桶：按速率匀速发令牌，桶容量决定可承受的突发量',
      sliding: '滑动窗口（日志）：只统计最近 1 秒内放行的请求数，没有边界突刺',
      fixed: '固定窗口：每 1 秒清零计数，窗口切换瞬间可能出现临界突刺'
    };

    function draw() {
      if (!last) return;
      var canvas = q(root, '#rl-canvas');
      var wrap = canvas.parentElement;
      var W = Math.max(320, wrap.clientWidth - 20), H = 220;
      var dpr = window.devicePixelRatio || 1;
      canvas.width = W * dpr; canvas.height = H * dpr;
      canvas.style.width = W + 'px'; canvas.style.height = H + 'px';
      var ctx = canvas.getContext('2d');
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, W, H);

      var data = last, series = data.series, cfg = data.config;
      var padL = 36, padR = 14, padT = 14, padB = 26;
      var plotW = W - padL - padR, plotH = H - padT - padB;
      var maxState = Math.max(1, data.maxState || 1);
      var colorText = cssVar('--muted-foreground');
      var colorLine = cssVar('--viz-series-7');
      var colorGrid = cssVar('--border');
      var colorOk = cssVar('--viz-series-1');
      var colorNo = cssVar('--viz-series-8');

      ctx.font = '11px sans-serif';
      ctx.fillStyle = colorText;
      ctx.textAlign = 'right';
      ctx.textBaseline = 'middle';
      // 横向网格 + Y 轴刻度
      for (var g = 0; g <= 2; g++) {
        var val = maxState * (2 - g) / 2;
        var gy = padT + plotH * g / 2;
        ctx.strokeStyle = colorGrid;
        ctx.lineWidth = 1;
        ctx.beginPath(); ctx.moveTo(padL, gy); ctx.lineTo(W - padR, gy); ctx.stroke();
        ctx.fillText(String(Math.round(val * 10) / 10), padL - 6, gy);
      }
      // X 轴刻度
      ctx.textAlign = 'center';
      ctx.textBaseline = 'top';
      for (var t = 0; t <= cfg.durationMs; t += Math.max(500, Math.round(cfg.durationMs / 4 / 500) * 500)) {
        var gx = padL + (t / cfg.durationMs) * plotW;
        ctx.fillStyle = colorText;
        ctx.fillText(t + 'ms', gx, padT + plotH + 8);
      }
      // 状态折线
      ctx.beginPath();
      ctx.strokeStyle = colorLine;
      ctx.lineWidth = 2;
      series.forEach(function (p, i) {
        var x = padL + (p.t / cfg.durationMs) * plotW;
        var y = padT + plotH - (p.state / maxState) * plotH;
        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      });
      ctx.stroke();
      // 请求点
      series.forEach(function (p) {
        var x = padL + (p.t / cfg.durationMs) * plotW;
        var y = padT + plotH - (p.state / maxState) * plotH;
        ctx.beginPath();
        ctx.fillStyle = p.allowed ? colorOk : colorNo;
        ctx.arc(x, y, p.allowed ? 3.2 : 3.6, 0, Math.PI * 2);
        ctx.fill();
        if (!p.allowed) {
          ctx.strokeStyle = 'rgba(0,0,0,.35)';
          ctx.lineWidth = 1;
          ctx.beginPath(); ctx.moveTo(x - 2.4, y - 2.4); ctx.lineTo(x + 2.4, y + 2.4); ctx.moveTo(x + 2.4, y - 2.4); ctx.lineTo(x - 2.4, y + 2.4); ctx.stroke();
        }
      });
    }

    function run() {
      var body = {
        algorithm: q(root, '#rl-algo').value,
        rate: parseInt(q(root, '#rl-rate').value, 10) || 10,
        capacity: parseInt(q(root, '#rl-cap').value, 10) || 5,
        durationMs: parseInt(q(root, '#rl-dur').value, 10) || 2000,
        intervalMs: parseInt(q(root, '#rl-int').value, 10) || 50
      };
      q(root, '#rl-status').textContent = '模拟中…';
      post('/api/demos/ratelimit/simulate', body).then(function (data) {
        last = data;
        var s = data.summary;
        q(root, '#rl-status').textContent = ALGO_NOTE[data.algorithm];
        q(root, '#rl-stats').innerHTML = [
          ['请求总数', s.total, ''],
          ['放行', s.allowed, 'good'],
          ['拒绝', s.denied, s.denied > 0 ? 'warn' : ''],
          ['放行率', Math.round(s.allowed / s.total * 100) + '%', '']
        ].map(function (t) {
          return '<div class="stat-tile ' + t[2] + '"><b>' + t[1] + '</b><span>' + t[0] + '</span></div>';
        }).join('');
        draw();
      }).catch(function (e) { q(root, '#rl-status').textContent = '模拟失败：' + e.message; });
    }

    q(root, '#rl-run').addEventListener('click', run);
    q(root, '#rl-canvas').addEventListener('dblclick', draw);
    function onTheme() { draw(); }
    window.addEventListener('widget:themechange', onTheme);
    window.__cleanup = function () { last = null; window.removeEventListener('widget:themechange', onTheme); };
    run();
  };

  /* ============ 10. Generics ============ */
  D.generics = function (root) {
    root.innerHTML =
      '<p class="demo-desc">点击运行：下面每一行的结果都由后端反射现场计算（真实的 Class、Field、Method 对象），不是写死的答案。</p>' +
      '<div class="demo-actions"><button class="btn primary" id="gn-run" type="button">运行全部实验</button><span class="hint" id="gn-status">等待运行</span></div>' +
      '<div id="gn-results" class="str-results"></div>';
    q(root, '#gn-run').addEventListener('click', function () {
      var status = q(root, '#gn-status');
      status.textContent = '执行中…';
      post('/api/demos/generics/run', {}).then(function (data) {
        status.textContent = '共 ' + data.items.length + ' 个实验';
        q(root, '#gn-results').innerHTML = data.items.map(function (it) {
          return '<div class="str-row">' +
            '<div class="str-code"><code>' + esc(it.code) + '</code></div>' +
            '<div class="str-out"><span class="gn-result">' + esc(it.result) + '</span><span class="str-explain">' + esc(it.explain) + '</span></div>' +
            '</div>';
        }).join('');
      }).catch(function (e) { status.textContent = '执行失败：' + e.message; });
    });
  };

  /* ============ 11. ConcurrentHashMap ============ */
  D.chm = function (root) {
    root.innerHTML =
      '<p class="demo-desc">真实多线程同时写入：对比 HashMap、synchronizedMap、ConcurrentHashMap，以及 CHM 上“先 get 再 put”与 merge 的差别。每次结果会有波动，但趋势稳定。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">线程数 <input type="number" id="chm-threads" min="2" max="16" value="8"></label>' +
        '<label class="field">每线程写入 <input type="number" id="chm-per" min="200" max="5000" step="100" value="2000"></label>' +
        '<button class="btn primary" id="chm-run" type="button">运行对比</button>' +
        '<span class="hint" id="chm-status"></span>' +
      '</div>' +
      '<div id="chm-out"></div>';

    function run() {
      var btn = q(root, '#chm-run');
      var status = q(root, '#chm-status');
      btn.disabled = true;
      status.textContent = '多线程运行中…';
      post('/api/demos/chm/run', {
        threads: parseInt(q(root, '#chm-threads').value, 10) || 8,
        perThread: parseInt(q(root, '#chm-per').value, 10) || 2000
      }).then(function (data) {
        btn.disabled = false;
        status.textContent = data.threads + ' 线程 × ' + data.perThread + ' 次写入，期望 ' + data.expected;
        q(root, '#chm-out').innerHTML = '<div class="chm-grid">' + data.modes.map(function (m) {
          return '<div class="cc-card">' +
            '<div class="cc-mode">' + esc(m.name) + ' <span class="chm-badge ' + (m.exact ? 'good' : 'bad') + '">' + (m.exact ? '精确' : '丢失 ' + m.lost) + '</span></div>' +
            '<div class="cc-nums">' +
              '<div><span>期望</span><b>' + m.expected + '</b></div>' +
              '<div><span>实际</span><b class="' + (m.exact ? 'good' : 'bad') + '">' + m.actual + '</b></div>' +
              '<div><span>丢失</span><b class="' + (m.lost > 0 ? 'bad' : 'good') + '">' + m.lost + '</b></div>' +
              '<div><span>耗时</span><b>' + m.costMs + ' ms</b></div>' +
            '</div>' +
            '<div class="cc-note">' + esc(m.desc) + (m.error ? '<br><span class="bad-text">异常：' + esc(m.error) + '</span>' : '') + '</div>' +
          '</div>';
        }).join('') + '</div>';
      }).catch(function (e) {
        btn.disabled = false;
        status.textContent = '运行失败：' + e.message;
      });
    }
    q(root, '#chm-run').addEventListener('click', run);
    run();
  };

  /* ============ 12. AQS ============ */
  D.aqs = function (root) {
    root.innerHTML =
      '<p class="demo-desc">用本项目手写的 MiniAQS + MiniReentrantLock 跑真实多线程：每个线程 lock → 计数 → unlock，看谁入队、谁 park、谁被 unpark，以及最终计数是否精确。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">线程数 <select id="aqs-threads"><option>2</option><option>3</option><option selected>4</option><option>6</option><option>8</option></select></label>' +
        '<label class="field">每线程轮数 <input type="number" id="aqs-rounds" min="100" max="20000" step="100" value="2000"></label>' +
        '<label class="check"><input type="checkbox" id="aqs-fair"> 公平锁</label>' +
        '<button class="btn primary" id="aqs-run" type="button">运行</button>' +
        '<span class="hint" id="aqs-status"></span>' +
      '</div>' +
      '<div class="demo-tiles" id="aqs-tiles"></div>' +
      '<div class="aqs-reentrant" id="aqs-reentrant"></div>' +
      '<div class="pool-log" id="aqs-log"></div>';

    function run() {
      var btn = q(root, '#aqs-run');
      var status = q(root, '#aqs-status');
      btn.disabled = true;
      status.textContent = '多线程抢锁中…';
      post('/api/demos/aqs/run', {
        threads: parseInt(q(root, '#aqs-threads').value, 10) || 4,
        rounds: parseInt(q(root, '#aqs-rounds').value, 10) || 2000,
        fair: q(root, '#aqs-fair').checked
      }).then(function (data) {
        btn.disabled = false;
        status.textContent = (data.fair ? '公平锁' : '非公平锁') + ' · ' + data.threads + ' 线程 × ' + data.rounds + ' 轮';
        q(root, '#aqs-tiles').innerHTML =
          tile(data.expected, '期望计数', '') +
          tile(data.actual, '实际计数', data.lost > 0 ? 'bad' : 'good') +
          tile(data.lost, '丢失更新', data.lost > 0 ? 'bad' : 'good') +
          tile(data.elapsedMs + ' ms', '耗时', '') +
          tile(data.parkCount, 'park 次数', '') +
          tile(data.unparkCount, 'unpark 次数', '') +
          tile(data.maxQueueLength, '最大排队长度', '');
        q(root, '#aqs-reentrant').innerHTML = data.reentrantSteps.map(function (s) {
          return '<span class="aqs-step">' + esc(s.action) + ' → holdCount=' + s.holdCount + ', state=' + s.state + '</span>';
        }).join('');
        if (!data.events.length) {
          q(root, '#aqs-log').innerHTML = '<div class="log-line"><span>本次运行没有发生排队（临界区太快，线程都直接拿到了锁）</span></div>';
          return;
        }
        q(root, '#aqs-log').innerHTML = data.events.map(function (e) {
          var cls = e.action.indexOf('park') === 0 ? 'log-w' : (e.action.indexOf('unpark') === 0 ? 'log-task' : (e.action.indexOf('获得锁') >= 0 ? 'log-ok' : ''));
          return '<div class="log-line ' + cls + '">' +
            '<span class="log-t">+' + e.t + 'ms</span>' +
            '<span class="log-w">' + esc(e.thread) + '</span>' +
            '<span>' + esc(e.action) + '</span>' +
            '<span class="log-t">state=' + e.state + ' 队列=' + e.queueLength + '</span>' +
            '</div>';
        }).join('');
      }).catch(function (e) {
        btn.disabled = false;
        status.textContent = '运行失败：' + e.message;
      });
    }
    function tile(v, label, cls) {
      return '<div class="stat-tile ' + (cls || '') + '"><b>' + v + '</b><span>' + label + '</span></div>';
    }
    q(root, '#aqs-run').addEventListener('click', run);
    run();
  };

  /* ============ 13. Spring transaction ============ */
  D.tx = function (root) {
    var SCENARIOS = [
      ['rollback', 'RuntimeException → 回滚'],
      ['checked', '受检异常 IOException → ？'],
      ['requiresNew', 'REQUIRES_NEW 内层独立提交'],
      ['requiredJoin', 'REQUIRED 加入外层事务'],
      ['rollbackOnly', '内层异常被 catch 后外层提交'],
      ['selfInvocation', '同类 this 调用（无代理）']
    ];
    root.innerHTML =
      '<p class="demo-desc">真实 Spring 代理 + 真实 H2 数据库：每次运行先清空 tx_account 表，再执行带 @Transactional 的方法，最后回查表里实际留下的数据与事务回调。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">场景 <select id="tx-scenario">' + SCENARIOS.map(function (s) {
          return '<option value="' + s[0] + '">' + esc(s[1]) + '</option>';
        }).join('') + '</select></label>' +
        '<button class="btn primary" id="tx-run" type="button">执行场景</button>' +
        '<span class="hint" id="tx-status"></span>' +
      '</div>' +
      '<div class="demo-tiles" id="tx-tiles"></div>' +
      '<div class="pool-log tx-steps" id="tx-steps"></div>' +
      '<div class="tx-conclusion" id="tx-conclusion"></div>';

    function run() {
      var btn = q(root, '#tx-run');
      var status = q(root, '#tx-status');
      btn.disabled = true;
      status.textContent = '执行中…';
      post('/api/demos/tx/run', { scenario: q(root, '#tx-scenario').value }).then(function (data) {
        btn.disabled = false;
        status.textContent = data.title;
        var rows = data.rows || [];
        q(root, '#tx-tiles').innerHTML =
          '<div class="stat-tile ' + (rows.length ? 'good' : '') + '"><b>' + rows.length + '</b><span>表中最终行数</span></div>' +
          '<div class="stat-tile ' + (data.error ? 'warn' : '') + '"><b style="font-size:13px">' + (data.error ? esc(data.errorType) : '无') + '</b><span>抛出的异常</span></div>' +
          '<div class="stat-tile"><b style="font-size:13px">' + (rows.length ? rows.map(esc).join(' / ') : '（空表）') + '</b><span>tx_account 里剩下的数据</span></div>';
        q(root, '#tx-steps').innerHTML = (data.steps || []).map(function (s) {
          var cls = s.indexOf('ROLLED_BACK') >= 0 ? 'log-reject' : (s.indexOf('COMMITTED') >= 0 ? 'log-ok' : '');
          return '<div class="log-line ' + cls + '"><span class="log-t">·</span><span>' + esc(s) + '</span></div>';
        }).join('');
        q(root, '#tx-conclusion').innerHTML = '<b>结论：</b>' + esc(data.conclusion);
      }).catch(function (e) {
        btn.disabled = false;
        status.textContent = '执行失败：' + e.message;
      });
    }
    q(root, '#tx-run').addEventListener('click', run);
    run();
  };

  /* ============ 14. Redis cache ============ */
  D.redis = function (root) {
    var SCENARIOS = [
      ['penetration', '缓存穿透：查不存在的商品'],
      ['breakdown', '缓存击穿：热点 key 过期'],
      ['avalanche', '缓存雪崩：大量 key 同时过期']
    ];
    root.innerHTML =
      '<p class="demo-desc">用内存版 MiniCache 模拟 Redis（TTL + 命中统计），用带延迟的模拟数据库统计真实回源次数。逻辑与 Redis 上的 Cache-Aside 一致，不依赖真实 Redis。</p>' +
      '<div class="demo-actions wrap">' +
        '<label class="field">场景 <select id="rd-scenario">' + SCENARIOS.map(function (s) {
          return '<option value="' + s[0] + '">' + esc(s[1]) + '</option>';
        }).join('') + '</select></label>' +
        '<label class="field">请求数 / 并发 <input type="number" id="rd-n" min="10" max="200" value="60"></label>' +
        '<button class="btn primary" id="rd-run" type="button">运行</button>' +
        '<span class="hint" id="rd-status"></span>' +
      '</div>' +
      '<div class="rd-title" id="rd-title"></div>' +
      '<div class="chm-grid" id="rd-out"></div>' +
      '<div class="tx-conclusion" id="rd-conclusion"></div>';

    function run() {
      var scenario = q(root, '#rd-scenario').value;
      var n = parseInt(q(root, '#rd-n').value, 10) || 60;
      var body = { scenario: scenario };
      if (scenario === 'penetration') body.requests = n;
      if (scenario === 'breakdown') body.concurrency = n;
      q(root, '#rd-status').textContent = '运行中…';
      post('/api/demos/redis/run', body).then(function (data) {
        q(root, '#rd-status').textContent = '';
        q(root, '#rd-title').textContent = data.title;
        var max = Math.max.apply(null, data.modes.map(function (m) { return m.dbLoads; }));
        q(root, '#rd-out').innerHTML = data.modes.map(function (m) {
          var good = m.dbLoads < max;
          return '<div class="cc-card">' +
            '<div class="cc-mode">' + esc(m.name) + '</div>' +
            '<div class="rd-num ' + (good ? 'good' : 'bad') + '">' + m.dbLoads + '</div>' +
            '<div class="rd-num-label">数据库回源次数（总请求 ' + m.total + '）</div>' +
            '<div class="cc-nums">' +
              '<div><span>缓存命中</span><b>' + m.cacheHits + '</b></div>' +
              '<div><span>回源占比</span><b>' + Math.round(m.dbLoads / m.total * 100) + '%</b></div>' +
            '</div>' +
            '<div class="cc-note">' + esc(m.desc) + (m.extra ? '<br>' + esc(m.extra) : '') + '</div>' +
          '</div>';
        }).join('');
        q(root, '#rd-conclusion').innerHTML = '<b>结论：</b>' + esc(data.conclusion);
      }).catch(function (e) { q(root, '#rd-status').textContent = '运行失败：' + e.message; });
    }
    q(root, '#rd-run').addEventListener('click', run);
    run();
  };

  /* ============ 15. Message queue ============ */
  D.mq = function (root) {
    root.innerHTML =
      '<p class="demo-desc">同一批 10 条消息（6 条正常 + 2 条重复 + 1 条偶发失败 + 1 条毒消息）交给手写的 MiniBroker，对比三种消费策略：无重试、重试、重试 + 幂等去重。</p>' +
      '<div class="demo-actions"><button class="btn primary" id="mq-run" type="button">运行三种策略</button><span class="hint" id="mq-status"></span></div>' +
      '<div id="mq-out"></div>';

    function tile(v, label, cls) {
      return '<div class="stat-tile ' + (cls || '') + '"><b>' + v + '</b><span>' + label + '</span></div>';
    }

    function run() {
      var status = q(root, '#mq-status');
      status.textContent = '运行中…';
      post('/api/demos/mq/run', {}).then(function (data) {
        status.textContent = '共投递 ' + data.produced + ' 条消息，' + data.uniqueIds + ' 个唯一消息 ID';
        q(root, '#mq-out').innerHTML = data.modes.map(function (m) {
          return '<div class="mq-mode">' +
            '<div class="mq-head"><b>' + esc(m.name) + '</b><span class="hint">' + esc(m.desc) + '</span></div>' +
            '<div class="demo-tiles">' +
              tile(m.success, '业务成功次数', m.success === 7 ? 'good' : 'bad') +
              tile(m.duplicateProcessed, '重复处理次数', m.duplicateProcessed > 0 ? 'bad' : 'good') +
              tile(m.duplicateSkipped, '幂等跳过', m.duplicateSkipped > 0 ? 'good' : '') +
              tile(m.retried, '重试次数', m.retried > 0 ? 'warn' : '') +
              tile(m.deadLetters, '进入死信', m.deadLetters > 0 ? 'warn' : '') +
            '</div>' +
            '<div class="pool-log mq-log">' + m.events.map(function (e) {
              var cls = e.type === 'DEAD' ? 'log-reject' : (e.type === 'RETRY' ? 'log-task' : (e.type === 'SUCCESS' ? 'log-ok' : 'log-w'));
              return '<div class="log-line ' + cls + '"><span class="log-t">#' + e.seq + '</span><span class="log-w">' + esc(e.msgId) + '</span><span>' + esc(e.detail) + '</span></div>';
            }).join('') + '</div>' +
          '</div>';
        }).join('') + '<div class="tx-conclusion"><b>结论：</b>' + esc(data.conclusion) + '</div>';
      }).catch(function (e) { status.textContent = '运行失败：' + e.message; });
    }
    q(root, '#mq-run').addEventListener('click', run);
    run();
  };
})();
