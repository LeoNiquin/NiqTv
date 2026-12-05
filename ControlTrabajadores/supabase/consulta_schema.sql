-- Ejecutar una sola vez en Supabase > SQL Editor.
create table if not exists public.tareo_publicado (
  id integer primary key check (id = 1),
  payload jsonb not null default '{"workers":[],"attendance":[]}'::jsonb,
  updated_at timestamptz not null default now()
);
alter table public.tareo_publicado enable row level security;
drop policy if exists "Authenticated users can read published tareos" on public.tareo_publicado;
create policy "Authenticated users can read published tareos"
  on public.tareo_publicado for select to authenticated using (true);
-- Escritura restringida al usuario administrador de la aplicación original.
-- El correo de autenticación administrativo reservado será admin@controltrabajadores.app.
drop policy if exists "Only admin can publish tareos" on public.tareo_publicado;
create policy "Only admin can publish tareos"
  on public.tareo_publicado for all to authenticated
  using ((auth.jwt() ->> 'email') = 'admin@controltrabajadores.app')
  with check ((auth.jwt() ->> 'email') = 'admin@controltrabajadores.app');
grant select, insert, update, delete on public.tareo_publicado to authenticated;

-- Habilitar actualizaciones en tiempo real para la app de consulta.
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'tareo_publicado'
  ) then
    alter publication supabase_realtime add table public.tareo_publicado;
  end if;
end $$;
