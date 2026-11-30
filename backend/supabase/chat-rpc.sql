begin;

-- Reserve IDs above existing Android sync cursors without changing the tables.
create sequence if not exists bbme_staging.chat_id_seq
  start with 1000000000000 maxvalue 9007199254740991;

alter table bbme_staging.messages add column if not exists removed_id bigint;

create or replace function public.bbme_chat(action text, actor text, args jsonb)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog
as $$
declare
  msg bbme_staging.messages;
  result jsonb;
  attachment text := coalesce(args->>'media', '');
  ids bigint[];
  stamp bigint := floor(extract(epoch from clock_timestamp()) * 1000);
begin
  case action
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
      where m.id > (args->>'after')::bigint and actor in (m.sender, m.recipient)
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
