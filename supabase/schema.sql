-- «نظم يومك»: cloud sync schema for Supabase (Postgres). NOT deployed yet.
-- Run in the Supabase SQL editor only after the owner creates the project and approves sync.
-- One row per user per data key (the same yb_ keys the app stores locally). value is the parsed JSON.

create table if not exists public.user_data (
  user_id    uuid        not null references auth.users(id) on delete cascade,
  key        text        not null check (key in (
               'yb_settings','yb_tasks','yb_done','yb_acts','yb_limits','yb_focusLog','yb_focusCfg',
               'yb_xp','yb_days','yb_ach','yb_chal','yb_game','yb_hist','yb_actDone','yb_actCfg',
               'yb_usage','yb_shieldLog')),
  value      jsonb       not null check (pg_column_size(value) < 2000000),
  rev        bigint      not null default 1,
  device     text,
  updated_at timestamptz not null default now(),
  primary key (user_id, key)
);

-- Row Level Security: a signed-in user reaches only their own rows. No policy for anon.
alter table public.user_data enable row level security;
alter table public.user_data force row level security;
drop policy if exists "own rows: read"   on public.user_data;
drop policy if exists "own rows: insert" on public.user_data;
drop policy if exists "own rows: update" on public.user_data;
drop policy if exists "own rows: delete" on public.user_data;
create policy "own rows: read"   on public.user_data for select to authenticated using ((select auth.uid()) = user_id);
create policy "own rows: insert" on public.user_data for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "own rows: update" on public.user_data for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "own rows: delete" on public.user_data for delete to authenticated using ((select auth.uid()) = user_id);
revoke all on public.user_data from anon;

-- Push one key with optimistic concurrency. base_rev = the rev this device last saw (0 = never synced).
-- Returns ok=false plus the server copy when someone else wrote first; the app then merges and pushes again.
create or replace function public.push_key(p_key text, p_value jsonb, p_base_rev bigint, p_device text)
returns table (ok boolean, rev bigint, value jsonb, updated_at timestamptz)
language plpgsql security invoker set search_path = public as $$
declare uid uuid := auth.uid(); cur public.user_data;
begin
  if uid is null then raise exception 'not signed in'; end if;
  select * into cur from public.user_data d where d.user_id = uid and d.key = p_key for update;
  if not found then
    if p_base_rev <> 0 then return query select false, 0::bigint, null::jsonb, null::timestamptz; return; end if;
    insert into public.user_data (user_id, key, value, rev, device) values (uid, p_key, p_value, 1, p_device);
    return query select true, 1::bigint, p_value, now(); return;
  end if;
  if cur.rev <> p_base_rev then
    return query select false, cur.rev, cur.value, cur.updated_at; return;
  end if;
  update public.user_data d set value = p_value, rev = cur.rev + 1, device = p_device, updated_at = now()
   where d.user_id = uid and d.key = p_key;
  return query select true, cur.rev + 1, p_value, now();
end $$;
grant execute on function public.push_key(text, jsonb, bigint, text) to authenticated;

-- Delete my account and every row of mine (cascade). Called from the app's "delete account" button.
create or replace function public.delete_my_account()
returns void language plpgsql security definer set search_path = public, auth as $$
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  delete from auth.users where id = auth.uid();
end $$;
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

-- Delete only the cloud copy, keep the account.
create or replace function public.delete_my_data()
returns void language sql security invoker set search_path = public as $$
  delete from public.user_data where user_id = auth.uid();
$$;
grant execute on function public.delete_my_data() to authenticated;
