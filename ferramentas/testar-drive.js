// Uso: node ferramentas/testar-drive.js  (simula o Google Drive e confere o script)
const fs = require('fs'), vm = require('vm'), assert = require('assert');
let seq = 0; const arqs = {};
class Pasta { constructor(n) { this.n = n; this.id = 'p' + ++seq; this.p = []; this.a = []; arqs[this.id] = this; } getId() { return this.id; } getName() { return this.n; } it(l) { let i = 0; return { hasNext: () => i < l.length, next: () => l[i++] }; } getFolders() { return this.it(this.p); } getFoldersByName(n) { return this.it(this.p.filter(x => x.n === n)); } createFolder(n) { const f = new Pasta(n); this.p.push(f); return f; } createFile(b) { const f = { id: 'a' + ++seq, b, lixo: false, getId() { return this.id; }, setTrashed(v) { this.lixo = v; } }; arqs[f.id] = f; this.a.push(f); return f; } }
const raiz = new Pasta('Meu Drive');
const ctx = vm.createContext({ console, DriveApp: { getRootFolder: () => raiz, getFolderById: i => { if (!arqs[i]) throw new Error('não existe'); return arqs[i]; }, getFileById: i => { if (!arqs[i]) throw new Error('não existe'); return arqs[i]; } }, LockService: { getScriptLock: () => ({ waitLock() {}, releaseLock() {} }) }, Utilities: { base64Decode: s => Buffer.from(s, 'base64'), newBlob: (d, m, n) => ({ d, m, n }) }, ContentService: { MimeType: { JSON: 1 }, createTextOutput: t => ({ setMimeType: () => t }) } });
vm.runInContext(fs.readFileSync(__dirname + '/../app/src/main/assets/script-drive.gs', 'utf8').replace('__CHAVE__', 'k1'), ctx);
const pedir = o => JSON.parse(ctx.doPost({ postData: { contents: JSON.stringify(o) } }));
assert.equal(pedir({ chave: 'errada', acao: 'pastas' }).erro, 'chave');
const nova = pedir({ chave: 'k1', acao: 'criar', pasta: '', nome: 'Skan' }); assert.equal(pedir({ chave: 'k1', acao: 'pastas', pasta: '' }).pastas[0].nome, 'Skan');
const env = (nome, data, anterior) => pedir({ chave: 'k1', acao: 'enviar', pasta: nova.id, data, nome, mime: 'application/pdf', anterior, dados: Buffer.from('conteúdo ' + nome).toString('base64') });
const a = env('A.pdf', '2026-12-22', ''), b = env('B.pdf', '2026-12-22', ''), c = env('A2.pdf', '2026-12-22', a.id); env('C.pdf', '2026-12-23', 'inexistente');
const p = arqs[nova.id]; assert.deepEqual(p.p.map(x => x.n), ['2026-12-22', '2026-12-23']); assert.equal(p.p[0].a.length, 3); assert(arqs[a.id].lixo && !arqs[b.id].lixo && !arqs[c.id].lixo); assert.equal(arqs[b.id].b.d.toString(), 'conteúdo B.pdf');
assert(pedir({ chave: 'k1', acao: 'enviar', pasta: 'nada', dados: '' }).erro); console.log('SCRIPT DO DRIVE OK');
