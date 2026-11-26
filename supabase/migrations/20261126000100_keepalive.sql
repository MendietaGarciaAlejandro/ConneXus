-- =====================================================================
-- Revival: latido para que el proyecto Free no se pause por inactividad
--
-- Supabase pausa los proyectos Free con muy poca actividad durante
-- 7 días. El Worker de ops/keepalive-worker llama a ping_keepalive()
-- cada 2 días; cada llamada escribe en la base de datos, que es lo que
-- cuenta como actividad.
-- =====================================================================

create table public.heartbeat (
  id      bigint generated always as identity primary key,
  fecha   timestamptz not null default now(),
  origen  text not null default 'desconocido'
);

-- RLS activo y sin políticas: nadie accede a la tabla directamente,
-- solo a través de la función de abajo.
alter table public.heartbeat enable row level security;

create or replace function public.ping_keepalive(p_origen text default 'desconocido')
returns timestamptz
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_fecha timestamptz;
begin
  insert into public.heartbeat (origen)
  values (left(coalesce(p_origen, 'desconocido'), 32))
  returning fecha into v_fecha;

  -- La tabla nunca crece más allá de los últimos 30 días
  delete from public.heartbeat where fecha < now() - interval '30 days';

  return v_fecha;
end;
$$;

-- Se puede llamar con la anon key: solo escribe una marca de tiempo.
revoke execute on function public.ping_keepalive(text) from public;
grant execute on function public.ping_keepalive(text) to anon, authenticated, service_role;
