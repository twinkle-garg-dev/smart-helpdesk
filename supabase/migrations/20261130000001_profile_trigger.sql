-- On sign-up (insert into auth.users) create the matching public.profiles row.
-- Rules (docs/TECH_SPEC.md section 3, DATABASE_SCHEMA.md "Supabase-managed items"):
--   * user_type is ALWAYS 'customer'. Staff are never created through sign-up.
--   * tenant_id is resolved from raw_user_meta_data.tenant_slug; unknown slug rejects the sign-up.
--   * email is copied into profiles (ADR-017).
--
-- NOTE: public.tenants and public.profiles are created by the Ticket Service's Flyway migrations,
-- which run AFTER this file. That is fine: a plpgsql function body is only resolved when it runs.
-- It does mean sign-up only works once the Ticket Service has started (and migrated) at least once.

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''   -- security definer functions must not rely on the caller's search_path
as $$
declare
  v_slug      text := new.raw_user_meta_data ->> 'tenant_slug';
  v_tenant_id uuid;
begin
  select id into v_tenant_id
  from public.tenants
  where slug = v_slug and is_active;

  if v_tenant_id is null then
    raise exception 'Unknown or inactive tenant: %', coalesce(v_slug, '<missing>');
  end if;

  insert into public.profiles (id, tenant_id, email, first_name, last_name, user_type)
  values (
    new.id,
    v_tenant_id,
    new.email,
    new.raw_user_meta_data ->> 'first_name',
    new.raw_user_meta_data ->> 'last_name',
    'customer'
  );

  return new;
end;
$$;

create or replace trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();
