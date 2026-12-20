-- ADGENIUS hardening: preflight quota checks and consolidated RLS policies.
-- Failed provider calls no longer consume a user's monthly generation credit.

create or replace function public.check_generation_credit(p_kind text default 'ad')
returns jsonb
language plpgsql
security invoker
set search_path = public
as $function$
declare
  v_user uuid := auth.uid();
  v_plan public.subscription_plans%rowtype;
  v_limit integer;
  v_used integer;
  v_start timestamptz := date_trunc('month', now());
begin
  if v_user is null then
    raise exception 'Autenticação necessária.' using errcode = '28000';
  end if;

  if p_kind not in ('ad', 'video') then
    raise exception 'Tipo de geração inválido.' using errcode = '22023';
  end if;

  select sp.* into v_plan
  from public.user_subscriptions us
  join public.subscription_plans sp on sp.code = us.plan_code
  where us.user_id = v_user
    and us.status in ('active', 'trialing')
    and us.current_period_start <= now()
    and us.current_period_end > now()
    and sp.active = true
  order by us.created_at desc
  limit 1;

  if not found then
    select * into v_plan from public.subscription_plans where code = 'free' and active = true;
  end if;

  if not found then
    raise exception 'Plano gratuito não configurado.';
  end if;

  v_limit := case when p_kind = 'video'
    then v_plan.monthly_video_limit
    else v_plan.monthly_ad_limit
  end;

  select count(*)::integer into v_used
  from public.generation_usage
  where user_id = v_user
    and generation_type = p_kind
    and created_at >= v_start;

  return jsonb_build_object(
    'allowed', v_used < v_limit,
    'plan', v_plan.code,
    'used', v_used,
    'limit', v_limit,
    'remaining', greatest(v_limit - v_used, 0)
  );
end;
$function$;

revoke all on function public.check_generation_credit(text) from public, anon;
grant execute on function public.check_generation_credit(text) to authenticated;

-- Keep one SELECT policy per table/action while preserving the admin read path.
drop policy if exists "Admins can read all profiles" on public.profiles;
drop policy if exists "Users can read own profile" on public.profiles;
create policy "Users and admins can read profiles"
  on public.profiles for select to authenticated
  using ((select auth.uid()) = user_id or (select private.is_adgenius_admin()));

-- Separate admin write permissions from SELECT to avoid overlapping permissive policies.
drop policy if exists "Admins can manage subscriptions" on public.user_subscriptions;
drop policy if exists "Users can read own subscription" on public.user_subscriptions;
create policy "Users and admins can read subscriptions"
  on public.user_subscriptions for select to authenticated
  using ((select auth.uid()) = user_id or (select private.is_adgenius_admin()));

create policy "Admins can insert subscriptions"
  on public.user_subscriptions for insert to authenticated
  with check ((select private.is_adgenius_admin()));

create policy "Admins can update subscriptions"
  on public.user_subscriptions for update to authenticated
  using ((select private.is_adgenius_admin()))
  with check ((select private.is_adgenius_admin()));

create policy "Admins can delete subscriptions"
  on public.user_subscriptions for delete to authenticated
  using ((select private.is_adgenius_admin()));
