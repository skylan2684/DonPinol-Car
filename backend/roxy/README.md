# Servidor de Roxy

Las fuentes de producción de `roxy-donpinol-car` corresponden al despliegue `dpl_BHC7oYn7vj1vYLVtQrRj7vTb65qw`. Vercel las enumera bajo `src/`. Aquí, `backend/roxy/` es la raíz equivalente.

| Archivo | SHA-1 de los bytes desplegados |
| --- | --- |
| api/roxy.js | efa8237988213eb88fb32c35d2f5fcfbe1803211 |
| api/pair.js | b8995552a892d011693b24d0296a16d7e626c84e |
| lib/access.js | 5d461dd7df9eb344d46841c8ce4fd4d6d4e5e8a1 |
| package.json | 8883fdcae1424453347b912048e7855d122e0bce |

Variables de entorno referenciadas por las fuentes

- `OPENAI_API_KEY`
- `ROXY_DAILY_MAX`
- `ROXY_APP_KEY`
- `ROXY_DB_URL`
- `ROXY_DB_PUBLIC`
- `ROXY_DB_SECRET`

El listado de fuentes del despliegue contiene únicamente los cuatro archivos de la tabla. El directorio `test/` y `vercel.json` proceden de la versión anterior del repositorio. La prueba heredada se ejecuta con `node --test` y requiere adaptación al emparejamiento actual. El alta de credenciales se gestiona fuera de GitHub.


## Versión «Roxy amiga» (propuesta de Iris, 02-12-2026) — NO desplegada todavía

Esta rama cambia solo `api/roxy.js` y `test/roxy.test.js`. `api/pair.js` y `lib/access.js` quedan idénticos a producción.

Qué cambia:
- Personalidad de amiga y compañera de viaje (tutea, humor, sin frases de asistente). Respuestas cortas si el carro va a más de 5 km/h; conversación de 2 a 4 frases si está parado.
- Permite la acción `call:<nombre>` (la app ya sabe llamar a contactos).
- Búsqueda web **apagada por defecto**: se enciende con `ROXY_SEARCH=on`. Reserva presupuesto extra con `roxy_car_reserve_more` (ver abajo); si esa función no existe o no hay presupuesto, Roxy dice con calidez que no pudo buscar. Lo que viene de la web nunca dispara acciones.
- Modelos configurables por variable (`OPENAI_CHAT_MODEL`, `OPENAI_STT_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_TTS_VOICE`); por defecto quedan los mismos de hoy. Si se configura una voz nueva que no existe en la cuenta, cae a `tts-1`.
- Pruebas reescritas para el emparejamiento actual (18 pruebas, sin red ni gasto): `npm test`.

Ojo: `ROXY_DAILY_MAX` ya no hace nada en producción. El tope real es el presupuesto mensual de la base (`roxy_car.budgets`, 500 centavos al mes) y cada turno reserva centavos en `roxy_car_reserve`.

Variables nuevas opcionales: `ROXY_SEARCH`, `OPENAI_SEARCH_MODEL`, `OPENAI_SEARCH_TOOL`, `ROXY_SEARCH_CENTS` (por defecto 3), `OPENAI_CHAT_MODEL`, `OPENAI_STT_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_TTS_VOICE`.
