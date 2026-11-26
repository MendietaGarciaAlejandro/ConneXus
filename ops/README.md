# Mantenimiento desatendido del backend

La primera versión de ConneXus murió porque el proyecto Supabase (plan Free) se pausó por inactividad y acabó borrándose. El esquema solo existía dentro de Supabase. Para que no vuelva a pasar hay tres capas independientes:

| Capa | Qué hace | Dónde |
|---|---|---|
| **1. Latido** | Escribe en la base de datos cada 2 días para que Supabase no la pause | [`keepalive-worker/`](keepalive-worker) (Cloudflare Workers) |
| **2. Copia de seguridad** | Cada 3 días vuelca la base de datos, la cifra y la guarda en un repo privado. Es también un segundo latido | [`backups/`](backups), que se copia a un repo privado `connexus-backups` |
| **3. Reconstrucción** | Si el proyecto desaparece igualmente: migraciones, función y restauración | [`../supabase/`](../supabase) + [`backups/restaurar.sh`](backups/restaurar.sh) |

Si falla una capa, las otras siguen funcionando. Pueden fallar dos latidos seguidos del Worker y una copia sin que el proyecto llegue a pausarse.

---

## 1. Latido con Cloudflare Workers

Los Cron Triggers de Workers son gratis y, a diferencia de GitHub Actions en repos públicos, no se desactivan tras 60 días sin actividad.

```bash
cd ops/keepalive-worker
npm install
# En wrangler.toml, pon la URL del proyecto en SUPABASE_URL
npx wrangler login
npx wrangler secret put SUPABASE_ANON_KEY   # la anon key (pública), NUNCA la service_role
npm run deploy
```

Para probarlo en local: `npm run probar` y en otra terminal `curl "http://localhost:8787/__scheduled?cron=0+6+*/2+*+*"`.
Para comprobar que funciona en producción: en Supabase → Table Editor → `heartbeat` debería aparecer una fila nueva cada 2 días. Los logs están en Cloudflare → Workers → connexus-keepalive → Logs.

## 2. Copia de seguridad cifrada

1. Crea en GitHub un repo **privado** vacío, `connexus-backups`.
2. Copia ahí el contenido de [`backups/`](backups): `.github/workflows/copia.yml` y `restaurar.sh`.
3. En ese repo, ve a **Settings → Secrets and variables → Actions** y crea:
   - `SUPABASE_DB_URL`: en Supabase → **Connect** → *Session pooler* (los runners de GitHub no tienen IPv6, así que la conexión directa no sirve).
   - `BACKUP_PASSPHRASE`: una contraseña larga. **Guárdala en tu gestor de contraseñas**: sin ella las copias no sirven de nada.
4. En **Actions → Copia de seguridad → Run workflow**, lánzala una vez a mano para comprobar que funciona.

Si una ejecución falla, GitHub te avisa por correo, y eso sirve de alarma.

**Qué incluye:** roles, esquema, datos y las claves de Vault en claro. Sin esas claves, los temas y mensajes cifrados no se pueden leer en un proyecto nuevo, porque Vault cifra con una clave interna de cada proyecto. Por eso la copia va cifrada y en un repo privado.

**Qué no incluye:** los archivos del bucket `imageneschat` (Storage). Si llegan a importar, se puede añadir otro paso que los descargue.

## 3. Reconstruir el proyecto desde cero

1. Crea un proyecto Supabase nuevo.
2. Restaura la última copia (en una máquina con `gpg` y `psql`):
   ```bash
   export DB_URL='postgresql://...'     # Session pooler del proyecto nuevo
   ./restaurar.sh copia/connexus.tar.gz.gpg
   ```
   Si no hay copia, `supabase db push` crea al menos el esquema vacío a partir de las migraciones.
3. `supabase functions deploy getSimpleSecret`
4. Actualiza la URL y la anon key en la app, en el Worker (`SUPABASE_URL`, `SUPABASE_ANON_KEY`) y la cadena de conexión en `connexus-backups`.
