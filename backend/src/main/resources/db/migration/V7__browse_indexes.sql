-- Public browse always filters status IN ('ACTIVE', 'HANDOVER_PENDING') and sorts newest first.
-- With two status values, the (type, status, created_at) index cannot return rows already in sort order, so
-- PostgreSQL read every public row and sorted them (measured: 42k rows for one page at 100k reports).
-- Partial indexes with the browse predicate return rows pre-sorted, so LIMIT stops after one page.
CREATE INDEX ix_reports_public_created ON reports (created_at DESC, id DESC)
    WHERE status IN ('ACTIVE', 'HANDOVER_PENDING');
CREATE INDEX ix_reports_public_type_created ON reports (type, created_at DESC, id DESC)
    WHERE status IN ('ACTIVE', 'HANDOVER_PENDING');
-- Superseded by ix_reports_public_type_created for browse; the owner's own lists use ix_reports_owner.
DROP INDEX ix_reports_browse_created;
