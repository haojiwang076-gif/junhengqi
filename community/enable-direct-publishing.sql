-- Run once in the existing Supabase project as the owner. Safe to rerun.
begin;
create or replace function public.tide_upload(w text,t text,lang text,author_name text,fmt text,subtitle_text text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'Sign in required'; end if;
  if (fmt='lrc' and subtitle_text !~ '\[[0-9]+:[0-9]{2}') or
     (fmt in ('srt','vtt') and subtitle_text !~ '[0-9][[:space:]]+-->[[:space:]]+[0-9]')
  then raise exception 'Missing subtitle timestamps'; end if;
  insert into tidelilt.subtitles(owner,work,track,language,credit,ext,body,approved)
    values(auth.uid(),w,t,lang,author_name,fmt,subtitle_text,true)
    on conflict(owner,work,track,language) do update set credit=excluded.credit,
      ext=excluded.ext,body=excluded.body,created=now()
    where (subtitles.credit,subtitles.ext,subtitles.body) is distinct from
          (excluded.credit,excluded.ext,excluded.body);
end $$;
revoke all on function public.tide_upload(text,text,text,text,text,text) from public, anon;
grant execute on function public.tide_upload(text,text,text,text,text,text) to authenticated;
commit;
