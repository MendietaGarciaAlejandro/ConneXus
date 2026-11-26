// Edge Function: getSimpleSecret
//
// Devuelve la clave simétrica (Base64) de un tema o conversación guardada
// en Supabase Vault. La llama SupabaseSecretosRepo.recuperarSecretoSimpleRpc().
//
// Petición:  POST { "name": "<idTema | idConversacion>" }
// Respuesta: 200 { "decrypted_secret": "<clave>" }
//            404 si no existe la clave
//
// Reconstruida para el revival: el código original solo quedó en una
// captura de la presentación del TFG.

import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const json = (body: unknown, status = 200) =>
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

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Método no permitido" }, 405);

  let name: unknown;
  try {
    ({ name } = await req.json());
  } catch {
    return json({ error: "JSON inválido" }, 400);
  }
  if (typeof name !== "string" || name.length === 0) {
    return json({ error: "Falta 'name'" }, 400);
  }

  // Supabase inyecta estas variables en el entorno de la función; la clave
  // secreta nunca sale del servidor.
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, claveSecreta());

  const { data, error } = await admin.rpc("get_decrypted_secret_simple", { p_name: name });
  if (error) return json({ error: error.message }, 500);
  if (data == null) return json({ error: "Clave no encontrada" }, 404);

  return json({ decrypted_secret: data });
});
