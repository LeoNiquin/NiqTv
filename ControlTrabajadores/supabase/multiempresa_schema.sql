-- Multiempresa para Control de trabajadores.
-- Ejecutar en Supabase > SQL Editor. Conserva la tabla anterior y migra el tareo
-- del administrador temporal a su nuevo espacio cuando este inicia por primera vez.

create extension if not exists pgcrypto;

create table if not exists public.companies (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null unique references auth.users(id) on delete cascade,
  name text not null default 'Mi empresa',
  invite_code text not null unique,
  created_at timestamptz not null default now()
);

create table if not exists public.company_members (
  user_id uuid primary key references auth.users(id) on delete cascade,
  company_id uuid not null references public.companies(id) on delete cascade,
  role text not null default 'worker' check (role in ('admin','worker')),
  joined_at timestamptz not null default now()
);

create table if not exists public.tareo_publicado_empresas (
  company_id uuid primary key references public.companies(id) on delete cascade,
  payload jsonb not null default '{"workers":[],"groups":[],"attendance":[]}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.companies enable row level security;
alter table public.company_members enable row level security;
alter table public.tareo_publicado_empresas enable row level security;

drop policy if exists "Members can read their company" on public.companies;
create policy "Members can read their company" on public.companies
for select to authenticated using (
  exists (select 1 from public.company_members m
          where m.company_id = companies.id and m.user_id = auth.uid())
);

drop policy if exists "Users can read their own membership" on public.company_members;
create policy "Users can read their own membership" on public.company_members
for select to authenticated using (user_id = auth.uid());

drop policy if exists "Members can read only their company's tareos" on public.tareo_publicado_empresas;
create policy "Members can read only their company's tareos" on public.tareo_publicado_empresas
for select to authenticated using (
  exists (select 1 from public.company_members m
          where m.company_id = tareo_publicado_empresas.company_id
            and m.user_id = auth.uid())
);

drop policy if exists "Only company admins can publish tareos" on public.tareo_publicado_empresas;
create policy "Only company admins can publish tareos" on public.tareo_publicado_empresas
for all to authenticated
using (exists (select 1 from public.company_members m
               where m.company_id = tareo_publicado_empresas.company_id
                 and m.user_id = auth.uid() and m.role = 'admin'))
with check (exists (select 1 from public.company_members m
                    where m.company_id = tareo_publicado_empresas.company_id
                      and m.user_id = auth.uid() and m.role = 'admin'));

grant select on public.companies, public.company_members, public.tareo_publicado_empresas to authenticated;
grant insert, update, delete on public.tareo_publicado_empresas to authenticated;

create or replace function public.create_my_company()
returns table(id uuid, invite_code text)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_company public.companies%rowtype;
  v_user uuid := auth.uid();
  v_code text;
begin
  if v_user is null then raise exception 'Debes iniciar sesión.'; end if;

  select c.* into v_company
  from public.companies c
  where c.owner_id = v_user;

  if not found then
    if exists (select 1 from public.company_members m where m.user_id = v_user) then
      raise exception 'Esta cuenta ya pertenece a otra empresa y no puede crear otra.';
    end if;

    v_code := upper(substr(encode(gen_random_bytes(8), 'hex'), 1, 10));
    insert into public.companies(owner_id, name, invite_code)
    values (v_user, 'Empresa ' || coalesce(nullif(split_part(auth.jwt()->>'email','@',1),''),'nueva'), v_code)
    returning * into v_company;

    insert into public.company_members(user_id, company_id, role)
    values (v_user, v_company.id, 'admin');

    -- Migra el tareo global antiguo solo para la cuenta admin temporal original.
    if auth.jwt()->>'email' = 'admin@controltrabajadores.app' then
      insert into public.tareo_publicado_empresas(company_id, payload, updated_at)
      select v_company.id, old.payload, old.updated_at
      from public.tareo_publicado old where old.id = 1
      on conflict (company_id) do nothing;
    end if;
  end if;

  return query select v_company.id, v_company.invite_code;
end;
$$;

create or replace function public.join_company(p_invite_code text)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_company_id uuid;
  v_user uuid := auth.uid();
begin
  if v_user is null then raise exception 'Debes iniciar sesión.'; end if;
  select c.id into v_company_id
  from public.companies c
  where upper(c.invite_code) = upper(trim(p_invite_code));
  if v_company_id is null then raise exception 'Código de empresa incorrecto.'; end if;

  if exists (select 1 from public.company_members m where m.user_id = v_user and m.company_id <> v_company_id) then
    raise exception 'Esta cuenta ya está vinculada a otra empresa. Usa otra cuenta.';
  end if;

  insert into public.company_members(user_id, company_id, role)
  values (v_user, v_company_id, 'worker')
  on conflict (user_id) do nothing;

  return v_company_id;
end;
$$;

revoke all on function public.create_my_company() from public;
revoke all on function public.join_company(text) from public;
grant execute on function public.create_my_company() to authenticated;
grant execute on function public.join_company(text) to authenticated;

-- La tabla antigua deja de ser visible para todos. Elimina cualquier política
-- previa para evitar que una política permisiva antigua abra los datos.
do $
declare p record;
begin
  for p in
    select policyname
    from pg_policies
    where schemaname = 'public' and tablename = 'tareo_publicado'
  loop
    execute format('drop policy if exists %I on public.tareo_publicado', p.policyname);
  end loop;
end $;

revoke all on public.tareo_publicado from anon;
grant select, insert, update, delete on public.tareo_publicado to authenticated;
create policy "Legacy tareos only for original admin" on public.tareo_publicado
for all to authenticated
using ((auth.jwt()->>'email') = 'admin@controltrabajadores.app')
with check ((auth.jwt()->>'email') = 'admin@controltrabajadores.app');

-- Activar los cambios en tiempo real para que cada empresa reciba solo sus propias actualizaciones.
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'tareo_publicado_empresas'
  ) then
    alter publication supabase_realtime add table public.tareo_publicado_empresas;
  end if;
end $$;
