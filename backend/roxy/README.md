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
