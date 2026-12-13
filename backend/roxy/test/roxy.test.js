'use strict';
const test = require('node:test');
const assert = require('node:assert');

process.env.OPENAI_API_KEY = 'clave-de-prueba';
process.env.ROXY_DB_URL = 'https://db.invalid';
process.env.ROXY_DB_PUBLIC = 'publica-de-prueba';
process.env.ROXY_DB_SECRET = 'secreta-de-prueba';
delete process.env.ROXY_SEARCH;
const handler = require('../api/roxy.js');

const TOKEN = 'a'.repeat(64);
const H = { 'x-roxy-key': TOKEN };

function call(method, headers, body) {
  return new Promise((resolve) => {
    const res = { headers: {}, setHeader(k, v) { this.headers[k] = v; }, end(t) { resolve({ code: this.statusCode, body: JSON.parse(t) }); } };
    handler({ method, headers, body }, res);
  });
}

// WAV válido: 16 kHz, mono, 16 bits.
function wavB64(seconds = 1) {
  const data = Buffer.alloc(32000 * seconds, 1);
  const h = Buffer.alloc(44);
  h.write('RIFF', 0); h.writeUInt32LE(36 + data.length, 4); h.write('WAVEfmt ', 8);
  h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(1, 22);
  h.writeUInt32LE(16000, 24); h.writeUInt32LE(32000, 28); h.writeUInt16LE(2, 32); h.writeUInt16LE(16, 34);
  h.write('data', 36); h.writeUInt32LE(data.length, 40);
  return Buffer.concat([h, data]).toString('base64');
}

// Falsifica la base y OpenAI. Anota qué se llamó, sin red ni gasto.
function fake(opts = {}) {
  const log = { rpc: [], openai: [] };
  const original = global.fetch;
  const rpcStatus = Object.assign({ roxy_car_access: 200, roxy_car_reserve: 200, roxy_car_reserve_more: 200 }, opts.rpc);
  const chat = opts.chat || [{ reply: 'Hola, Pinol.', action: 'none' }];
  let chatN = 0;
  global.fetch = async (url, init) => {
    url = String(url);
    if (url.startsWith('https://db.invalid/rest/v1/rpc/')) {
      const name = url.split('/').pop();
      log.rpc.push({ name, params: JSON.parse(init.body) });
      return { ok: true, json: async () => rpcStatus[name] };
    }
    log.openai.push(url.replace('https://api.openai.com/v1', ''));
    if (url.endsWith('/audio/transcriptions')) return { ok: true, json: async () => ({ text: opts.heard || 'hola roxy' }) };
    if (url.endsWith('/chat/completions')) {
      const out = chat[Math.min(chatN++, chat.length - 1)];
      log.lastChat = JSON.parse(init.body);
      return { ok: true, json: async () => ({ choices: [{ message: { content: JSON.stringify(out) } }] }) };
    }
    if (url.endsWith('/audio/speech')) {
      const b = JSON.parse(init.body);
      log.speech = (log.speech || []).concat(b.model);
      if (opts.ttsFailModel && b.model === opts.ttsFailModel) return { ok: false, status: 404 };
      return { ok: true, arrayBuffer: async () => Buffer.from('mp3').buffer.slice(0, 3) };
    }
    if (url.endsWith('/realtime/client_secrets')) {
      log.mint = JSON.parse(init.body);
      if (opts.mintFails) return { ok: false, status: 400, text: async () => '{"error":"x"}' };
      return { ok: true, json: async () => ({ value: 'ek_prueba_1234567890', expires_at: 1796240000 }) };
    }
    if (url.endsWith('/responses')) {
      const sb = JSON.parse(init.body);
      log.searchTries = (log.searchTries || []).concat(sb.model + '|' + sb.tools[0].type);
      if (opts.searchFails) return { ok: false, status: 500 };
      if ((opts.searchReject || []).includes(sb.model + '|' + sb.tools[0].type)) return { ok: false, status: 400, text: async () => '{"error":{"message":"tool not supported"}}' };
      return { ok: true, json: async () => ({ output_text: opts.searchText || 'El dólar está a 36,6 córdobas.' }) };
    }
    throw new Error('llamada inesperada: ' + url);
  };
  return { log, restore: () => { global.fetch = original; delete process.env.ROXY_SEARCH; delete process.env.ROXY_REALTIME; delete process.env.OPENAI_TTS_MODEL; } };
}

test('rechaza métodos que no son POST', async () => {
  assert.strictEqual((await call('GET', {}, {})).code, 405);
});
test('rechaza sin clave o con clave mal formada, sin tocar nada', async () => {
  const f = fake();
  try {
    assert.strictEqual((await call('POST', {}, { mode: 'speak', text: 'hola' })).code, 401);
    assert.strictEqual((await call('POST', { 'x-roxy-key': 'otra' }, { mode: 'speak', text: 'hola' })).code, 401);
    assert.strictEqual(f.log.rpc.length, 0);
    assert.strictEqual(f.log.openai.length, 0);
  } finally { f.restore(); }
});
test('radio no reconocida: 401 y no gasta', async () => {
  const f = fake({ rpc: { roxy_car_access: 401 } });
  try {
    assert.strictEqual((await call('POST', H, { mode: 'speak', text: 'hola' })).code, 401);
    assert.strictEqual(f.log.openai.length, 0);
  } finally { f.restore(); }
});
test('rechaza modo desconocido y audio malo', async () => {
  const f = fake();
  try {
    assert.strictEqual((await call('POST', H, { mode: 'x' })).code, 400);
    assert.strictEqual((await call('POST', H, { mode: 'turn', audio_b64: 'abc' })).code, 400);
    assert.strictEqual((await call('POST', H, { mode: 'turn', audio_b64: 'a'.repeat(1000001) })).code, 400);
    assert.strictEqual((await call('POST', H, { mode: 'turn', audio_b64: 'A'.repeat(2000) })).code, 400);
    assert.strictEqual(f.log.openai.length, 0);
  } finally { f.restore(); }
});
test('sin presupuesto (429) no llama a OpenAI', async () => {
  const f = fake({ rpc: { roxy_car_reserve: 429 } });
  try {
    const r = await call('POST', H, { mode: 'speak', text: 'hola' });
    assert.strictEqual(r.code, 429);
    assert.strictEqual(r.body.error, 'presupuesto');
    assert.strictEqual(f.log.openai.length, 0);
  } finally { f.restore(); }
});
test('base caída: 503 y no llama a OpenAI', async () => {
  const original = global.fetch;
  global.fetch = async (url) => { if (String(url).startsWith('https://db.invalid')) return { ok: false }; throw new Error('inesperado'); };
  try {
    assert.strictEqual((await call('POST', H, { mode: 'speak', text: 'hola' })).code, 503);
  } finally { global.fetch = original; }
});
test('modo speak devuelve audio', async () => {
  const f = fake();
  try {
    const r = await call('POST', H, { mode: 'speak', text: 'hola' });
    assert.strictEqual(r.code, 200);
    assert.ok(r.body.audio_b64.length > 0);
  } finally { f.restore(); }
});
test('turno normal: respuesta de amiga, acción none y una sola reserva', async () => {
  const f = fake({ chat: [{ reply: 'Qué bueno oírte, ¿cómo te fue hoy?', action: 'none' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.code, 200);
    assert.strictEqual(r.body.reply, 'Qué bueno oírte, ¿cómo te fue hoy?');
    assert.strictEqual(r.body.action, 'none');
    assert.strictEqual(f.log.rpc.filter(x => x.name === 'roxy_car_reserve').length, 1);
    assert.strictEqual(f.log.rpc.filter(x => x.name === 'roxy_car_reserve_more').length, 0);
  } finally { f.restore(); }
});
test('el prompt es de amiga, tutea y permite llamar', async () => {
  const f = fake();
  try {
    await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    const sys = f.log.lastChat.messages[0].content;
    assert.match(sys, /amiga/);
    assert.match(sys, /Tutea/);
    assert.match(sys, /call:<nombre>/);
    assert.doesNotMatch(sys, /copiloto de voz/);
  } finally { f.restore(); }
});
test('llamar a un contacto: acción call con nombre válido', async () => {
  const f = fake({ chat: [{ reply: 'x', action: 'call:Dania' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.body.action, 'call:Dania');
    assert.match(r.body.reply, /llamar a Dania/);
  } finally { f.restore(); }
});
test('acciones inválidas o con símbolos se descartan', async () => {
  for (const bad of ['call:Dania; rm -rf', 'call:', 'format:disk', 'call:' + 'a'.repeat(31), 'open:bancos']) {
    const f = fake({ chat: [{ reply: 'ok', action: bad }] });
    try {
      const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
      assert.strictEqual(r.body.action, 'none', bad);
    } finally { f.restore(); }
  }
});
test('guardar lugar e ir a un lugar siguen funcionando', async () => {
  let f = fake({ chat: [{ reply: 'x', action: 'saveplace:casa de Dania' }] });
  try { assert.strictEqual((await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} })).body.action, 'saveplace:casa de Dania'); } finally { f.restore(); }
  f = fake({ chat: [{ reply: 'x', action: 'goto:casa de Dania' }] });
  try { assert.strictEqual((await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} })).body.action, 'goto:casa de Dania'); } finally { f.restore(); }
});
test('búsqueda apagada: no busca, no reserva extra, responde con calidez', async () => {
  const f = fake({ chat: [{ reply: '', action: 'none', search: 'precio del dólar hoy' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.code, 200);
    assert.strictEqual(r.body.action, 'none');
    assert.ok(!f.log.openai.includes('/responses'));
    assert.strictEqual(f.log.rpc.filter(x => x.name === 'roxy_car_reserve_more').length, 0);
  } finally { f.restore(); }
});
test('búsqueda encendida: reserva extra, busca y responde con el resultado', async () => {
  process.env.ROXY_SEARCH = 'on';
  const f = fake({ chat: [{ reply: '', action: 'none', search: 'precio del dólar hoy' }, { reply: 'Está a 36,6 córdobas.', action: 'call:Dania' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.body.reply, 'Está a 36,6 córdobas.');
    assert.strictEqual(r.body.action, 'none', 'lo que viene de la web nunca dispara acciones');
    const more = f.log.rpc.filter(x => x.name === 'roxy_car_reserve_more');
    assert.strictEqual(more.length, 1);
    assert.strictEqual(more[0].params.cents, 3);
    assert.ok(f.log.openai.includes('/responses'));
    assert.match(f.log.lastChat.messages.map(m => m.content).join('\n'), /RESULTADOS DE BÚSQUEDA/);
  } finally { f.restore(); }
});
test('búsqueda encendida pero sin presupuesto extra: no busca', async () => {
  process.env.ROXY_SEARCH = 'on';
  const f = fake({ rpc: { roxy_car_reserve_more: 429 }, chat: [{ reply: '', action: 'none', search: 'noticias' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.code, 200);
    assert.ok(!f.log.openai.includes('/responses'));
  } finally { f.restore(); }
});
test('si la búsqueda falla, Roxy sigue viva y no inventa', async () => {
  process.env.ROXY_SEARCH = 'on';
  const f = fake({ searchFails: true, chat: [{ reply: '', action: 'none', search: 'noticias' }] });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(r.code, 200);
    assert.match(r.body.reply, /no logro buscar/);
  } finally { f.restore(); }
});
test('voz nueva configurada que no existe: cae a tts-1 en vez de quedar muda', async () => {
  process.env.OPENAI_TTS_MODEL = 'gpt-4o-mini-tts';
  const f = fake({ ttsFailModel: 'gpt-4o-mini-tts' });
  try {
    const r = await call('POST', H, { mode: 'speak', text: 'hola' });
    assert.strictEqual(r.code, 200);
    assert.deepStrictEqual(f.log.speech, ['gpt-4o-mini-tts', 'tts-1']);
  } finally { f.restore(); }
});
test('si OpenAI falla responde 502 sin colgarse', async () => {
  const original = global.fetch;
  global.fetch = async (url) => {
    if (String(url).startsWith('https://db.invalid/')) return { ok: true, json: async () => 200 };
    return { ok: false, status: 500 };
  };
  try {
    assert.strictEqual((await call('POST', H, { mode: 'speak', text: 'hola' })).code, 502);
  } finally { global.fetch = original; }
});

test('si OpenAI rechaza la herramienta de búsqueda, prueba la siguiente combinación y responde', async () => {
  process.env.ROXY_SEARCH = 'on';
  const f = fake({
    searchReject: ['gpt-4o-mini|web_search'],
    chat: [{ reply: '', action: 'none', search: 'precio del dólar hoy' }, { reply: 'Está a 36,6 córdobas.', action: 'none' }],
  });
  try {
    const out = await call('POST', H, { mode: 'turn', audio_b64: wavB64(), history: [], context: {} });
    assert.strictEqual(out.code, 200);
    assert.deepStrictEqual(f.log.searchTries, ['gpt-4o-mini|web_search', 'gpt-4o-mini|web_search_preview']);
    assert.match(out.body.reply, /36,6/);
  } finally { f.restore(); }
});

test('llave temporal: apagada por defecto', async () => {
  const f = fake();
  try {
    const r = await call('POST', H, { mode: 'realtime_token', context: {} });
    assert.strictEqual(r.code, 404);
    assert.strictEqual(f.log.mint, undefined);
  } finally { f.restore(); }
});
test('llave temporal: reserva presupuesto, entrega solo la llave temporal y la sesión lleva persona y contexto', async () => {
  process.env.ROXY_REALTIME = 'on';
  const f = fake();
  try {
    const r = await call('POST', H, { mode: 'realtime_token', context: { hora: '12:30' } });
    assert.strictEqual(r.code, 200);
    assert.strictEqual(r.body.secret, 'ek_prueba_1234567890');
    assert.ok(!JSON.stringify(r.body).includes('clave-de-prueba'), 'la llave real nunca sale');
    const more = f.log.rpc.filter(x => x.name === 'roxy_car_reserve_more');
    assert.strictEqual(more.length, 1);
    assert.strictEqual(more[0].params.cents, 6);
    assert.strictEqual(f.log.mint.session.type, 'realtime');
    assert.strictEqual(f.log.mint.expires_after.seconds, 120);
    assert.match(f.log.mint.session.instructions, /Roxy/);
    assert.match(f.log.mint.session.instructions, /12:30/);
  } finally { f.restore(); }
});
test('llave temporal: sin presupuesto no se entrega nada', async () => {
  process.env.ROXY_REALTIME = 'on';
  const f = fake({ rpc: { roxy_car_reserve_more: 429 } });
  try {
    const r = await call('POST', H, { mode: 'realtime_token', context: {} });
    assert.strictEqual(r.code, 429);
    assert.strictEqual(f.log.mint, undefined);
  } finally { f.restore(); }
});
test('llave temporal: si OpenAI la rechaza responde 502 sin filtrar detalles', async () => {
  process.env.ROXY_REALTIME = 'on';
  const f = fake({ mintFails: true });
  try {
    const r = await call('POST', H, { mode: 'realtime_token', context: {} });
    assert.strictEqual(r.code, 502);
    assert.deepStrictEqual(r.body, { error: 'servicio' });
  } finally { f.restore(); }
});

test('historial: guarda lo entendido, la respuesta y el nivel de audio, sin guardar el audio', async () => {
  const f = fake({ rpc: { roxy_car_log: 200 }, heard: 'llama a mi casa' });
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(1) });
    assert.strictEqual(r.code, 200);
    const e = f.log.rpc.find(x => x.name === 'roxy_car_log').params.entry;
    assert.strictEqual(e.heard, 'llama a mi casa');
    assert.strictEqual(e.reply, 'Hola, Pinol.');
    assert.strictEqual(e.outcome, 'ok');
    assert.strictEqual(e.audio_seconds, 1);
    assert.ok(e.audio_level < 0);
    assert.ok(!JSON.stringify(e).includes('UklGR'));
  } finally { f.restore(); }
});

test('historial: si falla el guardado, Roxy responde igual', async () => {
  const f = fake({});
  try {
    const r = await call('POST', H, { mode: 'turn', audio_b64: wavB64(1) });
    assert.strictEqual(r.code, 200);
    assert.strictEqual(r.body.reply, 'Hola, Pinol.');
  } finally { f.restore(); }
});
