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

  // SUPABASE_URL y SUPABASE_SERVICE_ROLE_KEY los inyecta Supabase en el entorno
  // de la función; la clave service_role nunca sale del servidor.
  const admin = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  );

  const { data, error } = await admin.rpc("get_decrypted_secret_simple", { p_name: name });
  if (error) return json({ error: error.message }, 500);
  if (data == null) return json({ error: "Clave no encontrada" }, 404);

  return json({ decrypted_secret: data });
});
