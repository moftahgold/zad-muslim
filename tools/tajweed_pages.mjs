// node dump.mjs <engine pkg> <data dir> <qtd> <out dir> first last
import fs from 'node:fs'
const [,, pkg, data, qtd, out, a, b] = process.argv
const { QvpEngine, wasmUrl } = await import(pkg + '/web/index.mjs')
const engine = await QvpEngine.init(new Uint8Array(fs.readFileSync(pkg + '/web/qvp_ffi.wasm')))
const taj = engine.loadTajweed(new Uint8Array(fs.readFileSync(qtd)))
const classes = taj.header.classes
fs.writeFileSync(out + '/header.json', JSON.stringify(taj.header, null, 1))
for (let n = +a; n <= +b; n++) {
  const id = String(n).padStart(3, '0')
  const page = engine.loadPage(new Uint8Array(fs.readFileSync(`${data}/${id}.qvp`)))
  if (!page) throw new Error('page ' + n)
  const own = page.nPaths
  if (!page.attachLetters(new Uint8Array(fs.readFileSync(`${data}/${id}.qvl`)))) throw new Error('letters ' + n)
  page.setDefaultColor('#000000')
  const spec = { viewportW: page.width || 345, viewportH: page.height || 550 }
  page.layout(spec)
  const plain = page.layoutDrawList()
  page.styleTajweed(taj)
  page.tick(0); page.tick(100000)
  const colors = page.colors(), drawn = page.layoutDrawList()
  const t = page.table
  const rec = i => { const w = t[i * 8 + 5]
    return { i, kind: page.pathKind(i), mark: page.pathMark(i), eo: page.pathEvenOdd(i) ? 1 : 0, word: w === 0xffffffff ? -1 : w, color: colors[i] >>> 0,
      ops: Array.from(page.ops.subarray(t[i * 8], t[i * 8] + t[i * 8 + 1])).join(''), pts: null, p0: t[i * 8 + 2] } }
  const ptsOf = r => { let k = 0; for (const c of r.ops) k += [1, 1, 2, 3, 0][+c]; return Array.from(page.pts.subarray(r.p0, r.p0 + k * 2), v => Math.round(v * 1000) / 1000) }
  const take = l => { const s = []; for (let k = 0; k < l.length; k += 2) s.push(l[k]); return s }
  const p1 = take(plain), p2 = take(drawn), all = new Set([...p1, ...p2])
  const paths = [...all].sort((x, y) => x - y).map(i => { const r = rec(i); r.pts = ptsOf(r); delete r.p0; return r })
  const words = page.words.map(w => [w.surah, w.ayah, w.word, w.line])
  const decos = (page.decorations || []).map(d => [d.decoration, d.surah, d.ayah, d.line, d.firstPath, d.nPaths, d.x0, d.y0, d.x1, d.y1])
  fs.writeFileSync(`${out}/${id}.json`, JSON.stringify({ page: n, w: page.width, h: page.height, own, plain: p1, drawn: p2, words, decos, paths }))
  page.free()
}
