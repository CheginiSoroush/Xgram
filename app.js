/* Xgram pages — live release data from the github api (public repo, no auth) */
(function () {
  var API = 'https://api.github.com/repos/CheginiSoroush/Xgram/releases/latest';
  function esc(s) {
    return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }
  function mb(bytes) { return (bytes / 1048576).toFixed(1) + ' MB'; }

  fetch(API, { headers: { 'accept': 'application/vnd.github+json' } })
    .then(function (r) { if (!r.ok) throw 0; return r.json(); })
    .then(function (d) {
      var tag = d.tag_name || '';
      document.querySelectorAll('[data-rel="tag"]').forEach(function (e) { e.textContent = tag; });
      if (d.published_at) {
        document.querySelectorAll('[data-rel="date"]').forEach(function (e) { e.textContent = d.published_at.slice(0, 10); });
      }
      var apks = (d.assets || []).filter(function (a) { return /\.apk$/i.test(a.name); });
      var plain = apks.find(function (a) { return !/plugins/i.test(a.name); });
      var plug = apks.find(function (a) { return /plugins/i.test(a.name); });

      function fill(kind, a) {
        if (!a) return;
        document.querySelectorAll('[data-asset="' + kind + '"]').forEach(function (el) {
          var n = el.querySelector('[data-f="name"]'); if (n) n.textContent = a.name;
          var s = el.querySelector('[data-f="size"]'); if (s) s.textContent = mb(a.size);
          var u = el.querySelector('[data-f="url"]'); if (u) { u.href = a.browser_download_url; u.removeAttribute('aria-disabled'); }
        });
      }
      fill('plain', plain);
      fill('plugins', plug);

      var notesBoxes = document.querySelectorAll('[data-rel="notes"]');
      if (notesBoxes.length && d.body) {
        var lines = d.body.split('\n')
          .map(function (l) { return l.trim(); })
          .filter(function (l) { return /^[-*•]\s+/.test(l) || /^<li>/i.test(l); })
          .slice(0, 8)
          .map(function (l) {
            var t = l.replace(/^[-*•]\s+/, '').replace(/<\/?li>/gi, '');
            t = t.replace(/<[^>]+>/g, '').replace(/\*\*|__|`/g, '');
            return '<li>' + esc(t).slice(0, 220) + '</li>';
          }).join('');
        if (lines) notesBoxes.forEach(function (box) { box.innerHTML = lines; });
      }
    })
    .catch(function () { /* keep static fallbacks */ });
})();

/* mobile nav — burger toggles the panel, clicks inside/outside close it.
   open/close labels come from the button's data-label-* attributes so the
   persian page keeps proper rtl aria labels */
(function () {
  var burger = document.querySelector('.nav-burger');
  var menu = document.getElementById('mobile-menu');
  if (!burger || !menu) return;
  var labelOpen = burger.getAttribute('data-label-open') || 'Open menu';
  var labelClose = burger.getAttribute('data-label-close') || 'Close menu';

  function setOpen(open) {
    if (open) {
      menu.removeAttribute('hidden');
      burger.setAttribute('aria-expanded', 'true');
      burger.setAttribute('aria-label', labelClose);
      document.body.classList.add('menu-open');
    } else {
      menu.setAttribute('hidden', '');
      burger.setAttribute('aria-expanded', 'false');
      burger.setAttribute('aria-label', labelOpen);
      document.body.classList.remove('menu-open');
    }
  }
  burger.addEventListener('click', function (e) {
    e.stopPropagation();
    setOpen(menu.hasAttribute('hidden'));
  });
  menu.addEventListener('click', function (e) {
    if (e.target.closest('a')) setOpen(false); // close after tapping any entry
  });
  document.addEventListener('click', function (e) {
    if (!menu.hasAttribute('hidden') && !e.target.closest('.nav')) setOpen(false);
  });
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') setOpen(false);
  });
})();
