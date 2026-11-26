-- =====================================================================
-- Revival: cerrar el acceso público a las claves de Vault
--
-- En la versión del TFG, get_decrypted_secret_simple era SECURITY
-- DEFINER y no comprobaba el rol, así que cualquiera con la anon key
-- podía leer todas las claves simétricas por /rest/v1/rpc.
-- A partir de aquí solo service_role (la Edge Function getSimpleSecret)
-- puede llamar a estas funciones.
-- =====================================================================

-- search_path fijo en las funciones SECURITY DEFINER
alter function public.insert_secret_simple(text, text)  set search_path = '';
alter function public.get_decrypted_secret_simple(text) set search_path = '';

-- Por defecto, Postgres da EXECUTE a PUBLIC (y por tanto a anon y authenticated)
revoke execute on function public.insert_secret_simple(text, text)  from public, anon, authenticated;
revoke execute on function public.get_decrypted_secret_simple(text) from public, anon, authenticated;

grant execute on function public.insert_secret_simple(text, text)  to service_role;
grant execute on function public.get_decrypted_secret_simple(text) to service_role;
