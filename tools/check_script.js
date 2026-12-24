// Loads tiktok_automation.js the way StreakService does (full-line comments dropped, spaces collapsed)
// and fails if the result does not parse, so a broken script never reaches a release.
const fs = require('fs');
const src = fs.readFileSync(process.argv[2] || 'app/src/main/assets/tiktok_automation.js', 'utf8');
const js = src.split('\n').filter(l => !l.trimStart().startsWith('//')).join('\n').replace(/[ \t]+/g, ' ').trim();
try { new Function(js); console.log('tiktok_automation.js parses'); }
catch (e) { console.error('tiktok_automation.js does not parse after loading: ' + e.message); process.exit(1); }
