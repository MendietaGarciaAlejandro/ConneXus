// Edge Function: getSimpleSecret
//
// Devuelve la clave simétrica (Base64) de un tema o conversación guardada en
// Supabase Vault. La llama SupabaseSecretosRepo.recuperarSecretoSimpleRpc().
//
// Petición:  POST { "name": "<idTema | idConversacion>" }   (usuario con sesión iniciada)
// Respuesta: 200 { "decrypted_secret": "<clave>" }
//            401 sin sesión · 404 si no existe la clave

import { clienteAdmin, cors, exigirUsuario, json, leerCampos } from "../_shared/comun.ts";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Método no permitido" }, 405);

  const admin = clienteAdmin();
  const sinPermiso = await exigirUsuario(req, admin);
  if (sinPermiso) return sinPermiso;

  const campos = await leerCampos(req, ["name"]);
  if (campos instanceof Response) return campos;

  const { data, error } = await admin.rpc("get_decrypted_secret_simple", { p_name: campos.name });
  if (error) return json({ error: error.message }, 500);
  if (data == null) return json({ error: "Clave no encontrada" }, 404);

  return json({ decrypted_secret: data });
});
