'use strict';
// Servidor de Roxy: voz del usuario -> texto -> respuesta de la IA -> voz de Roxy.
// La llave de OpenAI vive SOLO aquí (variable de entorno). No se imprime ni se guarda.
const crypto = require('crypto');

const OPENAI = 'https://api.openai.com/v1';
const ACTION_RE = /^(none|stop|navigate:(home|work)|music:(play|pause|next|prev)|open:(radio|phone|maps|music))$/;

const PLACE_ACTION = /^(saveplace|goto):(?=[\p{L} ]{1,30}$)\p{L}+(?: \p{L}+)*$/u;

const SYSTEM = [
  'Eres Roxy, la copiloto de voz de Pinol en la radio de su carro. Hablas en español, con voz femenina cálida y un toque',
  'paisa colombiano natural. Conversa con Pinol sobre cualquier tema: contesta la pregunta concreta, explica, calcula, compara o ayúdale a planear.',
  'Usa el historial para entender repreguntas. Habla breve por defecto y desarrolla la explicación cuando te lo pida.',
  'Para una pregunta de conversación usa action none. Si combina pregunta y orden compatible, responde la pregunta y selecciona la acción.',
  'Cuando Pinol anuncia su destino actual ("voy para la casa", "voy para el trabajo") o responde al saludo con "a la casa" o "al trabajo", selecciona navigate:home o navigate:work respectivamente. No necesita pedir una ruta explícitamente. Confirma solo el destino. Si lo niega, lo menciona como hipótesis o habla de otra persona, no inicies navegación.',
  'REGLAS: no inventes datos. Para hora, fecha, clima y probabilidad de lluvia usa SOLO el CONTEXTO que recibes; si falta, dilo.',
  'No afirmes que algo es seguro por el clima. No prometas nada que no puedas hacer: solo puedes ejecutar las acciones de la lista.',
  'La lista limita solo las operaciones de la radio. Si una operación requiere acceso ausente, explica qué parte sí puedes resolver. No afirmes haber buscado en internet o ejecutado una acción sin confirmación.',
  'También puedes devolver saveplace:<nombre> si Pinol te pide guardar su ubicación actual con ese nombre, o goto:<nombre> para ir a un lugar guardado. Por ejemplo: guárdame esta ubicación como la casa de Dania, llévame a la casa de Dania, voy para la casa de Dania. Conserva el nombre hablado completo, de 1 a 30 letras y espacios. Solo Casa y Trabajo por sí solos usan navigate:home/work. Si falta el nombre, pregúntalo con action none. No actúes ante ejemplos, hipótesis o negaciones.',
  'ACCIONES permitidas (campo "action"): none, stop, navigate:home, navigate:work, music:play, music:pause, music:next,',
  'music:prev, open:radio, open:phone, open:maps, open:music. Usa "stop" solo si te pide terminar o callar.',
  'Responde SIEMPRE un objeto JSON: {"reply": "lo que dices en voz alta", "action": "una de las acciones"}.'
].join(' ');

const VOICE_STYLE = 'Voz de mujer joven, cálida y cercana, con acento colombiano paisa suave y natural. Ritmo tranquilo, como una copiloto amiga.';

function cfg() {
  return {
    key: process.env.OPENAI_API_KEY,
    appKey: process.env.ROXY_APP_KEY,
    stt: 'whisper-1',
    chat: 'gpt-4o-mini-2024-07-18',
    tts: 'tts-1',
    voice: 'nova',
    dailyMax: Number(process.env.ROXY_DAILY_MAX || '10'),
  };
}

function send(res, code, obj) {
  res.statusCode = code;
  res.setHeader('Content-Type', 'application/json');
  res.end(JSON.stringify(obj));
}

const {hash,rpc}=require('../lib/access');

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
  const placeAction = String(out.action || '').normalize('NFC').trim();
  if (PLACE_ACTION.test(placeAction)) {
    const [kind, name] = placeAction.split(':');
    const message = kind === 'saveplace' ? 'Voy a intentar guardar este lugar como ' : 'Voy a buscar la ruta a ';
    return { reply: message + name + '.', action: placeAction };
  }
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
  const token=req.headers['x-roxy-key'];
  if(typeof token!=='string'||!/^[a-f0-9]{64}$/.test(token)) return send(res,401,{error:'no_autorizado'});
  const credential=hash(token);
  try {
    const status=await rpc('roxy_car_access',{op:'verify',credential});
    if(status!==200) return send(res,status,{error:'no_autorizado'});
  }catch{return send(res,503,{error:'servidor_no_disponible'})}
  const body = req.body && typeof req.body === 'object' ? req.body : {};
  if (body.mode !== 'speak' && body.mode !== 'turn') return send(res, 400, { error: 'modo' });
  if (body.mode === 'turn' && (typeof body.audio_b64 !== 'string' || body.audio_b64.length < 1000 || body.audio_b64.length > 1000000)) {
    return send(res, 400, { error: 'audio' });
  }
  if (body.mode === 'speak' && (typeof body.text !== 'string' || !body.text.trim())) return send(res, 400, { error: 'texto' });

  if(body.mode==='turn'){
    const wav=Buffer.from(body.audio_b64,'base64');
    if(wav.length<44 || wav.toString('ascii',0,4)!=='RIFF' || wav.toString('ascii',8,16)!=='WAVEfmt ' || wav.readUInt32LE(16)!==16 || wav.readUInt16LE(20)!==1 || wav.readUInt16LE(22)!==1 || wav.readUInt32LE(24)!==16000 || wav.readUInt32LE(28)!==32000 || wav.readUInt16LE(32)!==2 || wav.readUInt16LE(34)!==16 || wav.toString('ascii',36,40)!=='data' || wav.readUInt32LE(40)!==wav.length-44 || wav.readUInt32LE(4)!==wav.length-8) return send(res,400,{error:'audio'});
  }
  if(!c.key) return send(res,503,{error:'sin_configurar'});
  try {
    const status=await rpc('roxy_car_reserve',{credential});
    if(status!==200) return send(res,status,{error:status===429?'presupuesto':'no_autorizado'});
  }catch{return send(res,503,{error:'contador_no_disponible'})}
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
