-- RELATION-3 records dependency identity without inventing local source targets.
-- Existing rows retain NULL category and their immutable historical evidence.
ALTER TABLE rpglema_call_relation
  ADD COLUMN call_category VARCHAR(16) DEFAULT NULL AFTER call_type,
  DROP CHECK chk_rpglema_call_relation_resolution,
  ADD CONSTRAINT chk_rpglema_call_category CHECK (
    call_category IS NULL OR call_category IN ('LOCAL', 'DYNAMIC', 'SYSTEM', 'UNKNOWN_EXTERNAL')
  ),
  ADD CONSTRAINT chk_rpglema_call_relation_resolution CHECK (
    (resolution_status = 'RESOLVED' AND candidate_count = 1
      AND target_kind IN ('PROGRAM', 'PROCEDURE') AND target_source_file_id IS NOT NULL
      AND target_parse_result_id IS NOT NULL AND target_source_checksum IS NOT NULL
      AND ((target_kind = 'PROGRAM' AND target_program_id IS NOT NULL AND target_procedure_id IS NULL)
        OR (target_kind = 'PROCEDURE' AND target_program_id IS NULL AND target_procedure_id IS NOT NULL)))
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'EXTERNAL' AND candidate_count = 0
      AND call_category IS NOT NULL AND call_category = 'SYSTEM'
      AND target_kind IS NOT NULL AND target_kind = 'SYSTEM_PROGRAM' AND call_type <> 'DYNAMIC'
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
  ),
  ADD CONSTRAINT chk_rpglema_call_category_semantics CHECK (
    call_category IS NULL OR
    (call_category = 'LOCAL' AND resolution_status IN ('RESOLVED', 'AMBIGUOUS')) OR
    (call_category = 'DYNAMIC' AND call_type = 'DYNAMIC' AND resolution_status = 'UNRESOLVED') OR
    (call_category = 'SYSTEM' AND resolution_status = 'EXTERNAL' AND target_kind = 'SYSTEM_PROGRAM') OR
    (call_category = 'UNKNOWN_EXTERNAL' AND call_type <> 'DYNAMIC' AND resolution_status = 'UNRESOLVED')
  );

ALTER TABLE rpglema_report
  DROP CHECK chk_rpglema_report_version,
  ADD CONSTRAINT chk_rpglema_report_version CHECK (renderer_version IN ('REPORT-1', 'REPORT-2', 'REPORT-3'));
