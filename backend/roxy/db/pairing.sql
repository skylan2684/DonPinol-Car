create schema roxy_car;
revoke all on schema roxy_car from public,anon,authenticated;
create table roxy_car.backend (digest text primary key);
create table roxy_car.codes (digest text primary key, expires timestamptz not null, used boolean not null default false);
create table roxy_car.radios (digest text primary key, revoked boolean not null default false);
create table roxy_car.attempts (bucket timestamptz not null, scope text not null, n int not null, primary key(bucket,scope));
create function public.roxy_car_access(secret text, op text, credential text, device_hash text default '', ip_hash text default '') returns int
language plpgsql security definer set search_path='' as $$
declare c roxy_car.codes%rowtype; b timestamptz := date_trunc('minute',now()); hits int;
begin
if not exists(select from roxy_car.backend where digest=encode(sha256(convert_to(secret,'UTF8')),'hex')) then return 403; end if;
if op='verify' then
 if exists(select from roxy_car.radios where digest=credential and not revoked) then return 200; end if;
 return 401;
end if;
if op is distinct from 'pair' or device_hash !~ '^[0-9a-f]{64}$' or ip_hash !~ '^[0-9a-f]{64}$' then return 400; end if;
delete from roxy_car.attempts where bucket < b - interval '2 minutes';
insert into roxy_car.attempts values(b,'all',1) on conflict(bucket,scope) do update set n=roxy_car.attempts.n+1 returning n into hits;
if hits>60 then return 429; end if;
insert into roxy_car.attempts values(b,ip_hash,1) on conflict(bucket,scope) do update set n=roxy_car.attempts.n+1 returning n into hits;
if hits>6 then return 429; end if;
select * into c from roxy_car.codes where digest=credential for update;
if not found then return 404; end if;
if c.used or c.expires<=clock_timestamp() then return 410; end if;
update roxy_car.codes set used=true where digest=credential;
insert into roxy_car.radios(digest) values(device_hash);
return 200;
end $$;
revoke all on function public.roxy_car_access(text,text,text,text,text) from public,authenticated;
grant execute on function public.roxy_car_access(text,text,text,text,text) to anon;
create table roxy_car.budgets(month date primary key, funded_cents int not null check(funded_cents between 0 and 500), reserved_cents int not null default 0 check(reserved_cents between 0 and funded_cents));
create function public.roxy_car_reserve(secret text,credential text) returns int language plpgsql security definer set search_path='' as $$
declare month_key date:=date_trunc('month',now() at time zone 'America/Managua')::date;
begin
if not exists(select from roxy_car.backend where digest=encode(sha256(convert_to(secret,'UTF8')),'hex')) then return 403; end if;
if not exists(select from roxy_car.radios where digest=credential and not revoked for share) then return 401; end if;
update roxy_car.budgets set reserved_cents=reserved_cents+5 where month=month_key and reserved_cents+5<=funded_cents;
if found then return 200; end if;
return 429;
end $$;
revoke all on function public.roxy_car_reserve(text,text) from public,authenticated;
grant execute on function public.roxy_car_reserve(text,text) to anon;