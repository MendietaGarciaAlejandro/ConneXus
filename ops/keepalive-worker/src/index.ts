// Cloudflare Worker que mantiene despierto el proyecto Supabase de ConneXus.
//
// Cada 2 días (ver wrangler.toml) llama a la RPC public.ping_keepalive, que
// escribe una fila en public.heartbeat. Eso cuenta como actividad real de la
// base de datos y evita que Supabase pause el proyecto Free.

interface Env {
  SUPABASE_URL: string;             // https://<ref>.supabase.co  (variable en wrangler.toml)
  SUPABASE_PUBLISHABLE_KEY: string; // secreto: npx wrangler secret put SUPABASE_PUBLISHABLE_KEY
}

async function ping(env: Env): Promise<string> {
  const res = await fetch(`${env.SUPABASE_URL}/rest/v1/rpc/ping_keepalive`, {
    method: "POST",
    headers: {
      // Las claves sb_publishable_... no son JWT: van solo en "apikey",
      // nunca en "Authorization: Bearer".
      apikey: env.SUPABASE_PUBLISHABLE_KEY,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ p_origen: "cloudflare-worker" }),
  });

  const body = await res.text();
  if (!res.ok) {
    // Al lanzar el error, la ejecución sale como fallida en el panel de Cloudflare
    throw new Error(`ping_keepalive respondió ${res.status}: ${body}`);
  }
  return body;
}

export default {
  async scheduled(_controller: ScheduledController, env: Env, ctx: ExecutionContext) {
    ctx.waitUntil(
      ping(env).then((fecha) => console.log(`Latido registrado: ${fecha}`)),
    );
  },
} satisfies ExportedHandler<Env>;
