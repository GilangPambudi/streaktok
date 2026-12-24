// Read-only snapshot of the TikTok page for the in-app browser's "Record page" button.
// Logs where the profile links, header-like blocks and the message box sit, so the
// automation script can be pointed at TikTok's current layout. Changes nothing on the page.
(function () {
    var log = function (m) { try { StreakBrowser.log(String(m)); } catch (e) {} };
    var cut = function (t, n) { t = String(t || ''); return t.length > n ? t.slice(0, n) + '…' : t; };
    var chain = function (el, depth) {
        var parts = [];
        for (var k = 0; el && k < depth; k++, el = el.parentElement) {
            var e2e = el.getAttribute && el.getAttribute('data-e2e');
            var cls = (typeof el.className === 'string') ? el.className : '';
            parts.push(el.tagName.toLowerCase() + (e2e ? '[' + e2e + ']' : '') + (cls ? '.' + cut(cls.split(' ')[0], 40) : ''));
        }
        return parts.join(' < ');
    };
    try {
        log('===== PAGE DUMP START ' + location.href + ' =====');
        log('viewport ' + innerWidth + 'x' + innerHeight);
        var seen = {}, vals = [], all = document.querySelectorAll('[data-e2e]');
        for (var i = 0; i < all.length; i++) {
            var v = all[i].getAttribute('data-e2e');
            if (!seen[v]) { seen[v] = 1; vals.push(v); }
        }
        log('data-e2e (' + vals.length + '): ' + cut(vals.join(', '), 2000));
        var links = document.querySelectorAll('a[href*="/@"]');
        log('profile links: ' + links.length);
        for (var j = 0; j < links.length && j < 40; j++) {
            var r = links[j].getBoundingClientRect();
            log('link ' + j + ' ' + links[j].getAttribute('href') + ' @x=' + Math.round(r.left) + ',y=' + Math.round(r.top) +
                ' text="' + cut(links[j].textContent, 40) + '" :: ' + chain(links[j], 7));
        }
        var heads = document.querySelectorAll('[class*="Header"], [class*="header"]');
        log('header-like blocks: ' + heads.length);
        for (var h = 0; h < heads.length && h < 20; h++) {
            var hr = heads[h].getBoundingClientRect();
            log('header ' + h + ' @x=' + Math.round(hr.left) + ',y=' + Math.round(hr.top) + ' "' + cut(heads[h].textContent, 60) + '" :: ' + chain(heads[h], 4));
        }
        ['top-chat-avatar', 'dm-new-chat-nickname', 'chat-uniqueid'].forEach(function (k) {
            var el = document.querySelector('[data-e2e="' + k + '"]');
            log(k + ': ' + (el ? '"' + cut(el.textContent, 80) + '" :: ' + chain(el, 5) : 'not found'));
        });
        var input = document.querySelector('[contenteditable="true"]');
        log(input ? 'message box :: ' + chain(input, 12) : 'no message box on page');
        log('===== PAGE DUMP END =====');
    } catch (e) {
        log('dump failed: ' + e);
    }
})();
