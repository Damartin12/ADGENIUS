-- ADGENIUS: server-authoritative plans and monthly usage.
-- Apply in Supabase SQL Editor. No service-role key is used by the Android app.

create table if not exists public.subscription_plans (
  code text primary key,
  name text not null,
  monthly_price_brl numeric(8,2) not null default 0 check (monthly_price_brl >= 0),
  monthly_ad_limit integer not null check (monthly_ad_limit >= 0),
  monthly_video_limit integer not null check (monthly_video_limit >= 0),
  active boolean not null default true,
  created_at timestamptz not null default now()
);

insert into public.subscription_plans
  (code, name, monthly_price_brl, monthly_ad_limit, monthly_video_limit, active)
values
  ('free', 'Free', 0, 3, 0, true),
  ('pro', 'Pro', 29.90, 100, 5, true),
  ('business', 'Business', 49.90, 300, 12, true),
  ('premium', 'Premium', 79.90, 600, 20, true)
on conflict (code) do update set
  name = excluded.name,
  monthly_price_brl = excluded.monthly_price_brl,
  monthly_ad_limit = excluded.monthly_ad_limit,
  monthly_video_limit = excluded.monthly_video_limit;

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  role text not null default 'user' check (role in ('user', 'admin')),
  created_at timestamptz not null default now()
);

create table if not exists public.user_subscriptions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  plan_code text not null references public.subscription_plans(code),
  status text not null default 'active'
    check (status in ('active', 'trialing', 'past_due', 'canceled', 'expired')),
  current_period_start timestamptz not null default date_trunc('month', now()),
  current_period_end timestamptz not null default (date_trunc('month', now()) + interval '1 month'),
  provider text,
  provider_subscription_id text,
  created_at timestamptz not null default now()
);

create unique index if not exists user_subscriptions_one_current_idx
  on public.user_subscriptions(user_id)
  where status in ('active', 'trialing');

create table if not exists public.generation_usage (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  generation_type text not null check (generation_type in ('ad', 'video')),
  created_at timestamptz not null default now()
);

create index if not exists generation_usage_user_type_date_idx
  on public.generation_usage(user_id, generation_type, created_at desc);

create or replace function public.handle_new_adgenius_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles(user_id) values (new.id)
  on conflict (user_id) do nothing;

  insert into public.user_subscriptions(user_id, plan_code, status)
  values (new.id, 'free', 'active')
  on conflict do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created_adgenius on auth.users;
create trigger on_auth_user_created_adgenius
after insert on auth.users
for each row execute procedure public.handle_new_adgenius_user();

create or replace function public.is_adgenius_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $admin$
  select exists (
    select 1 from public.profiles
    where user_id = auth.uid() and role = 'admin'
  );
$admin$;

-- Backfill accounts that existed before this migration.
insert into public.profiles(user_id)
select id from auth.users
on conflict (user_id) do nothing;

insert into public.user_subscriptions(user_id, plan_code, status)
select u.id, 'free', 'active'
from auth.users u
where not exists (
  select 1 from public.user_subscriptions us
  where us.user_id = u.id and us.status in ('active', 'trialing')
);

alter table public.subscription_plans enable row level security;
alter table public.profiles enable row level security;
alter table public.user_subscriptions enable row level security;
alter table public.generation_usage enable row level security;

drop policy if exists "Anyone can read active plans" on public.subscription_plans;
create policy "Anyone can read active plans"
  on public.subscription_plans for select to authenticated
  using (active = true);

drop policy if exists "Users can read own profile" on public.profiles;
create policy "Users can read own profile"
  on public.profiles for select to authenticated
  using (auth.uid() = user_id);

drop policy if exists "Admins can read all profiles" on public.profiles;
create policy "Admins can read all profiles"
  on public.profiles for select to authenticated
  using (public.is_adgenius_admin());

drop policy if exists "Users can read own subscription" on public.user_subscriptions;
create policy "Users can read own subscription"
  on public.user_subscriptions for select to authenticated
  using (auth.uid() = user_id);

drop policy if exists "Admins can manage subscriptions" on public.user_subscriptions;
create policy "Admins can manage subscriptions"
  on public.user_subscriptions for all to authenticated
  using (public.is_adgenius_admin())
  with check (public.is_adgenius_admin());

drop policy if exists "Users can read own usage" on public.generation_usage;
create policy "Users can read own usage"
  on public.generation_usage for select to authenticated
  using (auth.uid() = user_id);

create or replace function public.consume_generation_credit(p_kind text default 'ad')
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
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

  perform pg_advisory_xact_lock(hashtext(v_user::text || ':' || p_kind || ':' || to_char(now(), 'YYYY-MM')));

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

  if v_used >= v_limit then
    return jsonb_build_object(
      'allowed', false, 'plan', v_plan.code,
      'used', v_used, 'limit', v_limit, 'remaining', 0
    );
  end if;

  insert into public.generation_usage(user_id, generation_type)
  values (v_user, p_kind);

  return jsonb_build_object(
    'allowed', true, 'plan', v_plan.code,
    'used', v_used + 1, 'limit', v_limit,
    'remaining', greatest(v_limit - v_used - 1, 0)
  );
end;
$$;

-- Explicit Data API grants; RLS remains the row-level security boundary.
grant select, insert, update, delete on public.ads to authenticated;
grant select on public.subscription_plans to authenticated;
grant select on public.profiles to authenticated;
grant select, insert, update, delete on public.user_subscriptions to authenticated;
grant select on public.generation_usage to authenticated;

revoke all on function public.handle_new_adgenius_user() from public, anon, authenticated;
revoke all on function public.is_adgenius_admin() from public, anon;
grant execute on function public.is_adgenius_admin() to authenticated;
revoke all on function public.consume_generation_credit(text) from public, anon;
grant execute on function public.consume_generation_credit(text) to authenticated;

