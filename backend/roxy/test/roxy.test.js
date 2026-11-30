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
test('aplica el límite diario antes de gastar en OpenAI', async () => {
  const h = { 'x-roxy-key': 'acceso-de-prueba' };
  const realFetch = global.fetch;
  let upstream = 0;
  global.fetch = async () => { upstream++; throw new Error('sin red en pruebas'); };
  const a = await call('POST', h, { mode: 'speak', text: 'uno' });   // 1: llega a OpenAI (falla simulada)
  const b = await call('POST', h, { mode: 'speak', text: 'dos' });   // 2: igual
  const c = await call('POST', h, { mode: 'speak', text: 'tres' });  // 3: pasa el tope, no debe llamar a OpenAI
  global.fetch = realFetch;
  assert.strictEqual(a.code, 502);
  assert.strictEqual(b.code, 502);
  assert.strictEqual(c.code, 429);
  assert.strictEqual(upstream, 2);
});
