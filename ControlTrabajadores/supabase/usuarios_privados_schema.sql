-- Espacios privados por cuenta para Control de trabajadores.
-- Ejecutar una sola vez en Supabase > SQL Editor.
-- Es aditivo: no elimina ni modifica las tablas antiguas.

create table if not exists public.tareo_publicado_usuarios (
  user_id uuid primary key references auth.users(id) on delete cascade,
  payload jsonb not null default '{"workers":[],"groups":[],"attendance":[]}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.tareo_publicado_usuarios enable row level security;

drop policy if exists "Cada usuario lee sus propios tareos" on public.tareo_publicado_usuarios;
create policy "Cada usuario lee sus propios tareos"
on public.tareo_publicado_usuarios
for select to authenticated
using (user_id = auth.uid());

drop policy if exists "Cada usuario publica sus propios tareos" on public.tareo_publicado_usuarios;
create policy "Cada usuario publica sus propios tareos"
on public.tareo_publicado_usuarios
for insert to authenticated
with check (user_id = auth.uid());

drop policy if exists "Cada usuario actualiza sus propios tareos" on public.tareo_publicado_usuarios;
create policy "Cada usuario actualiza sus propios tareos"
on public.tareo_publicado_usuarios
for update to authenticated
using (user_id = auth.uid())
with check (user_id = auth.uid());

grant select, insert, update on public.tareo_publicado_usuarios to authenticated;

-- Copia los datos de cada espacio anterior al nuevo espacio de su propietario.
-- Las tablas y registros antiguos permanecen intactos.
insert into public.tareo_publicado_usuarios(user_id, payload, updated_at)
select c.owner_id, p.payload, p.updated_at
from public.companies c
join public.tareo_publicado_empresas p on p.company_id = c.id
on conflict (user_id) do nothing;

-- Compatibilidad: si el administrador antiguo solo tenía la tabla global,
-- copia ese registro únicamente a su propia cuenta.
insert into public.tareo_publicado_usuarios(user_id, payload, updated_at)
select u.id, old.payload, old.updated_at
from auth.users u
cross join public.tareo_publicado old
where u.email = 'admin@controltrabajadores.app'
  and old.id = 1
on conflict (user_id) do nothing;

-- Habilita realtime en la nueva tabla sin quitar las tablas antiguas.
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'tareo_publicado_usuarios'
  ) then
    alter publication supabase_realtime add table public.tareo_publicado_usuarios;
  end if;
end $$;
