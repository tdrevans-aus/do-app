// Checks every internal link, asset and #fragment in dist/ resolves, plus the browser
// scripts' imports. Exits 1 on any broken link. Usage: node scripts/check-links.js [dir]
import { readFileSync, readdirSync, statSync, existsSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

function walk(dir) {
  return readdirSync(dir).flatMap((n) => {
    const p = path.join(dir, n);
    return statSync(p).isDirectory() ? walk(p) : [p];
  });
}

/** The file a site path is served from, or null. Mirrors vercel.json (trailing slashes, /l/ rewrite). */
export function resolvePath(dist, sitePath) {
  const p = decodeURIComponent(sitePath);
  if (/^\/l\/[^/]+\/?$/.test(p)) return path.join(dist, 'l/index.html');
  const direct = path.join(dist, p);
  if (p.endsWith('/')) return existsSync(path.join(direct, 'index.html')) ? path.join(direct, 'index.html') : null;
  if (existsSync(direct) && statSync(direct).isFile()) return direct;
  return null;
}

export function checkLinks(dist = path.join(WEB, 'dist')) {
  const files = walk(dist);
  const htmlFiles = files.filter((f) => f.endsWith('.html'));
  const ids = new Map();
  const idsOf = (file) => {
    if (!ids.has(file)) ids.set(file, new Set([...readFileSync(file, 'utf8').matchAll(/\sid="([^"]+)"/g)].map((m) => m[1])));
    return ids.get(file);
  };
  const broken = [];
  let checked = 0;
  for (const file of htmlFiles) {
    const html = readFileSync(file, 'utf8');
    const pagePath = '/' + path.relative(dist, file).replace(/index\.html$/, '').split(path.sep).join('/');
    for (const m of html.matchAll(/\s(?:href|src)="([^"]*)"/g)) {
      const ref = m[1].replace(/&amp;/g, '&');
      if (ref.trim() === "" || /\bundefined\b|^null$/.test(ref)) {
        broken.push(`${pagePath}: "${ref}" (empty or undefined link)`);
        continue;
      }
      if (/^(https?:|mailto:|tel:|do:|data:)/.test(ref)) continue;
      checked++;
      const u = new URL(ref, 'https://site.invalid' + pagePath);
      const target = u.pathname === pagePath && ref.startsWith('#') ? file : resolvePath(dist, u.pathname);
      if (!target) {
        broken.push(`${pagePath}: ${ref} (no page)`);
        continue;
      }
      const frag = u.hash.slice(1);
      if (frag && target.endsWith('.html') && !idsOf(target).has(decodeURIComponent(frag))) broken.push(`${pagePath}: ${ref} (no #${frag})`);
    }
  }
  for (const file of files.filter((f) => f.endsWith('.js'))) {
    for (const m of readFileSync(file, 'utf8').matchAll(/(?:import|from)\s*\(?\s*['"](\.{1,2}\/[^'"]+)['"]/g)) {
      checked++;
      if (!existsSync(path.resolve(path.dirname(file), m[1]))) broken.push(`${path.relative(dist, file)}: import ${m[1]}`);
    }
  }
  for (const loc of [...readFileSync(path.join(dist, 'sitemap.xml'), 'utf8').matchAll(/<loc>https:\/\/[^/]+([^<]*)<\/loc>/g)]) {
    checked++;
    if (!resolvePath(dist, loc[1])) broken.push(`sitemap.xml: ${loc[1]}`);
  }
  return { checked, broken, pages: htmlFiles.length };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const dist = process.argv[2] ? path.resolve(process.argv[2]) : path.join(WEB, 'dist');
  if (!existsSync(dist)) {
    console.error('No build at ' + dist + '. Run npm run build first.');
    process.exit(1);
  }
  const { checked, broken, pages } = checkLinks(dist);
  if (broken.length) {
    console.error(`Broken links (${broken.length}):\n` + broken.join('\n'));
    process.exit(1);
  }
  console.log(`Link check: ${checked} internal links, assets, imports and sitemap entries across ${pages} HTML files; none broken.`);
}
