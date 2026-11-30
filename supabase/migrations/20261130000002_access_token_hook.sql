-- Custom Access Token Hook: adds tenant_id and user_type (from public.profiles) as JWT claims.
-- Enabled in supabase/config.jsonc under [auth.hook.custom_access_token].
--
-- security definer: the function runs as its owner (postgres), so it can read public.profiles
-- without granting supabase_auth_admin any table privileges. (Those grants could not be written
-- here anyway: the table does not exist yet when this migration runs, Flyway creates it later.)

create or replace function public.custom_access_token_hook(event jsonb)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_claims    jsonb := event -> 'claims';
  v_tenant_id uuid;
  v_user_type text;
begin
  select p.tenant_id, p.user_type::text
    into v_tenant_id, v_user_type
  from public.profiles p
  where p.id = (event ->> 'user_id')::uuid;

  -- No profile (should not happen): leave the token without the claims.
  -- The Ticket Service rejects tokens that lack them.
  if v_tenant_id is not null then
    v_claims := jsonb_set(v_claims, '{tenant_id}', to_jsonb(v_tenant_id::text));
    v_claims := jsonb_set(v_claims, '{user_type}', to_jsonb(v_user_type));
  end if;

  return jsonb_set(event, '{claims}', v_claims);
end;
$$;

-- Only Supabase Auth may call the hook, never API users.
grant execute on function public.custom_access_token_hook(jsonb) to supabase_auth_admin;
revoke execute on function public.custom_access_token_hook(jsonb) from authenticated, anon, public;
