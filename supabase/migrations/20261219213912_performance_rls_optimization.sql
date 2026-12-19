-- Performance indexes and RLS init-plan optimization.
-- These changes preserve the existing access rules while avoiding repeated auth.uid() evaluation.

create index if not exists user_subscriptions_plan_code_idx
    on public.user_subscriptions (plan_code);

alter policy "Users can read own usage"
    on public.generation_usage
    using ((select auth.uid()) = user_id);

alter policy "Users can read own profile"
    on public.profiles
    using ((select auth.uid()) = user_id);

alter policy "Users can read own subscription"
    on public.user_subscriptions
    using ((select auth.uid()) = user_id);
