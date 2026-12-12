// Copies the PWA in web/ into www/ (Capacitor's webDir) and adds Capacitor's JS runtime.
// web/ stays an exact copy of the PWA build; nothing Android-specific is written into it.
import { cpSync, rmSync, readFileSync, writeFileSync, existsSync } from 'node:fs';

rmSync('www', { recursive: true, force: true });
cpSync('web', 'www', { recursive: true });
cpSync('node_modules/@capacitor/core/dist/capacitor.js', 'www/capacitor.js');
// The service worker only makes sense in a browser; inside the app the files are bundled and it would
// keep serving old files after an app update, so it is left out here.
if (existsSync('www/sw.js')) rmSync('www/sw.js');
const p = 'www/index.html';
let html = readFileSync(p, 'utf8');
if (!html.includes('src="capacitor.js"')) {
  const i = html.indexOf('<script');
  if (i < 0) throw new Error('index.html has no <script> to put capacitor.js before');
  html = html.slice(0, i) + '<script src="capacitor.js"></script>\n' + html.slice(i);
}
writeFileSync(p, html);
console.log('www/ ready');
