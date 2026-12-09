// Test inbox for demos: receives Tradefy's emails on port 1025 and shows them at http://localhost:8025. Nothing leaves this PC.
const net = require('net'), http = require('http');
const mails = [];
const decode = (body, encoding) => /base64/i.test(encoding) ? Buffer.from(body, 'base64').toString('utf8')
  : /quoted/i.test(encoding) ? Buffer.from(body.replace(/=\r\n/g, '').replace(/=([0-9A-F]{2})/gi, (_, h) => String.fromCharCode(parseInt(h, 16))), 'latin1').toString('utf8')
  : Buffer.from(body, 'latin1').toString('utf8');
const save = raw => {
  const cut = raw.indexOf('\r\n\r\n'), head = raw.slice(0, cut).replace(/\r\n[ \t]+/g, ' ');
  const field = name => (head.match(new RegExp('^' + name + ': (.*)$', 'im')) || [])[1] || '';
  mails.unshift({ at: new Date().toLocaleString(), from: field('From'), to: field('To'), subject: field('Subject'),
    text: decode(raw.slice(cut + 4).replace(/^\.\./gm, '.'), field('Content-Transfer-Encoding')) });
  mails.length = Math.min(mails.length, 100);
};
net.createServer(socket => {
  let buffer = '', data = false;
  socket.setEncoding('latin1');
  socket.on('error', () => {});
  socket.write('220 localhost test inbox\r\n');
  socket.on('data', chunk => {
    buffer += chunk;
    for (;;) {
      const end = buffer.indexOf(data ? '\r\n.\r\n' : '\r\n');
      if (end < 0) return;
      const part = buffer.slice(0, end);
      buffer = buffer.slice(end + (data ? 5 : 2));
      if (data) { data = false; save(part); socket.write('250 Saved\r\n'); continue; }
      const command = part.slice(0, 4).toUpperCase();
      if (command === 'DATA') { data = true; socket.write('354 Go ahead\r\n'); }
      else if (command === 'QUIT') { socket.end('221 Bye\r\n'); return; }
      else socket.write(['EHLO', 'HELO', 'MAIL', 'RCPT', 'RSET', 'NOOP'].includes(command) ? '250 OK\r\n' : '502 Not supported\r\n');
    }
  });
}).listen(1025, '127.0.0.1'); // the address Java uses for localhost
const esc = s => s.replace(/[&<>"]/g, c => `&#${c.charCodeAt(0)};`);
http.createServer((req, res) => {
  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.end(`<!doctype html><meta charset="utf-8"><meta http-equiv="refresh" content="5"><title>Tradefy test inbox</title>
<style>body{font:16px/1.5 system-ui;max-width:720px;margin:32px auto;padding:0 16px;background:#f5f6f7;color:#16191c}article{background:#fff;border:1px solid #dcdfe3;border-radius:8px;padding:16px;margin:16px 0}h2{font-size:18px;margin:0}small{color:#5b6269}pre{font:inherit;white-space:pre-wrap;margin:12px 0 0}</style>
<h1>Tradefy test inbox</h1>${mails.map(m => `<article><h2>${esc(m.subject)}</h2><small>${esc(m.at)} · To ${esc(m.to)} · From ${esc(m.from)}</small><pre>${esc(m.text)}</pre></article>`).join('') || '<p>No emails yet. Place an order in Tradefy.</p>'}`);
}).listen(8025, 'localhost', () => console.log('Test inbox: http://localhost:8025'));
