'use strict';
const test = require('node:test');
const assert = require('node:assert');

process.env.OPENAI_API_KEY = 'clave-de-prueba';
process.env.ROXY_APP_KEY = 'acceso-de-prueba';
process.env.ROXY_DAILY_MAX = '2';
const handler = require('../api/roxy.js');

function call(method, headers, body) {
  return new Promise((resolve) => {
    const res = { headers: {}, setHeader(k, v) { this.headers[k] = v; }, end(t) { resolve({ code: this.statusCode, body: JSON.parse(t) }); } };
    handler({ method, headers, body }, res);
  });
}

test('rechaza métodos que no son POST', async () => {
  assert.strictEqual((await call('GET', {}, {})).code, 405);
});
test('rechaza sin clave de acceso', async () => {
  assert.strictEqual((await call('POST', {}, { mode: 'speak', text: 'hola' })).code, 401);
});
test('rechaza clave equivocada', async () => {
  assert.strictEqual((await call('POST', { 'x-roxy-key': 'otra' }, { mode: 'speak', text: 'hola' })).code, 401);
});
test('rechaza modo desconocido', async () => {
  assert.strictEqual((await call('POST', { 'x-roxy-key': 'acceso-de-prueba' }, { mode: 'x' })).code, 400);
});
test('rechaza audio vacío o demasiado grande', async () => {
  const h = { 'x-roxy-key': 'acceso-de-prueba' };
  assert.strictEqual((await call('POST', h, { mode: 'turn', audio_b64: 'abc' })).code, 400);
  assert.strictEqual((await call('POST', h, { mode: 'turn', audio_b64: 'a'.repeat(1000001) })).code, 400);
});
test('sin contador compartido no llama a OpenAI', async () => {
  delete process.env.SUPABASE_URL;
  delete process.env.SUPABASE_SERVICE_KEY;
  const original = global.fetch;
  let calls = 0;
  global.fetch = async () => { calls++; throw new Error('unexpected'); };
  try {
    const a = await call('POST', {'x-roxy-key':'acceso-de-prueba'}, {mode:'speak',text:'hola'});
    assert.strictEqual(a.code,503);
    assert.strictEqual(calls,0);
  } finally { global.fetch = original; }
});
test('aplica el límite diario antes de gastar en OpenAI', async () => {
  process.env.SUPABASE_URL = 'https://example.invalid';
  process.env.SUPABASE_SERVICE_KEY = 'test-only';
  const h = { 'x-roxy-key': 'acceso-de-prueba' };
  const original = global.fetch;
  let count = 0, upstream = 0;
  global.fetch = async url => {
    if (String(url).startsWith('https://example.invalid/')) return {ok:true,json:async()=>++count};
    upstream++;
    throw new Error('sin red en pruebas');
  };
  try {
    assert.strictEqual((await call('POST',h,{mode:'speak',text:'uno'})).code,502);
    assert.strictEqual((await call('POST',h,{mode:'speak',text:'dos'})).code,502);
    assert.strictEqual((await call('POST',h,{mode:'speak',text:'tres'})).code,429);
    assert.strictEqual(upstream,2);
    global.fetch = async url => { if (String(url).startsWith('https://example.invalid/')) return {ok:false}; upstream++; throw new Error('unexpected'); };
    assert.strictEqual((await call('POST',h,{mode:'speak',text:'cuatro'})).code,503);
    assert.strictEqual(upstream,2);
  } finally { global.fetch = original; delete process.env.SUPABASE_URL; delete process.env.SUPABASE_SERVICE_KEY; }
});
