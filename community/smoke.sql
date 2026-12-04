-- Run as owner on a disposable PostgreSQL database with schema.sql installed
-- and two test identities in auth.users. Rolls back all test data.
begin;
do $$
begin
  if (select count(*) from auth.users) < 2 then raise exception 'Two test identities required'; end if;
  if has_function_privilege('anon','public.tide_read(uuid)','execute') or
     has_schema_privilege('authenticated','tidelilt','usage') then raise exception 'Access too broad'; end if;
end $$;
select set_config('request.jwt.claim.sub',(select id::text from auth.users order by id limit 1),true);
set local role authenticated;
select tide_upload('smoke',repeat('a',64),'zh','测试','lrc','[00:01]测试');
select tide_upload('smoke',repeat('a',64),'en','Test','lrc','[00:01]Test');
do $$ begin
  if (select count(*) from tide_list('smoke',repeat('a',64),false)) <> 2 then raise exception 'Uploads not published'; end if;
  perform tide_upload('smoke',repeat('a',64),'zh','测试','lrc','[00:02]新版');
  perform tide_upload('smoke',repeat('a',64),'zh','测试','lrc','[00:02]新版');
  if (select count(*) from tide_list('smoke',repeat('a',64),false)) <> 2 then raise exception 'Update duplicated or hidden'; end if;
end $$;
reset role;
select set_config('tide.test_sid',(select id::text from tidelilt.subtitles where work='smoke' and language='zh'),true);
select set_config('request.jwt.claim.sub',(select id::text from auth.users order by id offset 1 limit 1),true);
set local role authenticated;
do $$
declare sid uuid := current_setting('tide.test_sid')::uuid;
begin
  if tide_read(sid) is distinct from '[00:02]新版' then raise exception 'Read failed'; end if;
  begin
    perform tide_like(sid,true);
    raise exception 'Unexpected like' using errcode='23514';
  exception when raise_exception then
    if sqlerrm <> 'Use this subtitle first' then raise; end if;
  end;
  perform tide_use(sid);
  perform tide_use(sid);
  perform tide_like(sid,true);
  perform tide_like(sid,true);
  if not exists(select from tide_list('smoke',repeat('a',64),true) where users_30d=1 and likes=1 and liked) then
    raise exception 'Counts or identity incorrect';
  end if;
  if (select language from tide_list('smoke',repeat('a',64),false) limit 1) is distinct from 'zh'
     or (select language from tide_list('smoke',repeat('a',64),true) limit 1) is distinct from 'zh' then
    raise exception 'Ranking failed';
  end if;
  if exists(select from tide_list('other',repeat('a',64),false)) then raise exception 'Work isolation failed'; end if;
end $$;
reset role;
update tidelilt.subtitles set approved=false where id=current_setting('tide.test_sid')::uuid;
select set_config('request.jwt.claim.sub',(select id::text from auth.users order by id limit 1),true);
set local role authenticated;
select tide_upload('smoke',repeat('a',64),'zh','测试','lrc','[00:03]再次上传');
do $$ begin
  if tide_read(current_setting('tide.test_sid')::uuid) is not null
     or exists(select from tide_list('smoke',repeat('a',64),false) where language='zh') then
    raise exception 'Hidden subtitle republished';
  end if;
end $$;
rollback;
