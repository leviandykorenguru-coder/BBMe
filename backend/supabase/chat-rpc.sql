begin;

-- Reserve IDs above existing Android sync cursors without changing the tables.
create sequence if not exists bbme_staging.chat_id_seq
  start with 1000000000000 maxvalue 9007199254740991;

alter table bbme_staging.messages add column if not exists removed_id bigint;
alter table bbme_staging.messages add column if not exists group_id text;
alter table bbme_staging.messages add column if not exists batch_id text;
create unique index if not exists group_message_retry_idx on bbme_staging.messages(sender,batch_id,recipient) where batch_id is not null;

-- Tahap 2: story publik + komentar story.
alter table bbme_staging.stories add column if not exists visibility text not null default 'contacts';
create table if not exists bbme_staging.story_comments (id bigint primary key, story_id bigint not null references bbme_staging.stories(id) on delete cascade, author text not null, body text not null, created bigint not null);
create index if not exists story_comments_story_idx on bbme_staging.story_comments(story_id, id);
alter table bbme_staging.story_comments enable row level security;

create or replace function public.bbme_chat(action text, actor text, args jsonb)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog
as $$
declare
  msg bbme_staging.messages;
  story bbme_staging.stories;
  envelope jsonb;
  result jsonb;
  attachment text := coalesce(args->>'media', '');
  ids bigint[];
  stamp bigint := floor(extract(epoch from clock_timestamp()) * 1000);
begin
  case action
  when 'capabilities' then
    return jsonb_build_object('version', 4, 'media', true, 'retract', true, 'groups', true, 'publicStories', true, 'comments', true);
  when 'avatar-put' then
    insert into bbme_staging.avatars(pin, media, updated) values (actor, attachment, stamp)
      on conflict(pin) do update set media=excluded.media, updated=excluded.updated;
    return jsonb_build_object('ok', true, 'updated', stamp);
  when 'avatar-get' then
    -- The Worker checks contact visibility before requesting this PIN.
    select jsonb_build_object('media', media, 'updated', updated) into result
      from bbme_staging.avatars where pin=args->>'pin';
  when 'story-send' then
    perform pg_advisory_xact_lock(684857431);
    if (select count(*) from bbme_staging.stories where author=actor and created>stamp-86400000) >= 5 then
      raise exception 'Maximum 5 stories per day';
    end if;
    insert into bbme_staging.stories(id,author,body,mime,media,created,visibility)
      values(nextval('bbme_staging.chat_id_seq'), actor, args->>'body',
        case when attachment<>'' then args->>'mime' else '' end, '', stamp,
        case when args->>'visibility'='public' then 'public' else 'contacts' end) returning * into story;
    if attachment<>'' then
      insert into bbme_staging.story_chunks(story_id,part,media)
        select story.id, part, substr(attachment,part*500000+1,500000)
        from generate_series(0,(length(attachment)-1)/500000) as g(part);
    end if;
    return jsonb_build_object('id', story.id, 'created', story.created);
  when 'story-list', 'story-media' then
    -- Legacy conversation peers come from the authenticated Worker, never the APK.
    select coalesce(jsonb_agg(to_jsonb(q) order by q.created desc), '[]'::jsonb) into result from (
      select s.id,s.author,s.body,s.mime,s.created,s.visibility from bbme_staging.stories s
      where s.created>stamp-86400000 and (s.author=actor or s.visibility='public'
        or s.author in (select jsonb_array_elements_text(coalesce(args->'legacyPeers','[]'::jsonb)))
        or exists(select 1 from bbme_staging.messages m
          where (m.sender=actor and m.recipient=s.author) or (m.recipient=actor and m.sender=s.author)))
        and (action='story-list' or s.id=(args->>'id')::bigint)
      order by s.created desc,s.id desc limit 100
    ) q;
    if action='story-media' then
      if jsonb_array_length(result)=0 then return 'null'::jsonb; end if;
      select jsonb_build_object('mime',s.mime,'media',case when s.media<>'' then s.media else
        coalesce((select string_agg(c.media,'' order by c.part) from bbme_staging.story_chunks c where c.story_id=s.id),'') end)
        into result from bbme_staging.stories s where s.id=(result->0->>'id')::bigint;
    end if;
  when 'story-comment-send' then
    perform pg_advisory_xact_lock(684857431);
    if not exists(select 1 from bbme_staging.stories s
      where s.id=(args->>'story_id')::bigint and s.created>stamp-86400000 and (s.author=actor or s.visibility='public'
        or s.author in (select jsonb_array_elements_text(coalesce(args->'legacyPeers','[]'::jsonb)))
        or exists(select 1 from bbme_staging.messages m
          where (m.sender=actor and m.recipient=s.author) or (m.recipient=actor and m.sender=s.author)))) then
      raise exception 'Story not found';
    end if;
    if coalesce(trim(args->>'body'),'')='' or length(args->>'body')>500 then
      raise exception 'Invalid comment';
    end if;
    insert into bbme_staging.story_comments(id,story_id,author,body,created)
      values(nextval('bbme_staging.chat_id_seq'), (args->>'story_id')::bigint, actor, trim(args->>'body'), stamp)
      returning jsonb_build_object('id', id, 'story_id', story_id, 'author', author, 'body', body, 'created', created) into result;
  when 'story-comment-list' then
    if not exists(select 1 from bbme_staging.stories s
      where s.id=(args->>'story_id')::bigint and s.created>stamp-86400000 and (s.author=actor or s.visibility='public'
        or s.author in (select jsonb_array_elements_text(coalesce(args->'legacyPeers','[]'::jsonb)))
        or exists(select 1 from bbme_staging.messages m
          where (m.sender=actor and m.recipient=s.author) or (m.recipient=actor and m.sender=s.author)))) then
      raise exception 'Story not found';
    end if;
    select coalesce(jsonb_agg(to_jsonb(q) order by q.id), '[]'::jsonb) into result from (
      select c.id,c.story_id,c.author,c.body,c.created from bbme_staging.story_comments c
      where c.story_id=(args->>'story_id')::bigint
      order by c.id limit 200
    ) q;
  when 'group-send' then
    perform pg_advisory_xact_lock(684857431);
    if exists(select 1 from bbme_staging.messages where sender=actor and batch_id=args->>'batch' and group_id<>args->>'id') then
      raise exception 'Message belongs to another group';
    end if;
    if not exists(select 1 from bbme_staging.messages where sender=actor and batch_id=args->>'batch') then
      for envelope in select value from jsonb_array_elements(args->'copies') loop
        insert into bbme_staging.messages(id,sender,recipient,body,sent,group_id,batch_id)
          values(nextval('bbme_staging.chat_id_seq'),actor,envelope->>'to',envelope->>'body',stamp,args->>'id',args->>'batch') returning * into msg;
        attachment:=coalesce(envelope->>'media','');
        if attachment<>'' then
          insert into bbme_staging.message_media values(msg.id,envelope->>'mime');
          insert into bbme_staging.message_media_chunks select msg.id,part,substr(attachment,part*500000+1,500000)
            from generate_series(0,(length(attachment)-1)/500000) as g(part);
        end if;
      end loop;
    end if;
    select coalesce(jsonb_agg(to_jsonb(m) || jsonb_build_object('mime',coalesce(mm.mime,'')) order by m.id),'[]'::jsonb) into result
      from bbme_staging.messages m left join bbme_staging.message_media mm using(id) where m.sender=actor and m.batch_id=args->>'batch' and m.group_id=args->>'id';
  when 'group-list' then
    select coalesce(jsonb_agg(to_jsonb(q) order by q.id),'[]'::jsonb) into result from (
      select m.*,coalesce(mm.mime,'') mime from bbme_staging.messages m left join bbme_staging.message_media mm using(id)
      where m.group_id=args->>'id' and m.id>(args->>'after')::bigint and actor in(m.sender,m.recipient)
      order by m.id limit 100
    ) q;
  when 'group-retract' then
    perform pg_advisory_xact_lock(684857431);
    select array_agg(id) into ids from bbme_staging.messages
      where sender=actor and group_id=args->>'id' and batch_id=args->>'batch' and removed_id is null;
    delete from bbme_staging.receipts where message_id=any(ids);
    delete from bbme_staging.message_media_chunks where id=any(ids);
    delete from bbme_staging.message_media where id=any(ids);
    update bbme_staging.messages set removed_id=id,id=nextval('bbme_staging.chat_id_seq'),body='Pesan telah dihapus'
      where id=any(ids);
    result:='true'::jsonb;
  when 'send' then
    -- Serialize allocation and commit order so clients can advance their cursor.
    perform pg_advisory_xact_lock(684857431);
    insert into bbme_staging.messages (id, sender, recipient, body, sent)
    values (nextval('bbme_staging.chat_id_seq'), actor, args->>'to', args->>'body', stamp)
    returning * into msg;
    if attachment <> '' then
      insert into bbme_staging.message_media values (msg.id, args->>'mime');
      insert into bbme_staging.message_media_chunks
      select msg.id, part, substr(attachment, part * 500000 + 1, 500000)
      from generate_series(0, (length(attachment) - 1) / 500000) as g(part);
      return to_jsonb(msg) || jsonb_build_object('mime', args->>'mime');
    end if;
    return to_jsonb(msg);
  when 'retract' then
    select array_agg(distinct value::bigint) into ids
    from jsonb_array_elements_text(args->'ids');
    if cardinality(ids) is null or cardinality(ids) not between 1 and 100 then
      raise exception 'Invalid message selection';
    end if;
    perform pg_advisory_xact_lock(684857431);
    if exists (
      select 1 from unnest(ids) chosen(id)
      where not exists (
        select 1 from bbme_staging.messages m
        where m.sender = actor and m.recipient = args->>'peer'
          and (m.removed_id = chosen.id or (m.id = chosen.id and m.removed_id is null))
      )
    ) then raise exception 'Messages are not eligible'; end if;
    delete from bbme_staging.receipts where message_id = any(ids);
    delete from bbme_staging.message_media_chunks where id = any(ids);
    delete from bbme_staging.message_media where id = any(ids);
    -- Publish each removal through the normal incremental message feed.
    update bbme_staging.messages set removed_id = id,
      id = nextval('bbme_staging.chat_id_seq'), body = 'Pesan telah dihapus'
      where id = any(ids) and sender = actor and recipient = args->>'peer' and removed_id is null;
    result := 'true'::jsonb;
  when 'list' then
    select coalesce(jsonb_agg(to_jsonb(q) order by q.id), '[]'::jsonb)
    into result from (
      select m.*, coalesce(mm.mime, '') as mime
      from bbme_staging.messages m left join bbme_staging.message_media mm using (id)
      where m.group_id is null and m.id > (args->>'after')::bigint and actor in (m.sender, m.recipient)
      order by m.id limit 100
    ) q;
  when 'media' then
    select jsonb_build_object('mime', mm.mime, 'media', (
      select coalesce(string_agg(c.media, '' order by c.part), '')
      from bbme_staging.message_media_chunks c where c.id = m.id
    )) into result
    from bbme_staging.messages m join bbme_staging.message_media mm using (id)
    where m.id = (args->>'id')::bigint and actor in (m.sender, m.recipient);
  when 'ack' then
    insert into bbme_staging.receipts as r (message_id, delivered, read_at)
    select id, stamp, case when args->>'kind' = 'read' then stamp else 0 end
    from bbme_staging.messages
    where recipient = actor and id in (select value::bigint from jsonb_array_elements_text(args->'ids'))
    on conflict (message_id) do update set read_at = excluded.read_at
      where r.read_at = 0 and excluded.read_at > 0;
    result := 'true'::jsonb;
  when 'receipts' then
    select coalesce(jsonb_agg(jsonb_build_object('id', m.id, 'delivered', r.delivered, 'read_at', r.read_at)), '[]'::jsonb)
    into result from bbme_staging.receipts r join bbme_staging.messages m on m.id = r.message_id
    where m.sender = actor and m.id in (select value::bigint from jsonb_array_elements_text(args->'ids'));
  when 'peers' then
    select coalesce(jsonb_agg(peer), '[]'::jsonb) into result from (
      select recipient as peer from bbme_staging.messages where sender = actor
      union
      select sender from bbme_staging.messages where recipient = actor
    ) q;
  when 'migration-code' then
    result := to_jsonb(exists (
      select 1 from bbme_staging.messages
      where sender = args->>'from' and recipient = actor and body = args->>'code'
        and sent >= (args->>'since')::bigint
    ));
  when 'delete-account-chat' then
    perform pg_advisory_xact_lock(684857431);
    delete from bbme_staging.receipts where message_id in
      (select id from bbme_staging.messages where actor in (sender, recipient));
    delete from bbme_staging.message_media_chunks where id in
      (select id from bbme_staging.messages where actor in (sender, recipient));
    delete from bbme_staging.message_media where id in
      (select id from bbme_staging.messages where actor in (sender, recipient));
    delete from bbme_staging.messages where actor in (sender, recipient);
    delete from bbme_staging.story_chunks where story_id in
      (select id from bbme_staging.stories where author=actor);
    delete from bbme_staging.stories where author=actor;
    delete from bbme_staging.avatars where pin=actor;
    result := 'true'::jsonb;
  else
    raise exception 'Unknown chat action';
  end case;
  return coalesce(result, 'null'::jsonb);
end;
$$;

revoke all on function public.bbme_chat(text, text, jsonb) from public, anon, authenticated;
grant execute on function public.bbme_chat(text, text, jsonb) to service_role;
notify pgrst, 'reload schema';
commit;
