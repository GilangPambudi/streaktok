// Runs tiktok_automation.js against a small copy of TikTok's Dec 2026 inbox (dm-new-* markers, a hidden
// activity inbox with other profile links) and passes when the script opens the right chat.
// Usage: node tools/test_inbox.js <target> <isGroup>
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const fs = require('fs');
const [target, isGroup] = [process.argv[2], process.argv[3] === 'true'];
const chats = [
  { nick: 'veynshyt', uid: 'veynshyt' },
  { nick: 'Aimuhajir', uid: 'aimuhajir' },
  // Groups have no chat-uniqueid, but their messages link to the members' profiles
  { nick: 'dafosterr fans club', uid: null, members: ['nanazkyaa', 'dafosterrr'] },
  { nick: 'jirin', uid: 'ddailyjirin' },
  { nick: 'nanaa', uid: 'nanazkyaa' },
];
const html = `<html><body><div id="app">
<div data-e2e="inbox-notifications" style="display:none"><div data-e2e="inbox-list"><ul><li><div data-e2e="inbox-list-item"><a href="/@nonkashii">kashaw</a></div></li></ul></div></div>
<div data-e2e="following-accounts"><a href="/@someone">x</a></div>
<div data-e2e="dm-new-conversation-list">${chats.map((c,i)=>`<div data-e2e="dm-new-conversation-item" data-i="${i}"><span data-e2e="dm-new-conversation-avatar"></span><p data-e2e="dm-new-conversation-nickname">${c.nick}</p></div>`).join('')}</div>
<div data-e2e="dm-new-chatbox" id="box"></div></div></body></html>`;
const dom = new JSDOM(html, { runScripts: 'outside-only', url: 'https://www.tiktok.com/messages?lang=en' });
const w = dom.window, d = w.document;
d.querySelectorAll('[data-e2e="dm-new-conversation-item"]').forEach(el => el.addEventListener('click', () => {
  const c = chats[+el.dataset.i];
  d.getElementById('box').innerHTML = `<div data-e2e="top-chat-avatar"></div><p data-e2e="dm-new-chat-nickname">${c.nick}</p>` +
    (c.uid ? `<p data-e2e="chat-uniqueid">@${c.uid}</p>` : '') +
    `<div data-e2e="dm-new-message-list">${(c.members || [c.uid]).map(m => `<div data-e2e="dm-new-chat-item"><a href="/@${m}"><span data-e2e="chat-avatar"></span></a></div>`).join('')}</div>` +
    `<div data-e2e="dm-new-chat-bottom"><div data-e2e="message-input-area"><div class="DraftEditor-root"><div class="DraftEditor-editorContainer"><div contenteditable="true" role="textbox"></div></div></div></div></div>`;
}));
w.StreakApp = { log: m => { console.log(m); if (m.indexOf('MATCH') !== -1) {
  // The right chat must really be the one that is open, or the message would go to someone else
  const nick = (d.querySelector('[data-e2e="dm-new-chat-nickname"]') || {}).textContent;
  const want = chats.find(c => isGroup ? c.nick === target : c.uid === target);
  const ok = want && want.nick === nick;
  console.log((ok ? 'PASS' : 'FAIL') + ': ' + target + ' matched while "' + nick + '" was open');
  process.exit(ok ? 0 : 1);
} }, onMessageSent: (t, ok, err) => { console.log('>>> RESULT', t, ok, err); process.exit(0); } };
let js = fs.readFileSync(__dirname + '/../app/src/main/assets/tiktok_automation.js', 'utf8')
  .split('\n').filter(l => !l.trimStart().startsWith('//')).join('\n').replace(/[ \t]+/g, ' ')
  .replace('[UserName]', target).replace('[Message]', 'test').replace('[IsGroup]', isGroup ? 'true' : 'false');
w.document.execCommand = () => true;
w.eval(js);
setTimeout(() => { console.log('FAIL: ' + target + ' not found'); process.exit(1); }, 30000);
