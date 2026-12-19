-- ADGENIUS security hardening for exposed RPC functions and admin RLS helpers.

create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

drop policy if exists "Admins can read all profiles" on public.profiles;
drop policy if exists "Admins can manage subscriptions" on public.user_subscriptions;

drop function if exists public.is_adgenius_admin();

create or replace function private.is_adgenius_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $admin$
  select exists (
    select 1
    from public.profiles
    where user_id = (select auth.uid())
      and role = 'admin'
  );
$admin$;

revoke all on function private.is_adgenius_admin() from public, anon;
grant execute on function private.is_adgenius_admin() to authenticated;

create policy "Admins can read all profiles"
  on public.profiles for select to authenticated
  using ((select private.is_adgenius_admin()));

create policy "Admins can manage subscriptions"
  on public.user_subscriptions for all to authenticated
  using ((select private.is_adgenius_admin()))
  with check ((select private.is_adgenius_admin()));

-- The credit RPC uses the caller's permissions and RLS, not elevated privileges.
alter function public.consume_generation_credit(text) security invoker;
revoke all on function public.consume_generation_credit(text) from public, anon;
grant execute on function public.consume_generation_credit(text) to authenticated;

drop policy if exists "Users can record own generation usage" on public.generation_usage;
create policy "Users can record own generation usage"
  on public.generation_usage for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and created_at >= date_trunc('month', now())
    and created_at <= now() + interval '1 minute'
  );

grant insert on public.generation_usage to authenticated;

grant usage, select on sequence public.generation_usage_id_seq to authenticated;
