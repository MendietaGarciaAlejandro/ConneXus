// Edge Function: insertSimpleSecret
//
// Guarda en Supabase Vault la clave simétrica (Base64) de un tema o una
// conversación nuevos. La llama SupabaseSecretosRepo.insertarSecretoSimpleConRpc().
// Sustituye a la llamada directa a la RPC insert_secret_simple que la app hacía
// con la service_role.
//
// Petición:  POST { "name": "<idTema | idConversacion>", "secret": "<clave>" }
// Respuesta: 201 { "ok": true }
//            401 sin sesión · 409 si ya existe una clave con ese nombre

import { clienteAdmin, cors, exigirUsuario, json, leerCampos } from "../_shared/comun.ts";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Método no permitido" }, 405);

  const admin = clienteAdmin();
  const sinPermiso = await exigirUsuario(req, admin);
  if (sinPermiso) return sinPermiso;

  const campos = await leerCampos(req, ["name", "secret"]);
  if (campos instanceof Response) return campos;

  const { error } = await admin.rpc("insert_secret_simple", {
    p_name: campos.name,
    p_secret: campos.secret,
  });
  if (error) {
    // 23505: unique_violation → ya hay una clave con ese nombre (no se sobrescribe)
    const status = error.code === "23505" ? 409 : 500;
    return json({ error: error.message }, status);
  }

  return json({ ok: true }, 201);
});
