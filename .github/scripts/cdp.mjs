// Runs JavaScript inside the app's WebView over the Chrome DevTools protocol (debug test build only).
// usage: node cdp.mjs <port> "<expression>"   → prints the JSON value
const [port, expr] = process.argv.slice(2);
const list = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
const page = list.find(t => t.type === 'page' && /localhost/.test(t.url)) || list.find(t => t.type === 'page');
if (!page) { console.error('no page target'); process.exit(2); }
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((ok, bad) => { ws.onopen = ok; ws.onerror = bad; });
ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: expr, awaitPromise: true, returnByValue: true } }));
const msg = await new Promise(ok => { ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id === 1) ok(m); }; });
ws.close();
const r = msg.result || {};
if (r.exceptionDetails) { console.error('JS error: ' + JSON.stringify(r.exceptionDetails).slice(0, 400)); process.exit(3); }
console.log(JSON.stringify(r.result && r.result.value));
