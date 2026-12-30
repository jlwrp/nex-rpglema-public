-- RP-CORE-01: new-task evidence only; historical rows remain NULL, no backfill.
ALTER TABLE rpglema_source_parse_result
  ADD COLUMN result_digest CHAR(64) NULL;
ALTER TABLE rpglema_db_field_model
  ADD COLUMN data_type VARCHAR(16) NULL,
  ADD COLUMN field_text VARCHAR(512) NULL,
  ADD COLUMN record_format VARCHAR(64) NULL;
ALTER TABLE rpglema_file_access_relation
  ADD COLUMN dynamic_flag BIT(1) NULL,
  ADD COLUMN access_dialect VARCHAR(8) NULL,
  ADD COLUMN qualified_object_name VARCHAR(255) NULL,
  ADD COLUMN record_format VARCHAR(64) NULL,
  ADD CONSTRAINT chk_rpglema_access_dialect CHECK (access_dialect IS NULL OR access_dialect IN ('RPG','SQL','CL'));
-- The source parser's unquoted CALL operand is a dynamic target, never a resolved program name.
ALTER TABLE rpglema_call_relation
  DROP CHECK chk_rpglema_call_relation_type,
  ADD CONSTRAINT chk_rpglema_call_relation_type CHECK
    (call_type IN ('CALL','CALLP','CL_CALL','SBMJOB','DYNAMIC')
      AND (call_type <> 'DYNAMIC' OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0
        AND target_kind IS NULL AND target_program_id IS NULL AND target_procedure_id IS NULL)));
