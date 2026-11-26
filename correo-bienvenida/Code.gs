const WEB_CLIENT_ID = '558068861371-dpf1nfne1seb3cprbdqh4koae4t3lj4v.apps.googleusercontent.com';

function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    const claims = verifyIdToken_(body.idToken);
    if (!claims) return json_({ ok: false, error: 'token_invalido' });

    const props = PropertiesService.getScriptProperties();
    const sentKey = 'welcomed_' + claims.sub;

    const lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      if (props.getProperty(sentKey)) return json_({ ok: true, alreadySent: true });

      const name = claims.given_name || claims.name || claims.email.split('@')[0];
      MailApp.sendEmail({
        to: claims.email,
        subject: '🐢 ¡Bienvenido a TempoRaptor, ' + name + '!',
        htmlBody: buildHtml_(name, claims.email),
        body: buildPlain_(name, claims.email),
        name: 'TempoRaptor IoT'
      });
      props.setProperty(sentKey, new Date().toISOString());
    } finally {
      lock.releaseLock();
    }
    return json_({ ok: true, alreadySent: false });
  } catch (err) {
    return json_({ ok: false, error: 'error_interno' });
  }
}

function verifyIdToken_(idToken) {
  if (!idToken || typeof idToken !== 'string') return null;
  const res = UrlFetchApp.fetch(
    'https://oauth2.googleapis.com/tokeninfo?id_token=' + encodeURIComponent(idToken),
    { muteHttpExceptions: true }
  );
  if (res.getResponseCode() !== 200) return null;
  const c = JSON.parse(res.getContentText());
  const issOk = c.iss === 'https://accounts.google.com' || c.iss === 'accounts.google.com';
  const verified = c.email_verified === true || c.email_verified === 'true';
  const notExpired = Number(c.exp) * 1000 > Date.now();
  if (!issOk || c.aud !== WEB_CLIENT_ID || !verified || !notExpired || !c.email || !c.sub) return null;
  return c;
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function esc_(s) {
  return String(s).replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
}

function buildPlain_(name, email) {
  return [
    '¡Hola, ' + name + '! 👋',
    '',
    'Te damos la bienvenida a TempoRaptor, tu plataforma de monitoreo y cuidado inteligente para terrarios y reptiles.',
    'Tu cuenta de Google (' + email + ') quedó vinculada correctamente.',
    '',
    'Lo que puedes hacer ahora:',
    '• Monitorear en tiempo real la temperatura, la humedad del aire y la humedad de la tierra.',
    '• Registrar a tu reptil y definir sus rangos mínimos y máximos ideales.',
    '• Consultar la Guía de Especies con parámetros recomendados.',
    '• Recibir alertas en el móvil y en el buzzer de tu WeMos D1 si algo sale de rango.',
    '',
    '¡Gracias por confiar en TempoRaptor para el bienestar de tu mascota! 🦎',
    'El equipo de TempoRaptor IoT 🌿'
  ].join('\n');
}

function buildHtml_(name, email) {
  const n = esc_(name);
  const m = esc_(email);
  const feature = (icon, bg, title, text) =>
    '<tr><td style="padding:8px 0;">' +
      '<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#1C3026;border:1px solid #2A4739;border-radius:14px;">' +
        '<tr>' +
          '<td width="56" align="center" valign="middle" style="padding:14px 0 14px 14px;">' +
            '<div style="width:42px;height:42px;line-height:42px;border-radius:21px;background:' + bg + ';font-size:22px;text-align:center;">' + icon + '</div>' +
          '</td>' +
          '<td style="padding:14px 16px;font-family:Arial,Helvetica,sans-serif;">' +
            '<div style="color:#ECFDF5;font-size:15px;font-weight:bold;">' + title + '</div>' +
            '<div style="color:#A7C4B5;font-size:13px;line-height:19px;margin-top:3px;">' + text + '</div>' +
          '</td>' +
        '</tr>' +
      '</table>' +
    '</td></tr>';

  return '' +
  '<!DOCTYPE html><html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>' +
  '<body style="margin:0;padding:0;background:#0B1410;">' +
  '<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#0B1410;">' +
  '<tr><td align="center" style="padding:28px 12px;">' +
    '<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:560px;background:#13221B;border:1px solid #2A4739;border-radius:20px;overflow:hidden;">' +

      '<tr><td align="center" style="background:#0D3B26;background-image:linear-gradient(135deg,#0D3B26,#1E5B3A);padding:34px 24px 28px;">' +
        '<div style="width:84px;height:84px;line-height:84px;border-radius:42px;border:3px solid #10B981;background:#13221B;font-size:44px;text-align:center;margin:0 auto;">🐢</div>' +
        '<div style="font-family:Arial,Helvetica,sans-serif;color:#FFFFFF;font-size:28px;font-weight:900;margin-top:14px;letter-spacing:.5px;">TempoRaptor</div>' +
        '<div style="font-family:Arial,Helvetica,sans-serif;color:#34D399;font-size:13px;margin-top:4px;">Gestión inteligente de terrarios &amp; reptiles en tiempo real</div>' +
      '</td></tr>' +

      '<tr><td style="padding:28px 28px 8px;font-family:Arial,Helvetica,sans-serif;">' +
        '<div style="color:#ECFDF5;font-size:22px;font-weight:bold;">¡Hola, ' + n + '! 👋</div>' +
        '<p style="color:#C8DDD2;font-size:15px;line-height:23px;margin:12px 0 0;">' +
          'Te damos la más cordial bienvenida a <b style="color:#34D399;">TempoRaptor</b>, tu plataforma de monitoreo y cuidado inteligente para terrarios y reptiles.' +
        '</p>' +
        '<div style="margin-top:16px;padding:12px 14px;background:rgba(16,185,129,0.10);border-left:4px solid #10B981;border-radius:8px;color:#A7F3D0;font-size:13px;">' +
          '✅ Tu cuenta de Google <b>' + m + '</b> quedó vinculada correctamente.' +
        '</div>' +
      '</td></tr>' +

      '<tr><td style="padding:20px 28px 4px;">' +
        '<table role="presentation" width="100%" cellpadding="0" cellspacing="0"><tr>' +
          '<td width="33%" align="center" style="padding:4px;"><div style="background:#1C3026;border-radius:12px;padding:12px 4px;font-family:Arial,Helvetica,sans-serif;"><div style="font-size:20px;">🌡️</div><div style="color:#EA580C;font-size:12px;font-weight:bold;margin-top:4px;">Temperatura</div></div></td>' +
          '<td width="33%" align="center" style="padding:4px;"><div style="background:#1C3026;border-radius:12px;padding:12px 4px;font-family:Arial,Helvetica,sans-serif;"><div style="font-size:20px;">💧</div><div style="color:#06B6D4;font-size:12px;font-weight:bold;margin-top:4px;">Humedad aire</div></div></td>' +
          '<td width="33%" align="center" style="padding:4px;"><div style="background:#1C3026;border-radius:12px;padding:12px 4px;font-family:Arial,Helvetica,sans-serif;"><div style="font-size:20px;">🌱</div><div style="color:#F59E0B;font-size:12px;font-weight:bold;margin-top:4px;">Humedad tierra</div></div></td>' +
        '</tr></table>' +
      '</td></tr>' +

      '<tr><td style="padding:16px 28px 4px;font-family:Arial,Helvetica,sans-serif;">' +
        '<div style="color:#34D399;font-size:13px;font-weight:bold;letter-spacing:1px;text-transform:uppercase;">¿Qué puedes hacer ahora?</div>' +
      '</td></tr>' +
      '<tr><td style="padding:4px 28px 8px;"><table role="presentation" width="100%" cellpadding="0" cellspacing="0">' +
        feature('📡', 'rgba(16,185,129,0.15)', 'Monitoreo en tiempo real', 'Temperatura del aire, humedad ambiental y humedad del sustrato desde tu WeMos D1.') +
        feature('🦎', 'rgba(52,211,153,0.15)', 'Tu reptil, a tu medida', 'Registra a tu mascota y define sus límites mínimos y máximos ideales.') +
        feature('📖', 'rgba(251,191,36,0.15)', 'Guía de Especies', 'Parámetros recomendados para los reptiles más comunes, listos para aplicar.') +
        feature('🔔', 'rgba(239,68,68,0.15)', 'Alertas al instante', 'Notificaciones en el móvil y aviso en el buzzer si algún valor sale de rango.') +
      '</table></td></tr>' +

      '<tr><td style="padding:16px 28px 26px;font-family:Arial,Helvetica,sans-serif;">' +
        '<div style="background:#0D3B26;border:1px solid #1E5B3A;border-radius:14px;padding:16px;">' +
          '<div style="color:#FBBF24;font-size:14px;font-weight:bold;">🚀 Tu primer paso</div>' +
          '<div style="color:#C8DDD2;font-size:13px;line-height:20px;margin-top:6px;">' +
            'Abre la app, ve a la pestaña <b style="color:#ECFDF5;">Terrario</b> y agrega a tu reptil (o elige uno en <b style="color:#ECFDF5;">Especies</b>) para empezar a cuidarlo.' +
          '</div>' +
        '</div>' +
      '</td></tr>' +

      '<tr><td align="center" style="background:#0B1410;padding:20px 24px;border-top:1px solid #2A4739;font-family:Arial,Helvetica,sans-serif;">' +
        '<div style="color:#ECFDF5;font-size:14px;">¡Gracias por confiar en TempoRaptor para el bienestar de tu mascota! 🦎</div>' +
        '<div style="color:#10B981;font-size:13px;font-weight:bold;margin-top:6px;">El equipo de TempoRaptor IoT 🌿🐢</div>' +
        '<div style="color:#5E7D6D;font-size:11px;margin-top:12px;">Recibiste este correo porque creaste una cuenta en TempoRaptor con ' + m + '.</div>' +
      '</td></tr>' +

    '</table>' +
  '</td></tr></table></body></html>';
}

function enviarPruebaAMiCorreo() {
  const me = Session.getActiveUser().getEmail();
  MailApp.sendEmail({
    to: me,
    subject: '🐢 [Prueba] ¡Bienvenido a TempoRaptor!',
    htmlBody: buildHtml_('Cuidador', me),
    body: buildPlain_('Cuidador', me),
    name: 'TempoRaptor IoT'
  });
}
