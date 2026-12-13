-- Smart Messages access codes. Paste this whole file into Supabase > SQL Editor > Run.
--
-- How it works
--   * The app never reads these tables. It can only call the two functions at the bottom.
--   * start_trial   : first time a phone opens the app it gets a 3-day free trial (kept here, so reinstalling
--                     does not restart it). To extend one phone:  update devices set trial_ends_at = now() + interval '7 days' where device_id like '%ABC123';
--   * request_code  : the app asks for a code for this phone. The code is created here and is NOT sent back.
--   * redeem_code   : the user types the code you gave them. If it matches this phone, it is marked used.
--   * You read pending codes in the dashboard (Table Editor > access_codes, or the query at the end).

create table if not exists public.access_codes (
  id          bigint generated always as identity primary key,
  device_id   text        not null,
  code        text        not null,
  reason      text        not null check (reason in ('install', 'depleted')),
  credit      numeric     not null default 0,        -- Ksh added to the balance when redeemed
  status      text        not null default 'pending' check (status in ('pending', 'used', 'revoked')),
  note        text,
  created_at  timestamptz not null default now(),
  used_at     timestamptz
);
alter table public.access_codes drop constraint if exists access_codes_reason_check;
alter table public.access_codes add constraint access_codes_reason_check
  check (reason in ('install', 'trial_ended', 'depleted'));
create unique index if not exists access_codes_code_key on public.access_codes (code);
create index if not exists access_codes_device_idx on public.access_codes (device_id, status);

create table if not exists public.access_attempts (
  id         bigint generated always as identity primary key,
  device_id  text        not null,
  ok         boolean     not null,
  at         timestamptz not null default now()
);
create index if not exists access_attempts_device_idx on public.access_attempts (device_id, at);

create table if not exists public.devices (
  device_id      text        primary key,
  first_seen     timestamptz not null default now(),
  trial_ends_at  timestamptz not null default (now() + interval '3 days'),
  note           text
);

-- Lock the tables: with RLS on and no policies, the public (anon) key can read or write nothing directly.
alter table public.access_codes    enable row level security;
alter table public.access_attempts enable row level security;
alter table public.devices         enable row level security;
revoke all on public.access_codes, public.access_attempts, public.devices from anon, authenticated;

-- ---------------------------------------------------------------------------------------------
-- A phone starts its free trial the first time it calls this. Later calls just report the time left.
create or replace function public.start_trial(p_device text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_end timestamptz;
begin
  if p_device is null or length(p_device) < 8 or length(p_device) > 64 then
    return jsonb_build_object('ok', false, 'error', 'bad_device');
  end if;

  insert into devices (device_id) values (p_device) on conflict (device_id) do nothing;
  select trial_ends_at into v_end from devices where device_id = p_device;

  return jsonb_build_object(
    'ok', true,
    'seconds_left', greatest(0, floor(extract(epoch from (v_end - now()))))::bigint
  );
end;
$$;

-- The app asks for a code. One pending code per phone and reason, so repeat taps do not spam.
create or replace function public.request_code(p_device text, p_reason text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_code text;
begin
  if p_device is null or length(p_device) < 8 or length(p_device) > 64 then
    return jsonb_build_object('ok', false, 'error', 'bad_device');
  end if;
  if p_reason not in ('install', 'trial_ended', 'depleted') then
    return jsonb_build_object('ok', false, 'error', 'bad_reason');
  end if;

  if exists (select 1 from access_codes
             where device_id = p_device and reason = p_reason and status = 'pending') then
    return jsonb_build_object('ok', true, 'created', false);
  end if;

  v_code := upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8));   -- e.g. A3F09C1D
  insert into access_codes (device_id, code, reason, credit)
  values (p_device, v_code, p_reason, case when p_reason = 'depleted' then 50000 else 0 end);

  return jsonb_build_object('ok', true, 'created', true);   -- the code itself is never returned
end;
$$;

-- The user types the code. It only works for the phone it was created for, and only once.
create or replace function public.redeem_code(p_device text, p_code text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_row   access_codes;
  v_fails int;
  v_clean text := upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
begin
  select count(*) into v_fails from access_attempts
   where device_id = p_device and ok = false and at > now() - interval '15 minutes';
  if v_fails >= 5 then
    return jsonb_build_object('ok', false, 'error', 'too_many_attempts');
  end if;

  select * into v_row from access_codes
   where device_id = p_device and status = 'pending' and code = v_clean
   for update;

  if not found then
    insert into access_attempts (device_id, ok) values (p_device, false);
    return jsonb_build_object('ok', false, 'error', 'invalid_code');
  end if;

  update access_codes set status = 'used', used_at = now() where id = v_row.id;
  insert into access_attempts (device_id, ok) values (p_device, true);
  return jsonb_build_object('ok', true, 'credit', v_row.credit, 'reason', v_row.reason);
end;
$$;

revoke all on function public.start_trial(text)         from public;
revoke all on function public.request_code(text, text) from public;
revoke all on function public.redeem_code(text, text)  from public;
grant execute on function public.start_trial(text)         to anon, authenticated;
grant execute on function public.request_code(text, text) to anon, authenticated;
grant execute on function public.redeem_code(text, text)  to anon, authenticated;

-- ---------------------------------------------------------------------------------------------
-- Your daily view: codes waiting to be given out (run in SQL Editor any time).
--   select device_id, code, reason, credit, created_at
--   from access_codes where status = 'pending' order by created_at desc;
--
-- Cancel a code:   update access_codes set status = 'revoked' where code = 'A3F09C1D';
-- Change a top-up: update access_codes set credit = 20000 where code = 'A3F09C1D';
