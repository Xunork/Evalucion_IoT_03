const HOJA = 'Lecturas';
const ENCABEZADOS = ['fecha_hora', 'placa_boot', 'secuencia', 'temperatura_c',
                     'humedad_aire_pct', 'humedad_tierra_pct', 'alarma', 'recibido'];

function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    const datos = body.datos;
    const firma = String(body.sig || '').toLowerCase();
    if (typeof datos !== 'string' || !firmaValida_(datos, firma)) {
      return json_({ ok: false, error: 'firma' });
    }

    const lote = JSON.parse(datos);
    const filas = Array.isArray(lote.filas) ? lote.filas : [];
    if (filas.length === 0 || filas.length > 500) return json_({ ok: false, error: 'tamano' });

    const lock = LockService.getScriptLock();
    lock.waitLock(20000);
    try {
      const cache = CacheService.getScriptCache();
      if (lote.lote && cache.get('lote_' + lote.lote)) {
        return json_({ ok: true, duplicado: true, recibidas: 0 });
      }

      const hoja = obtenerHoja_();
      const existentes = clavesExistentes_(hoja);
      const ahora = new Date();
      const nuevas = [];
      filas.forEach(function (f) {
        const clave = String(f[1]) + ':' + String(f[2]);
        if (existentes[clave]) return;
        existentes[clave] = true;
        nuevas.push([new Date(Number(f[0])), String(f[1]), Number(f[2]), Number(f[3]),
                     Number(f[4]), Number(f[5]), Number(f[6]), ahora]);
      });
      if (nuevas.length) {
        hoja.getRange(hoja.getLastRow() + 1, 1, nuevas.length, ENCABEZADOS.length).setValues(nuevas);
      }
      if (lote.lote) cache.put('lote_' + lote.lote, '1', 21600);
      return json_({ ok: true, recibidas: nuevas.length });
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return json_({ ok: false, error: 'error_interno' });
  }
}

function firmaValida_(datos, firma) {
  const claveHex = PropertiesService.getScriptProperties().getProperty('SYNC_KEY') || '';
  if (!/^[0-9a-fA-F]{64}$/.test(claveHex) || !/^[0-9a-f]{64}$/.test(firma)) return false;
  const clave = hexABytes_(claveHex);
  const mensaje = Utilities.newBlob(datos).getBytes();
  const esperado = Utilities.computeHmacSha256Signature(mensaje, clave)
    .map(function (b) { return ('0' + (b & 0xff).toString(16)).slice(-2); }).join('');
  let dif = 0;
  for (let i = 0; i < 64; i++) dif |= esperado.charCodeAt(i) ^ firma.charCodeAt(i);
  return dif === 0;
}

function hexABytes_(hex) {
  const out = [];
  for (let i = 0; i < hex.length; i += 2) {
    let v = parseInt(hex.substr(i, 2), 16);
    if (v > 127) v -= 256;
    out.push(v);
  }
  return out;
}

function obtenerHoja_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let hoja = ss.getSheetByName(HOJA);
  if (!hoja) {
    hoja = ss.insertSheet(HOJA);
    hoja.appendRow(ENCABEZADOS);
    hoja.setFrozenRows(1);
  }
  return hoja;
}

function clavesExistentes_(hoja) {
  const n = hoja.getLastRow() - 1;
  const mapa = {};
  if (n <= 0) return mapa;
  const desde = Math.max(2, hoja.getLastRow() - 5000);
  const valores = hoja.getRange(desde, 2, hoja.getLastRow() - desde + 1, 2).getValues();
  valores.forEach(function (r) { mapa[String(r[0]) + ':' + String(r[1])] = true; });
  return mapa;
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
