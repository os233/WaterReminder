/* GitHub Pages 静态站点。首页和下载页只在核实正式 Release 与 APK 后显示直链。 */
(function () {
  'use strict';

  var OWNER = 'os233';
  var REPO = 'WaterReminder';
  var API = 'https://api.github.com/repos/' + OWNER + '/' + REPO;
  var RELEASES_PAGE = 'https://github.com/' + OWNER + '/' + REPO + '/releases';

  /* version.json 与 assets/ 同级。用 site.js 自己的 URL 推路径，这样首页（/）和
     子页面（/download/ 等）都能拿到正确的地址 —— 直接写 'version.json' 的话，
     子页面会把它解析成 /download/version.json。 */
  var VERSION_JSON = (function () {
    var s = document.currentScript;
    if (!s || !s.src) return null;
    try {
      return new URL('../version.json', s.src).href;
    } catch (e) {
      return null;
    }
  })();

  function escapeHtml(text) {
    return String(text)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function apiGet(path) {
    return fetch(API + path, { headers: { Accept: 'application/vnd.github+json' } })
      .then(function (res) {
        if (res.status === 404) return null;
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json();
      });
  }

  function fetchJson(url) {
    return fetch(url).then(function (res) {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.json();
    });
  }

  function findApk(release) {
    var assets = release.assets || [];
    var file = 'WaterReminder_' + release.tag_name + '_release.apk';
    for (var i = 0; i < assets.length; i++) {
      if (assets[i].name === file && assets[i].state === 'uploaded' &&
          assets[i].browser_download_url === RELEASES_PAGE + '/download/' + release.tag_name + '/' + file) {
        return assets[i];
      }
    }
    return null;
  }

  function formatDate(iso) {
    if (!iso) return '';
    var d = new Date(iso);
    if (isNaN(d.getTime())) return '';
    var pad = function (n) { return n < 10 ? '0' + n : String(n); };
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  }

  function formatSize(bytes) {
    if (!bytes) return '';
    return (bytes / 1024 / 1024).toFixed(1) + ' MB';
  }

  function cleanVersion(tag) {
    return String(tag || '').replace(/^v/, '');
  }

  /* 更新说明是轻 Markdown。version.json 的 changelog 用中文 + `1. 2. 3.` 编号写，
     Release body 也是它（CI 从 changelog 生成），所以除了 `## 标题` 与 `- 条目`，
     还得认有序列表 —— 否则每条都掉进普通段落分支，看不出列表结构。 */
  function renderNotes(markdown) {
    var lines = String(markdown || '').split('\n');
    var html = '';
    var listTag = null;

    function closeList() {
      if (listTag) { html += '</' + listTag + '>'; listTag = null; }
    }

    function openList(tag) {
      if (listTag === tag) return;
      closeList();
      html += '<' + tag + '>';
      listTag = tag;
    }

    lines.forEach(function (raw) {
      var line = raw.trim();
      if (!line || line.indexOf('<!--') === 0) return;

      if (/^#{1,6}\s/.test(line)) {
        closeList();
        html += '<h3>' + escapeHtml(line.replace(/^#+\s*/, '')) + '</h3>';
        return;
      }

      var bullet = line.match(/^[-*+]\s+(.*)$/);
      if (bullet) {
        openList('ul');
        html += '<li>' + escapeHtml(bullet[1].replace(/\*\*/g, '')) + '</li>';
        return;
      }

      /* 有序列表：`1. xxx` / `1、xxx` / `1) xxx` 都认 */
      var ordered = line.match(/^\d+\s*[.、)]\s*(.*)$/);
      if (ordered) {
        openList('ol');
        html += '<li>' + escapeHtml(ordered[1].replace(/\*\*/g, '')) + '</li>';
        return;
      }

      closeList();
      html += '<p>' + escapeHtml(line.replace(/\*\*/g, '')) + '</p>';
    });

    closeList();
    return html;
  }

  function setText(selector, value) {
    document.querySelectorAll(selector).forEach(function (el) {
      el.textContent = value;
    });
  }

  function linkAll(selector, href) {
    document.querySelectorAll(selector).forEach(function (el) {
      el.href = href;
    });
  }

  function notesHtml(markdown) {
    return renderNotes(markdown) || '<p class="muted">这个版本没有写更新说明。</p>';
  }

  /* 站点清单（version.json）。取不到就返回 null —— 页面按「只能靠线上数据」处理。 */
  function loadManifest() {
    if (!VERSION_JSON) return Promise.resolve(null);
    return fetchJson(VERSION_JSON).catch(function () { return null; });
  }

  /*
   * 按清单里的 versionName 找对应的正式 Release。
   *
   * 走 tags 接口而不是 /releases/latest：latest 完全不看版本号，Release 被删光、
   * 只剩一个预发布时，它会把 beta 的 tag 和它的 asset 当成「最新版」交给首页 ——
   * 那正是本项目发生过的状态。tag 不存在返回 404 → apiGet 给 null，判定为无版本。
   */
  function findStableRelease(expectedTag) {
    return apiGet('/releases/tags/' + encodeURIComponent(expectedTag)).then(function (r) {
      if (!r || r.draft || r.prerelease || r.tag_name !== expectedTag) return null;
      return findApk(r) ? r : null;
    });
  }

  function renderNoRelease(title) {
    setText('[data-latest-version]', title);
    setText('[data-download] span', '查看发布页');
    linkAll('[data-download]', RELEASES_PAGE);
    document.querySelectorAll('[data-latest-notes]').forEach(function (el) {
      el.innerHTML = '<p class="notice">暂时无法确认正式安装包。请前往 ' +
        '<a href="' + RELEASES_PAGE + '">GitHub Releases</a> 查看发布记录。</p>';
    });
  }

  function renderLatest(apk, meta) {
    var version = meta.version || '';

    setText('[data-latest-version]', version ? 'v' + version : '');
    setText('[data-latest-date]', meta.date ? '发布于 ' + meta.date : '');
    setText('[data-download] span', '下载 APK');
    linkAll('[data-download]', apk.browser_download_url);
    if (meta.htmlUrl) linkAll('[data-release-link]', meta.htmlUrl);

    setText('[data-latest-size]',
      formatSize(apk.size) + (apk.download_count ? ' · 已下载 ' + apk.download_count + ' 次' : ''));

    var digest = /^sha256:[0-9a-f]{64}$/.test(apk.digest) ? apk.digest.slice(7) : '';
    setText('[data-latest-sha256]', digest ? 'SHA-256 ' + digest : '');

    document.querySelectorAll('[data-latest-notes]').forEach(function (el) {
      el.innerHTML = notesHtml(meta.notes);
    });
  }

  function loadLatest() {
    loadManifest().then(function (manifest) {
      if (!manifest || typeof manifest.versionName !== 'string' ||
          !/^[0-9]+\.[0-9]+\.[0-9]+$/.test(manifest.versionName)) {
        return renderNoRelease('暂时无法确认版本');
      }

      var version = cleanVersion(manifest.versionName);
      return findStableRelease('v' + version).then(function (release) {
        if (!release) return renderNoRelease('尚无可下载的安装包');
        var apk = findApk(release);
        if (apk.digest && manifest.sha256 && apk.digest !== 'sha256:' + String(manifest.sha256).toLowerCase()) {
          return renderNoRelease('发布摘要不一致，已暂停下载');
        }
        return renderLatest(apk, {
          version: version,
          date: formatDate(release.published_at),
          notes: release.body,
          htmlUrl: release.html_url
        });
      });
    }).catch(function () {
      /* 清单读到了、但 GitHub 接口不可用 → 查不了 Release，就不知道清单数字是否属实。
         这时宁可只说「取不到」，也不把清单当权威 —— 否则 Release 缺失时页面会
         显示一个不存在的版本号和一条 404 链接，比不显示更糟。 */
      renderNoRelease('暂时无法确认版本');
    });
  }

  function showFailure(selector, message) {
    document.querySelectorAll(selector).forEach(function (el) {
      el.innerHTML = '<p class="notice">' + escapeHtml(message) + '</p>';
    });
  }

  /* 单条更新日志的卡片。API 与 version.json 兜底共用同一套结构，
     免得两个数据源渲染出不一样的版式。 */
  function releaseCard(o) {
    return '' +
      '<article class="release">' +
        '<header>' +
          '<h2>' + escapeHtml(o.version) + '</h2>' +
          (o.date ? '<time>' + escapeHtml(o.date) + '</time>' : '') +
          (o.prerelease ? '<span class="tag-chip">预发布</span>' : '') +
          (o.static ? '<span class="tag-chip static-chip">本站清单</span>' : '') +
        '</header>' +
        '<div class="notes">' + notesHtml(o.notes) + '</div>' +
        (o.apkUrl
          ? '<p class="small"><a href="' + escapeHtml(o.apkUrl) + '">下载 ' + escapeHtml(o.apkName || 'APK') + '</a></p>'
          : '') +
      '</article>';
  }

  /*
   * 更新日志页的兜底：API 取不到时读同域的 version.json。
   *
   * 仅显示来源和说明，不能把尚未核实的清单地址用作下载链接。
   */
  function loadChangelogFromStatic() {
    var host = document.querySelector('[data-changelog]');
    if (!host) return;

    loadManifest().then(function (v) {
      // 发版前文案可先于机器字段更新，不能把新版本说明挂在旧版本号下。
      var heading = v && /^#\s+v?(\d+\.\d+\.\d+)\b/.exec(v.changelog);
      if (!v || !v.versionName || (heading && heading[1] !== v.versionName)) {
        showFailure('[data-changelog]', '暂时取不到更新日志，可以直接去 GitHub Releases 查看。');
        return;
      }
      host.innerHTML =
        releaseCard({
          version: 'v' + cleanVersion(v.versionName),
          notes: v.changelog,
          static: true
        }) +
        '<p class="notice">这条说明来自本站清单。' +
        '完整历史请到 <a href="' + RELEASES_PAGE + '">GitHub Releases</a> 查看。</p>';
    });
  }

  function loadChangelog() {
    var host = document.querySelector('[data-changelog]');
    if (!host) return;

    apiGet('/releases?per_page=20')
      .then(function (releases) {
        var published = (releases || []).filter(function (r) { return !r.draft; });
        if (!published.length) return loadChangelogFromStatic();

        host.innerHTML = published.map(function (release) {
          var apk = findApk(release);
          return releaseCard({
            version: 'v' + cleanVersion(release.tag_name),
            date: formatDate(release.published_at),
            prerelease: !!release.prerelease,
            notes: release.body,
            apkUrl: apk ? apk.browser_download_url : '',
            apkName: apk ? apk.name : ''
          });
        }).join('');
      })
      .catch(loadChangelogFromStatic);
  }

  var header = document.querySelector('.site-header');
  var menu = header.querySelector('.menu');
  var theme = header.querySelector('.theme');
  var systemTheme = matchMedia('(prefers-color-scheme: dark)');

  function setDark(dark) {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    theme.setAttribute('aria-label', dark ? '切换为浅色' : '切换为深色');
  }

  // Only remember an explicit theme choice for this tab. Storage may be blocked.
  var chosenTheme;
  try {
    chosenTheme = sessionStorage.getItem('theme');
  } catch (error) {
    if (error.name !== 'SecurityError') throw error;
  }
  setDark(chosenTheme ? chosenTheme === 'dark' : systemTheme.matches);
  theme.hidden = false;
  theme.onclick = function () {
    setDark(document.documentElement.dataset.theme !== 'dark');
    try {
      sessionStorage.setItem('theme', document.documentElement.dataset.theme);
    } catch (error) {
      if (error.name !== 'SecurityError' && error.name !== 'QuotaExceededError') throw error;
    }
  };

  function toggleMenu(open) {
    menu.setAttribute('aria-expanded', String(open));
    header.classList.toggle('open', open);
  }

  menu.hidden = false;
  header.classList.add('ready');
  menu.onclick = function () {
    toggleMenu(!header.classList.contains('open'));
    if (header.classList.contains('open')) header.querySelector('nav a').focus();
  };
  document.addEventListener('click', function (event) {
    if (!menu.contains(event.target)) toggleMenu(false);
  });
  document.addEventListener('keydown', function (event) {
    if (event.key === 'Escape' && header.classList.contains('open')) {
      toggleMenu(false);
      menu.focus();
    }
  });

  var contents = document.querySelectorAll('.toc a');
  if (contents.length) {
    var sections = Array.from(contents, function (link) { return document.querySelector(link.hash); });
    var markSection = function () {
      var index = 0;
      sections.forEach(function (section, i) {
        if (section.getBoundingClientRect().top <= 70) index = i;
      });
      if (window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 1) {
        index = sections.length - 1;
      }
      if (!contents[index].hasAttribute('aria-current')) {
        contents.forEach(function (link) { link.removeAttribute('aria-current'); });
        contents[index].setAttribute('aria-current', 'location');
      }
    };
    markSection();
    window.addEventListener('scroll', markSection, { passive: true });
  }

  document.addEventListener('DOMContentLoaded', function () {
    if (document.querySelector('[data-latest-version]') || document.querySelector('[data-download]')) {
      loadLatest();
    }
    loadChangelog();
  });
})();
