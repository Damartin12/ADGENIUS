-- AdGenius AI: Supabase schema
-- Run this file in Supabase Dashboard > SQL Editor.
create extension if not exists pgcrypto;

create table if not exists public.ads (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  product_name text not null default '',
  title text not null,
  body text not null default '',
  tags text not null default '',
  channel text not null default '',
  photo_path text,
  created_at timestamptz not null default now()
);

create index if not exists ads_user_created_idx
  on public.ads (user_id, created_at desc);

alter table public.ads enable row level security;

drop policy if exists "Users can read their own ads" on public.ads;
create policy "Users can read their own ads"
  on public.ads for select to authenticated
  using (auth.uid() = user_id);

drop policy if exists "Users can create their own ads" on public.ads;
create policy "Users can create their own ads"
  on public.ads for insert to authenticated
  with check (auth.uid() = user_id);

drop policy if exists "Users can update their own ads" on public.ads;
create policy "Users can update their own ads"
  on public.ads for update to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users can delete their own ads" on public.ads;
create policy "Users can delete their own ads"
  on public.ads for delete to authenticated
  using (auth.uid() = user_id);

insert into storage.buckets (id, name, public)
values ('product-photos', 'product-photos', false)
on conflict (id) do nothing;

drop policy if exists "Users can view their product photos" on storage.objects;
create policy "Users can view their product photos"
  on storage.objects for select to authenticated
  using (bucket_id = 'product-photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "Users can upload their product photos" on storage.objects;
create policy "Users can upload their product photos"
  on storage.objects for insert to authenticated
  with check (bucket_id = 'product-photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "Users can update their product photos" on storage.objects;
create policy "Users can update their product photos"
  on storage.objects for update to authenticated
  using (bucket_id = 'product-photos' and (storage.foldername(name))[1] = auth.uid()::text)
  with check (bucket_id = 'product-photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "Users can delete their product photos" on storage.objects;
create policy "Users can delete their product photos"
  on storage.objects for delete to authenticated
  using (bucket_id = 'product-photos' and (storage.foldername(name))[1] = auth.uid()::text);
