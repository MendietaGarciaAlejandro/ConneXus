# Backend (Supabase)

Esquema de base de datos y Edge Functions de ConneXus, versionados como código.

```
supabase/
├── migrations/
│   ├── 20250615000000_esquema_tfg.sql      # Esquema tal como estaba al entregar el TFG
│   ├── 20261126000000_proteger_vault.sql   # Revival: cierra el acceso público a las claves
│   └── 20261126000100_keepalive.sql        # Revival: tabla heartbeat y RPC ping_keepalive
└── functions/
    └── getSimpleSecret/index.ts            # Devuelve la clave simétrica de un tema/conversación
```

En [`docs/bd/`](../docs/bd) están el `.sql` exportado del proyecto original y las capturas del esquema, que es de donde se ha reconstruido todo esto.

## Montar un proyecto nuevo

Hace falta la [CLI de Supabase](https://supabase.com/docs/guides/cli).

```bash
supabase login
supabase init                        # solo la primera vez; genera config.toml
supabase link --project-ref <ref-del-proyecto>
supabase db push                     # aplica las migraciones
supabase functions deploy getSimpleSecret
```

Para probar en local con Docker: `supabase start` y después `supabase db reset`.

## Qué usa la app

| Recurso | Dónde se usa |
|---|---|
| Tablas `usuario`, `usuario_contacto`, `usuario_bloqueados` | Perfil, contactos y bloqueos |
| Tablas `tema`, `hilo`, `post` | Foro |
| Tablas `conversacion`, `conversaciones_usuario`, `mensaje` | Chat individual y de grupo |
| Tabla `reporte` | Ayuda y panel de administración |
| Tabla `texto` | Pantallas de prueba |
| RPC `insert_secret_simple` | Guarda en Vault la clave AES al crear un tema o una conversación |
| Edge Function `getSimpleSecret` | Recupera esa clave para cifrar o descifrar |
| Realtime en `mensaje` y `post` | Notificaciones de mensajes y posts nuevos |
| Bucket `imageneschat` | Imágenes enviadas por el chat |

## Que no se pause ni se pierda

El latido, las copias cifradas y la reconstrucción desde cero están en [`ops/`](../ops/README.md).

## Pendiente

- Activar **RLS** en todas las tablas. Ahora mismo la app se conecta con la `service_role`, así que no se aplica ninguna política.
- Pasar el login a **Supabase Auth** en lugar de la tabla `usuario` con contraseña propia.
- Las claves en Vault permiten al servidor leer los mensajes. Para un E2EE real, cada cliente debe tener su par de claves (`claves_usuario`) y compartir la clave de cada chat cifrada con la clave pública de cada participante.
