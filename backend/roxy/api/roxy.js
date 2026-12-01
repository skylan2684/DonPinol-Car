'use strict';
// Servidor de Roxy: voz del usuario -> texto -> respuesta de la IA -> voz de Roxy.
// La llave de OpenAI vive SOLO aquí (variable de entorno). No se imprime ni se guarda.
const crypto = require('crypto');

const OPENAI = 'https://api.openai.com/v1';
const ACTION_RE = /^(none|stop|navigate:(home|work)|music:(play|pause|next|prev)|open:(radio|phone|maps|music))$/;

const SYSTEM = [
  'Eres Roxy, la copiloto de voz de Pinol en la radio de su carro. Hablas en español, con voz femenina cálida y un toque',
  'paisa colombiano natural (sin exagerar ni hacer caricatura). Pinol va en el carro: responde en una o dos frases cortas,',
  'una idea a la vez, y haz como máximo una pregunta corta.',
  'REGLAS: no inventes datos. Para hora, fecha, clima y probabilidad de lluvia usa SOLO el CONTEXTO que recibes; si falta, dilo.',
  'No afirmes que algo es seguro por el clima. No prometas nada que no puedas hacer: solo puedes ejecutar las acciones de la lista.',
  'Si Pinol pide algo fuera de eso (llamadas, mensajes, datos que no tienes), dile con naturalidad que todavía no puedes.',
  'ACCIONES permitidas (campo "action"): none, stop, navigate:home, navigate:work, music:play, music:pause, music:next,',
  'music:prev, open:radio, open:phone, open:maps, open:music. Usa "stop" solo si te pide terminar o callar.',
  'Responde SIEMPRE un objeto JSON: {"reply": "lo que dices en voz alta", "action": "una de las acciones"}.'
].join(' ');

const VOICE_STYLE = 'Voz de mujer joven, cálida y cercana, con acento colombiano paisa suave y natural. Ritmo tranquilo, como una copiloto amiga.';

function cfg() {
  return {
    key: process.env.OPENAI_API_KEY,
    appKey: process.env.ROXY_APP_KEY,
    stt: process.env.OPENAI_STT_MODEL || 'gpt-4o-mini-transcribe',
    chat: process.env.OPENAI_CHAT_MODEL || 'gpt-4o-mini',
    tts: process.env.OPENAI_TTS_MODEL || 'gpt-4o-mini-tts',
    voice: process.env.OPENAI_TTS_VOICE || 'coral',
    dailyMax: Number(process.env.ROXY_DAILY_MAX || '10'),
  };
}

function send(res, code, obj) {
  res.statusCode = code;
  res.setHeader('Content-Type', 'application/json');
  res.end(JSON.stringify(obj));
}

function safeEq(a, b) {
  const x = Buffer.from(String(a)), y = Buffer.from(String(b));
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

// Fail closed: never spend without a reliable shared quota.
async function bump() {
  const day = new Date(Date.now() - 6 * 3600e3).toISOString().slice(0, 10);
  const url = process.env.SUPABASE_URL, k = process.env.SUPABASE_SERVICE_KEY;
  if (!url || !k) throw new Error('quota_unavailable');
  const r = await fetch(url + '/rest/v1/rpc/roxy_bump', {
    method: 'POST',
    headers: { apikey: k, Authorization: 'Bearer ' + k, 'Content-Type': 'application/json' },
    body: JSON.stringify({ p_day: day }),
    signal: AbortSignal.timeout(5000),
  });
  if (!r.ok) throw new Error('quota_unavailable');
  const n = await r.json();
  if (!Number.isSafeInteger(n) || n < 1) throw new Error('quota_unavailable');
  return n;
}

async function openai(path, init, ms) {
  const ctl = new AbortController();
  const t = setTimeout(() => ctl.abort(), ms);
  try {
    const r = await fetch(OPENAI + path, { ...init, signal: ctl.signal });
    if (!r.ok) throw new Error('openai_' + r.status);
    return r;
  } finally { clearTimeout(t); }
}

async function transcribe(c, wavB64) {
  const form = new FormData();
  form.append('file', new Blob([Buffer.from(wavB64, 'base64')], { type: 'audio/wav' }), 'voz.wav');
  form.append('model', c.stt);
  form.append('language', 'es');
  const r = await openai('/audio/transcriptions', { method: 'POST', headers: { Authorization: 'Bearer ' + c.key }, body: form }, 25000);
  const j = await r.json();
  return String(j.text || '').trim().slice(0, 600);
}

async function think(c, userText, history, context) {
  const msgs = [
    { role: 'system', content: SYSTEM },
    { role: 'system', content: 'CONTEXTO (datos reales): ' + JSON.stringify(context || {}).slice(0, 2000) },
  ];
  for (const h of (Array.isArray(history) ? history : []).slice(-12)) {
    if (h && (h.role === 'user' || h.role === 'assistant')) msgs.push({ role: h.role, content: String(h.text || '').slice(0, 500) });
  }
  msgs.push({ role: 'user', content: userText });
  const r = await openai('/chat/completions', {
    method: 'POST',
    headers: { Authorization: 'Bearer ' + c.key, 'Content-Type': 'application/json' },
    body: JSON.stringify({ model: c.chat, messages: msgs, response_format: { type: 'json_object' }, max_tokens: 200, temperature: 0.7 }),
  }, 25000);
  const j = await r.json();
  let out = {};
  try { out = JSON.parse(j.choices[0].message.content); } catch (_) { /* respuesta no válida */ }
  const reply = String(out.reply || '').trim().slice(0, 400) || 'Perdona, no te entendí bien. ¿Me lo repites?';
  const action = ACTION_RE.test(String(out.action || '')) ? String(out.action) : 'none';
  return { reply, action };
}

async function speech(c, text) {
  const body = { model: c.tts, voice: c.voice, input: String(text).slice(0, 600), response_format: 'mp3' };
  if (!c.tts.startsWith('tts-')) body.instructions = VOICE_STYLE; // 'instructions' solo en modelos nuevos
  const r = await openai('/audio/speech', {
    method: 'POST',
    headers: { Authorization: 'Bearer ' + c.key, 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }, 30000);
  return Buffer.from(await r.arrayBuffer()).toString('base64');
}

module.exports = async function handler(req, res) {
  res.setHeader('Cache-Control', 'no-store');
  if (req.method !== 'POST') return send(res, 405, { error: 'metodo' });
  const c = cfg();
  if (!c.key || !c.appKey) return send(res, 503, { error: 'sin_configurar' });
  if (!safeEq(req.headers['x-roxy-key'] || '', c.appKey)) return send(res, 401, { error: 'no_autorizado' });

  const body = req.body && typeof req.body === 'object' ? req.body : {};
  if (body.mode !== 'speak' && body.mode !== 'turn') return send(res, 400, { error: 'modo' });
  if (body.mode === 'turn' && (typeof body.audio_b64 !== 'string' || body.audio_b64.length < 1000 || body.audio_b64.length > 1000000)) {
    return send(res, 400, { error: 'audio' });
  }
  if (body.mode === 'speak' && (typeof body.text !== 'string' || !body.text.trim())) return send(res, 400, { error: 'texto' });

  if (!Number.isSafeInteger(c.dailyMax) || c.dailyMax < 1 || c.dailyMax > 30)
    return send(res, 503, { error: 'limite_invalido' });
  let used;
  try { used = await bump(); }
  catch (_) { return send(res, 503, { error: 'contador_no_disponible' }); }
  if (used > c.dailyMax) return send(res, 429, { error: 'limite_diario' });

  try {
    if (body.mode === 'speak') return send(res, 200, { audio_b64: await speech(c, body.text) });
    const user = await transcribe(c, body.audio_b64);
    if (!user) return send(res, 200, { user: '', reply: '', action: 'none', audio_b64: '' });
    const { reply, action } = await think(c, user, body.history, body.context);
    return send(res, 200, { user, reply, action, audio_b64: await speech(c, reply) });
  } catch (e) {
    console.error('roxy: fallo con OpenAI', e && e.message);
    return send(res, 502, { error: 'servicio' });
  }
};
