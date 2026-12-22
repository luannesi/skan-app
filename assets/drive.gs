// ScanCam: cópia no Google Drive. Este código roda na sua conta e só aceita pedidos com a chave abaixo.
const CHAVE = '__CHAVE__';

function doPost(e) {
  try {
    const p = JSON.parse(e.postData.contents);
    if (p.chave !== CHAVE) return resposta({ erro: 'chave' });
    if (p.acao === 'pastas') return resposta(pastas(p.pasta));
    if (p.acao === 'criar') return resposta(info(abrir(p.pasta).createFolder(p.nome)));
    if (p.acao === 'enviar') return resposta(enviar(p));
    return resposta({ erro: 'acao' });
  } catch (x) {
    return resposta({ erro: String(x && x.message || x) });
  }
}

function resposta(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
function abrir(id) { return id ? DriveApp.getFolderById(id) : DriveApp.getRootFolder(); }
function info(f) { return { id: f.getId(), nome: f.getName() }; }

function pastas(id) {
  const f = abrir(id), r = [], i = f.getFolders();
  while (i.hasNext() && r.length < 300) r.push(info(i.next()));
  r.sort((a, b) => a.nome.localeCompare(b.nome));
  return { atual: info(f), pastas: r };
}

// Grava na subpasta do dia. Se o arquivo já tinha sido enviado, a versão antiga vai para a lixeira do Drive.
function enviar(p) {
  const trava = LockService.getScriptLock();
  trava.waitLock(30000);
  try {
    const raiz = DriveApp.getFolderById(p.pasta);
    let destino = raiz;
    if (p.data) {
      const i = raiz.getFoldersByName(p.data);
      destino = i.hasNext() ? i.next() : raiz.createFolder(p.data);
    }
    const novo = destino.createFile(Utilities.newBlob(Utilities.base64Decode(p.dados), p.mime, p.nome));
    if (p.anterior) {
      try { DriveApp.getFileById(p.anterior).setTrashed(true); } catch (x) { console.log('anterior: ' + x); }
    }
    return { id: novo.getId() };
  } finally {
    trava.releaseLock();
  }
}
