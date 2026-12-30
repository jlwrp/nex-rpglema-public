-- Additive LIGHT-4 / RELATION-4 evidence. Historical rows are not backfilled.
ALTER TABLE rpglema_program_model
  ADD COLUMN model_role VARCHAR(16) DEFAULT NULL,
  ADD COLUMN analysis_scope VARCHAR(32) DEFAULT NULL,
  ADD COLUMN source_relative_path VARCHAR(1024) DEFAULT NULL,
  ADD COLUMN model_evidence VARCHAR(128) DEFAULT NULL,
  ADD CONSTRAINT chk_rpglema_program_scope CHECK (analysis_scope IS NULL OR analysis_scope IN ('STATIC_ANALYSIS', 'IDENTIFICATION_ONLY'));
ALTER TABLE rpglema_procedure_model ADD COLUMN exported BIT DEFAULT NULL;
ALTER TABLE rpglema_db_file_model ADD COLUMN lf_access_path_json MEDIUMTEXT DEFAULT NULL;
ALTER TABLE rpglema_db_field_model
  ADD COLUMN key_direction VARCHAR(4) DEFAULT NULL,
  ADD COLUMN key_ordinal INT DEFAULT NULL,
  ADD CONSTRAINT chk_rpglema_key_direction CHECK (key_direction IS NULL OR key_direction IN ('ASC', 'DESC'));
ALTER TABLE rpglema_call_relation
  ADD COLUMN external_name VARCHAR(255) DEFAULT NULL,
  ADD COLUMN external_binding VARCHAR(32) DEFAULT NULL,
  ADD COLUMN prototype_line INT DEFAULT NULL,
  ADD COLUMN prototype_source_path VARCHAR(1024) DEFAULT NULL,
  DROP CHECK chk_rpglema_call_relation_resolution,
  DROP CHECK chk_rpglema_call_category_semantics,
  ADD CONSTRAINT chk_rpglema_call_relation_resolution CHECK (
    (resolution_status = 'RESOLVED' AND candidate_count = 1
      AND target_kind IN ('PROGRAM', 'MODULE', 'PROCEDURE') AND target_source_file_id IS NOT NULL
      AND target_parse_result_id IS NOT NULL AND target_source_checksum IS NOT NULL
      AND ((target_kind IN ('PROGRAM', 'MODULE') AND target_program_id IS NOT NULL AND target_procedure_id IS NULL)
        OR (target_kind = 'PROCEDURE' AND target_program_id IS NULL AND target_procedure_id IS NOT NULL)))
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'EXTERNAL' AND candidate_count = 0
      AND call_category IS NOT NULL AND call_category = 'SYSTEM'
      AND target_kind IN ('SYSTEM_PROGRAM', 'RUNTIME_FUNCTION', 'COMPILER_BUILTIN') AND call_type <> 'DYNAMIC'
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
  ),
  ADD CONSTRAINT chk_rpglema_call_category_semantics CHECK (
    call_category IS NULL OR
    (call_category = 'LOCAL' AND resolution_status IN ('RESOLVED', 'AMBIGUOUS')) OR
    (call_category = 'DYNAMIC' AND call_type = 'DYNAMIC' AND resolution_status = 'UNRESOLVED') OR
    (call_category = 'SYSTEM' AND resolution_status = 'EXTERNAL' AND target_kind IN ('SYSTEM_PROGRAM', 'RUNTIME_FUNCTION', 'COMPILER_BUILTIN')) OR
    (call_category = 'UNKNOWN_EXTERNAL' AND call_type <> 'DYNAMIC' AND resolution_status = 'UNRESOLVED')
  );
ALTER TABLE rpglema_report
  DROP CHECK chk_rpglema_report_version,
  ADD CONSTRAINT chk_rpglema_report_version CHECK (renderer_version IN ('REPORT-1', 'REPORT-2', 'REPORT-3', 'REPORT-4'));
