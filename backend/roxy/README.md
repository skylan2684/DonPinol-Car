# Servidor de Roxy

Una sola función (`api/roxy.js`) para Vercel. Recibe la voz de Pinol desde la radio, la pasa a texto,
le pide la respuesta a la IA y devuelve la voz de Roxy. **La llave de OpenAI vive solo aquí.**

## Qué hace falta (lo hace Work con la autorización de Pinol)
1. Crear un proyecto en Vercel con la carpeta `backend/roxy` como raíz.
2. Poner estas variables de entorno (valores reales solo en Vercel, nunca en GitHub ni en el Buzón):
   - `OPENAI_API_KEY`: la llave de un proyecto de OpenAI **con límite de gasto mensual** (ver abajo).
   - `ROXY_APP_KEY`: una clave larga inventada, la misma que lleva la radio.
3. (Obligatorio) Crear en Supabase el contador diario y poner `SUPABASE_URL` y `SUPABASE_SERVICE_KEY`.
4. Anotar la dirección final (`https://…/api/roxy`) y guardarla en los secretos de GitHub de DonPinol-Car como
   `ROXY_URL` (opcional: la APK ya trae la dirección pública). La APK NO lleva ninguna clave: cada radio se empareja con un código de un solo uso (`POST /api/pair`) y guarda su token cifrado en el Android Keystore.

## Límites de gasto (de más fuerte a más débil)
1. **Límite mensual en OpenAI** (Settings → Limits del proyecto): activar la opción de límite estricto (Enforce a hard limit), no solo alertas. Puede haber un pequeño desfase de facturación.
2. `ROXY_DAILY_MAX` (10 por defecto, rango 1–30): se aplica antes de llamar a OpenAI, con contador compartido obligatorio en Supabase. Si el contador no está disponible, se rechaza la solicitud sin gasto. Este límite de peticiones no equivale a un límite monetario.
3. Tamaños: audio máximo ~23 s, respuesta máxima 200 tokens, historial máximo 12 mensajes, texto de voz máximo 600 letras.

## Contador diario en Supabase (SQL)
```sql
create table if not exists roxy_usage(day date primary key, n int not null default 0);
alter table roxy_usage enable row level security;
create or replace function roxy_bump(p_day date) returns int
language plpgsql security definer as $$
declare v int;
begin
  insert into roxy_usage(day, n) values (p_day, 1)
  on conflict (day) do update set n = roxy_usage.n + 1
  returning n into v;
  return v;
end $$;
revoke all on function roxy_bump(date) from public, anon, authenticated;
```

## Modelos y voz
Se pueden cambiar sin tocar código con `OPENAI_STT_MODEL`, `OPENAI_CHAT_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_TTS_VOICE`.
Los valores por defecto (`gpt-4o-mini-transcribe`, `gpt-4o-mini`, `gpt-4o-mini-tts`, voz `coral`) **no se han probado
contra la cuenta real**: hay que verificar que existan y su costo antes de activar. El acento paisa se pide en las
instrucciones de voz, pero ningún modelo lo garantiza.

## Contrato
`POST /api/roxy` con la cabecera `x-roxy-key`.
- `{ "mode": "speak", "text": "…" }` → `{ "audio_b64": "<mp3>" }`
- `{ "mode": "turn", "audio_b64": "<wav 16 kHz>", "history": [{role, text}], "context": {…} }`
  → `{ "user": "…", "reply": "…", "action": "none|stop|navigate:home|navigate:work|music:play|music:pause|music:next|music:prev|open:radio|open:phone|open:maps|open:music", "audio_b64": "<mp3>" }`

Códigos: 401 clave mala, 429 límite diario, 502 falla de OpenAI, 503 sin configurar.

## Pruebas
`npm test` (sin red y sin gastar).
