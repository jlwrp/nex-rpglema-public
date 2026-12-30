-- A MySQL CHECK succeeds for UNKNOWN as well as TRUE. Database-subject evidence
-- must therefore reject NULL resolution explicitly, independently of the
-- existing detailed candidate/ID constraint. Preserve the original migration.
ALTER TABLE rpglema_lineage_evidence
  ADD CONSTRAINT chk_rpglema_lineage_database_resolution_required CHECK (
    relation_type NOT IN ('FILE_FIELD_USE', 'DATA_WRITE') OR resolution_status IS NOT NULL
  );
