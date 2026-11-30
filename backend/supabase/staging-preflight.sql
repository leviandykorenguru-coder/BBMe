begin read only;

with expected(name) as (
  values ('messages'), ('receipts'), ('message_media'), ('message_media_chunks'),
         ('avatars'), ('stories'), ('story_chunks')
)
select expected.name,
       relation.oid is not null as table_exists,
       relation.relrowsecurity as rls_enabled,
       case when relation.oid is not null then
         has_table_privilege('anon', relation.oid, 'SELECT, INSERT, UPDATE, DELETE')
       end as anon_has_table_grants,
       case when relation.oid is not null then
         has_table_privilege('authenticated', relation.oid, 'SELECT, INSERT, UPDATE, DELETE')
       end as authenticated_has_table_grants,
       (select count(*) from pg_policies
        where schemaname = 'bbme_staging' and tablename = expected.name) as policy_count
from expected
left join pg_namespace as namespace on namespace.nspname = 'bbme_staging'
left join pg_class as relation on relation.relnamespace = namespace.oid
  and relation.relname = expected.name and relation.relkind in ('r', 'p')
order by expected.name;

select 'messages' as table_name, count(*) as row_count from bbme_staging.messages
union all select 'receipts', count(*) from bbme_staging.receipts
union all select 'message_media', count(*) from bbme_staging.message_media
union all select 'message_media_chunks', count(*) from bbme_staging.message_media_chunks
union all select 'avatars', count(*) from bbme_staging.avatars
union all select 'stories', count(*) from bbme_staging.stories
union all select 'story_chunks', count(*) from bbme_staging.story_chunks;

rollback;
