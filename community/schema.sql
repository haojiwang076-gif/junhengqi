-- Run once in the Supabase SQL editor as the project owner.
begin;
create schema tidelilt;
revoke all on schema tidelilt from public, anon, authenticated;

create table tidelilt.subtitles (
  id uuid primary key default gen_random_uuid(),
  owner uuid not null references auth.users on delete cascade,
  work text not null check (length(work) between 1 and 96),
  track text not null check (track ~ '^[a-f0-9]{64}$'),
  language text not null check (length(trim(language)) between 1 and 32),
  credit text not null check (length(trim(credit)) between 1 and 64),
  ext text not null check (ext in ('srt','vtt','lrc')),
  body text not null check (octet_length(body) between 1 and 524288),
  approved boolean not null default false,
  created timestamptz not null default now(),
  unique(owner,work,track,language)
);
create index on tidelilt.subtitles(work,track) where approved;
create table tidelilt.uses (
  subtitle uuid references tidelilt.subtitles on delete cascade,
  listener uuid references auth.users on delete cascade,
  last_used timestamptz not null default now(),
  liked boolean not null default false,
  primary key(subtitle,listener)
);

create function public.tide_upload(w text,t text,lang text,author_name text,fmt text,subtitle_text text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'Sign in required'; end if;
  perform pg_advisory_xact_lock(hashtext(auth.uid()::text));
  if (select count(*) from tidelilt.subtitles where owner=auth.uid() and not approved) >= 12
     and not exists(select from tidelilt.subtitles where owner=auth.uid() and work=w and track=t and language=lang and not approved)
  then raise exception 'Pending upload limit reached'; end if;
  if (fmt='lrc' and subtitle_text !~ '\[[0-9]+:[0-9]{2}') or
     (fmt in ('srt','vtt') and subtitle_text !~ '[0-9][[:space:]]+-->[[:space:]]+[0-9]')
  then raise exception 'Missing subtitle timestamps'; end if;
  insert into tidelilt.subtitles(owner,work,track,language,credit,ext,body)
    values(auth.uid(),w,t,lang,author_name,fmt,subtitle_text)
    on conflict(owner,work,track,language) do update set credit=excluded.credit,
      ext=excluded.ext,body=excluded.body,approved=false,created=now()
    where (subtitles.credit,subtitles.ext,subtitles.body) is distinct from
          (excluded.credit,excluded.ext,excluded.body);
end $$;

create function public.tide_list(w text,t text,by_rating boolean)
returns table(id uuid,language text,credit text,ext text,users_30d bigint,likes bigint,liked boolean)
language sql stable security definer set search_path = '' as $$
  select s.id,s.language,s.credit,s.ext,count(u.listener) filter(where last_used>=now()-interval '30 days'),
    count(*) filter(where u.liked),coalesce(bool_or(u.liked and u.listener=auth.uid()),false)
  from tidelilt.subtitles s left join tidelilt.uses u on u.subtitle=s.id
  where s.approved and s.work=w and s.track=t group by s.id
  order by case when by_rating then (count(*) filter(where u.liked)+1.0)/(count(u.listener)+5.0)
                else count(u.listener) filter(where last_used>=now()-interval '30 days') end desc,
           s.created desc,s.id limit 100
$$;
create function public.tide_read(sid uuid) returns text
language sql stable security definer set search_path = '' as $$
 select body from tidelilt.subtitles where id=sid and approved
$$;
create function public.tide_use(sid uuid) returns void
language sql security definer set search_path = '' as $$
 insert into tidelilt.uses(subtitle,listener) select id,auth.uid() from tidelilt.subtitles where id=sid and approved
 on conflict(subtitle,listener) do update set last_used=now()
$$;
create function public.tide_like(sid uuid,value boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
 update tidelilt.uses set liked=value where subtitle=sid and listener=auth.uid()
 and exists(select from tidelilt.subtitles where id=sid and approved);
 if not found then raise exception 'Use this subtitle first'; end if;
end $$;

revoke all on function public.tide_upload(text,text,text,text,text,text),public.tide_list(text,text,boolean),
 public.tide_read(uuid),public.tide_use(uuid),public.tide_like(uuid,boolean) from public,anon,authenticated;
grant execute on function public.tide_upload(text,text,text,text,text,text),public.tide_list(text,text,boolean),
 public.tide_read(uuid),public.tide_use(uuid),public.tide_like(uuid,boolean) to authenticated;
commit;
