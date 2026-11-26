-- =====================================================================
-- ConneXus - Esquema base (versión entregada del TFG, junio 2025)
--
-- Reconstruido a partir de docs/bd/estructuraBD_ConneXus_original.sql
-- y de las capturas del Schema Visualizer de Supabase.
-- Respecto al original solo cambia el orden: las funciones se crean
-- antes que los triggers que las usan, para poder aplicarlo sobre una
-- base de datos vacía.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Usuarios
-- ---------------------------------------------------------------------
create table public.usuario (
  idunico       text not null,
  nombre        text not null,
  correo        text not null,
  aliaspublico  text null,
  aliasprivado  text null,
  activo        boolean null default true,
  descripcion   text null,
  contrasennia  text null,
  imagen_perfil text null,
  constraint usuario_pkey primary key (idunico),
  constraint usuario_correo_key unique (correo)
);

create table public.usuario_bloqueados (
  idusuario   text not null,
  idbloqueado text not null,
  constraint usuario_bloqueados_pkey primary key (idusuario, idbloqueado),
  constraint usuario_bloqueados_idbloqueado_fkey foreign key (idbloqueado) references public.usuario (idunico) on delete cascade,
  constraint usuario_bloqueados_idusuario_fkey  foreign key (idusuario)   references public.usuario (idunico) on delete cascade
);

create table public.usuario_contacto (
  idusuario  text not null,
  idcontacto text not null,
  constraint usuario_contactos_pkey primary key (idusuario, idcontacto),
  constraint usuario_contactos_idcontacto_fkey foreign key (idcontacto) references public.usuario (idunico) on delete cascade,
  constraint usuario_contactos_idusuario_fkey  foreign key (idusuario)  references public.usuario (idunico) on delete cascade
);

-- Tablas que aparecen en las capturas pero no en el .sql exportado.
-- El código del TFG no las usa todavía; se conservan porque
-- claves_usuario es la base para un E2EE real con claves públicas.
create table public.credenciales_usuario (
  id_usuario text not null,
  salt       text not null,
  hash       text not null,
  email_hash text not null,
  constraint credenciales_usuario_pkey primary key (id_usuario),
  constraint credenciales_usuario_id_usuario_fkey foreign key (id_usuario) references public.usuario (idunico) on delete cascade
);

create table public.claves_usuario (
  id_usuario      text not null,
  pubkey_msg_hex  text not null,
  pubkey_post_hex text not null,
  constraint claves_usuario_pkey primary key (id_usuario),
  constraint claves_usuario_id_usuario_fkey foreign key (id_usuario) references public.usuario (idunico) on delete cascade
);

-- ---------------------------------------------------------------------
-- Foro
-- ---------------------------------------------------------------------
create table public.tema (
  idtema text not null,
  nombre text not null,
  constraint tema_pkey primary key (idtema)
);

create table public.hilo (
  idhilo text not null,
  nombre text not null,
  idtema text null,
  constraint hilo_pkey primary key (idhilo),
  constraint hilo_idtema_fkey foreign key (idtema) references public.tema (idtema) on delete set null
);

create table public.post (
  idpost       text not null,
  content      text not null,
  fechapost    timestamp without time zone not null default now(),
  aliaspublico text null,
  idhilo       text null,
  idfirmante   text null,
  constraint post_pkey primary key (idpost),
  constraint post_idfirmante_fkey foreign key (idfirmante) references public.usuario (idunico) on delete set null,
  constraint post_idhilo_fkey     foreign key (idhilo)     references public.hilo (idhilo) on delete cascade
);

-- ---------------------------------------------------------------------
-- Chat
-- ---------------------------------------------------------------------
create table public.conversacion (
  id     text not null,
  nombre text null,
  constraint conversacion_pkey primary key (id)
);

create table public.conversaciones_usuario (
  idusuario      text not null,
  idconversacion text not null,
  last_read      timestamp without time zone null,
  unread_count   integer null default 0,
  constraint conversaciones_usuario_pkey primary key (idusuario, idconversacion),
  constraint conversaciones_usuario_idconversacion_fkey foreign key (idconversacion) references public.conversacion (id) on delete cascade,
  constraint conversaciones_usuario_idusuario_fkey      foreign key (idusuario)      references public.usuario (idunico) on delete cascade
);

create table public.mensaje (
  id             text not null,
  fechamensaje   timestamp without time zone not null default now(),
  content        text not null,
  idusuario      text null,
  idconversacion text null,
  imageurl       text null,
  constraint mensaje_pkey primary key (id),
  constraint mensaje_idconversacion_fkey foreign key (idconversacion) references public.conversacion (id) on delete cascade,
  constraint mensaje_idusuario_fkey      foreign key (idusuario)      references public.usuario (idunico) on delete set null
);

-- ---------------------------------------------------------------------
-- Soporte / pruebas
-- ---------------------------------------------------------------------
create table public.reporte (
  "idReporte"      text not null,
  "idUsuario"      text not null,
  motivo           text not null,
  fecha            timestamp without time zone not null default now(),
  resuelto         boolean not null default false,
  "respuestaAdmin" text null,
  constraint reporte_pkey primary key ("idReporte"),
  constraint "reporte_idUsuario_fkey" foreign key ("idUsuario") references public.usuario (idunico)
);

create table public.texto (
  id    bigint generated by default as identity not null,
  autor text not null,
  texto text not null,
  constraint texto_pkey primary key (id)
);

-- ---------------------------------------------------------------------
-- Funciones y triggers de mensajes no leídos
-- ---------------------------------------------------------------------
create or replace function public.increment_unread_count()
returns trigger
language plpgsql
as $$
begin
  -- Suma 1 a los no leídos de todos los participantes menos el autor
  update public.conversaciones_usuario
     set unread_count = unread_count + 1
   where idconversacion = new.idconversacion
     and idusuario     <> new.idusuario;
  return new;
end;
$$;

create trigger trg_increment_unread
after insert on public.mensaje
for each row
execute function public.increment_unread_count();

create or replace function public.count_unread(
  p_conversacion text,
  p_last_read    timestamp
) returns integer
language sql
as $$
  select count(*)::integer
    from public.mensaje
   where idconversacion = p_conversacion
     and fechamensaje    > p_last_read;
$$;

-- ---------------------------------------------------------------------
-- Claves simétricas de temas y conversaciones en Supabase Vault
-- ---------------------------------------------------------------------
create extension if not exists supabase_vault with schema vault;

create or replace function public.insert_secret_simple(
  p_name   text,
  p_secret text
)
returns void
language plpgsql
security definer
as $$
begin
  if current_setting('role') != 'service_role' then
    raise exception 'authentication required';
  end if;

  perform vault.create_secret(p_secret, p_name, '');
end;
$$;

create or replace function public.get_decrypted_secret_simple(
  p_name text
)
returns text
language sql
security definer
as $$
  select decrypted_secret
    from vault.decrypted_secrets
   where name = p_name
   limit 1;
$$;

-- ---------------------------------------------------------------------
-- Realtime: la app escucha inserciones en mensaje (ChatState) y en
-- post (HiloViewModel, NotificacionesState)
-- ---------------------------------------------------------------------
alter publication supabase_realtime add table public.mensaje;
alter publication supabase_realtime add table public.post;

-- ---------------------------------------------------------------------
-- Storage: bucket público para las imágenes del chat (ImagenUploader)
-- ---------------------------------------------------------------------
insert into storage.buckets (id, name, public)
values ('imageneschat', 'imageneschat', true)
on conflict (id) do nothing;
