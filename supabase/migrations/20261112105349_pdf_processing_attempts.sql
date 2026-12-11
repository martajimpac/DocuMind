-- Attempt limit and new file errors for PDF processing (feature: pdf-processing, SPEC RF-06, RF-11).
-- A source cut off 3 times (for example, the server ran out of memory with it) ends in
-- error 'processing_failed' instead of blocking the queue forever. A PDF missing from
-- Storage ends in error 'file_missing'. Neither can be retried.

-- ---------------------------------------------------------------------------
-- Columns and reasons
-- ---------------------------------------------------------------------------

alter table public.documents
    -- How many times the backend has claimed the source since it was created or retried.
    add column processing_claims integer not null default 0 check (processing_claims >= 0);

alter table public.documents drop constraint documents_error_reason_check;
alter table public.documents add constraint documents_error_reason_check
    check (error_reason in ('no_text', 'too_many_pages', 'processing_failed', 'file_missing', 'temporary'));

-- Users still cannot set processing columns: their insert grant lists only the
-- original columns (migration pdf_processing), so processing_claims is excluded.

-- ---------------------------------------------------------------------------
-- Claim: first give up on candidates already claimed 3 times, then take the next one.
-- ---------------------------------------------------------------------------

create or replace function public.claim_next_document()
returns table (id uuid, user_id uuid, storage_path text, processing_attempt uuid)
language plpgsql
security invoker
set search_path = ''
as $$
#variable_conflict use_column
begin
    update public.documents d
    set processing_status = 'error',
        error_reason = 'processing_failed',
        processing_attempt = null,
        processing_started_at = null
    where d.id in (
        select c.id
        from public.documents c
        where c.processing_claims >= 3
          and (c.processing_status = 'pending'
               or (c.processing_status = 'processing' and c.processing_started_at < now() - interval '30 minutes'))
        for update skip locked
    );

    return query
    with next_document as (
        select c.id
        from public.documents c
        where c.processing_claims < 3
          and (c.processing_status = 'pending'
               or (c.processing_status = 'processing' and c.processing_started_at < now() - interval '30 minutes'))
        order by c.created_at, c.id
        limit 1
        for update skip locked
    )
    update public.documents d
    set processing_status = 'processing',
        error_reason = null,
        processing_attempt = gen_random_uuid(),
        processing_started_at = now(),
        processing_claims = d.processing_claims + 1
    from next_document
    where d.id = next_document.id
    returning d.id, d.user_id, d.storage_path, d.processing_attempt;
end;
$$;

-- ---------------------------------------------------------------------------
-- Retry by the owner: same as before, and the attempt count starts again.
-- ---------------------------------------------------------------------------

create or replace function public.request_document_retry(p_document_id uuid, p_user_id uuid)
returns text
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_status text;
    v_reason text;
begin
    select d.processing_status, d.error_reason into v_status, v_reason
    from public.documents d
    where d.id = p_document_id and d.user_id = p_user_id
    for update;
    if not found then
        return 'not_found';
    end if;
    if v_status in ('pending', 'processing') then
        return 'accepted';
    end if;
    if v_status = 'error' and v_reason = 'temporary' then
        update public.documents
        set processing_status = 'pending', error_reason = null, processing_attempt = null,
            processing_started_at = null, processing_claims = 0
        where id = p_document_id;
        return 'accepted';
    end if;
    return 'not_retryable';
end;
$$;

-- create or replace keeps the existing grants; restated so this file reads on its own.
revoke execute on function public.claim_next_document() from public, anon, authenticated;
revoke execute on function public.request_document_retry(uuid, uuid) from public, anon, authenticated;
grant execute on function public.claim_next_document() to service_role;
grant execute on function public.request_document_retry(uuid, uuid) to service_role;
