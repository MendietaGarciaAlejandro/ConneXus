// Utilidades compartidas por las Edge Functions de ConneXus.

import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";

export const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...cors, "Content-Type": "application/json" },
  });

// Clave secreta nueva (sb_secret_..., en el JSON SUPABASE_SECRET_KEYS) y, si no
// existe, la service_role antigua, que Supabase retira a finales de 2026.
function claveSecreta(): string {
  const nuevas = Deno.env.get("SUPABASE_SECRET_KEYS");
  if (nuevas) {
    const claves = JSON.parse(nuevas) as Record<string, string>;
    const clave = claves["default"] ?? Object.values(claves)[0];
    if (clave) return clave;
  }
  const antigua = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (antigua) return antigua;
  throw new Error("No hay clave secreta en el entorno de la función");
}

/** Cliente con la clave secreta. Nunca sale del servidor. */
export function clienteAdmin(): SupabaseClient {
  return createClient(Deno.env.get("SUPABASE_URL")!, claveSecreta(), {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

/**
 * Exige un usuario con sesión iniciada: el JWT de Supabase Auth en
 * "Authorization: Bearer ...". Devuelve una Response de error si no lo hay.
 *
 * (verify_jwt está desactivado en config.toml porque no es compatible con
 * las claves nuevas; la comprobación se hace aquí.)
 */
export async function exigirUsuario(req: Request, admin: SupabaseClient): Promise<Response | null> {
  const token = req.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
  if (!token || token.startsWith("sb_")) {
    return json({ error: "Hace falta iniciar sesión" }, 401);
  }
  const { data, error } = await admin.auth.getUser(token);
  if (error || !data.user) {
    return json({ error: "Sesión no válida" }, 401);
  }
  return null;
}

/** Lee el cuerpo JSON y comprueba que los campos pedidos son strings no vacíos. */
export async function leerCampos<K extends string>(
  req: Request,
  campos: K[],
): Promise<Record<K, string> | Response> {
  let cuerpo: Record<string, unknown>;
  try {
    cuerpo = await req.json();
  } catch {
    return json({ error: "JSON inválido" }, 400);
  }
  for (const campo of campos) {
    const valor = cuerpo[campo];
    if (typeof valor !== "string" || valor.length === 0) {
      return json({ error: `Falta '${campo}'` }, 400);
    }
  }
  return cuerpo as Record<K, string>;
}
