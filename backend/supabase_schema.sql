-- Run once in Supabase SQL Editor to enable LUNA Hi-Fi settings sync.
-- Never put the Supabase service_role key in the Android app.

create table if not exists public.luna_user_settings (
    user_id uuid primary key references auth.users(id) on delete cascade,
    profile_name text not null default 'Локальный профиль',
    quality text not null default 'ASK_EACH_TIME'
        check (quality in ('ASK_EACH_TIME', 'FLAC_WHEN_AVAILABLE', 'SOURCE_BEST_AVAILABLE')),
    audio_lab_enabled boolean not null default true,
    include_jamendo boolean not null default true,
    include_archive boolean not null default true,
    include_wikimedia boolean not null default true,
    updated_at bigint not null default 0
);

alter table public.luna_user_settings enable row level security;

-- Projects may have broad default grants. Remove access from signed-out users,
-- then grant only the operations LUNA actually needs to authenticated users.
revoke all on table public.luna_user_settings from anon, authenticated;
grant select, insert, update on public.luna_user_settings to authenticated;

drop policy if exists "Users can read their own LUNA settings" on public.luna_user_settings;
create policy "Users can read their own LUNA settings"
    on public.luna_user_settings for select
    to authenticated
    using ((select auth.uid()) = user_id);

drop policy if exists "Users can insert their own LUNA settings" on public.luna_user_settings;
create policy "Users can insert their own LUNA settings"
    on public.luna_user_settings for insert
    to authenticated
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users can update their own LUNA settings" on public.luna_user_settings;
create policy "Users can update their own LUNA settings"
    on public.luna_user_settings for update
    to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);
