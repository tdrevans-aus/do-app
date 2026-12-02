// A small static server for dist/ that follows vercel.json's rewrites, trailing slashes and
// headers closely enough to test locally. Usage: node scripts/serve.js [port] [dir]
import http from 'node:http';
import { readFileSync, existsSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const vercel = JSON.parse(readFileSync(path.join(WEB, 'vercel.json'), 'utf8'));
const TYPES = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8', '.svg': 'image/svg+xml', '.woff2': 'font/woff2', '.xml': 'application/xml',
  '.txt': 'text/plain; charset=utf-8', '.png': 'image/png',
};

function toRegex(source) {
  return new RegExp('^' + source.replace(/[.+?^${}()|[\]\\]/g, '\\$&').replace(/:\w+\\\*/g, '.*').replace(/:\w+/g, '[^/]+') + '$');
}
const rewrites = (vercel.rewrites || []).map((r) => ({ re: toRegex(r.source), dest: r.destination }));
const csp = vercel.headers[0].headers;

export function createServer(dir = path.join(WEB, 'dist')) {
  return http.createServer((req, res) => {
    const url = new URL(req.url, 'http://localhost');
    let p = decodeURIComponent(url.pathname);
    const file = (rel) => path.join(dir, rel);
    const send = (status, rel) => {
      const f = file(rel);
      res.writeHead(status, { 'Content-Type': TYPES[path.extname(f)] || 'application/octet-stream', ...Object.fromEntries(csp.map((h) => [h.key, h.value])) });
      res.end(readFileSync(f));
    };
    if (p.includes('..')) return send(404, '404.html');
    // trailingSlash: true redirects /foo to /foo/ unless it names a file.
    if (vercel.trailingSlash && !p.endsWith('/') && !path.extname(p)) {
      res.writeHead(308, { Location: p + '/' + url.search });
      return res.end();
    }
    if (existsSync(file(p)) && statSync(file(p)).isFile()) return send(200, p);
    if (existsSync(file(path.join(p, 'index.html')))) return send(200, path.join(p, 'index.html'));
    const rw = rewrites.find((r) => r.re.test(p));
    if (rw) return send(200, rw.dest);
    return send(404, '404.html');
  });
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.argv[2] || 4321);
  const dir = process.argv[3] ? path.resolve(process.argv[3]) : undefined;
  createServer(dir).listen(port, () => console.log('Serving dist on http://localhost:' + port));
}
