-- RM-04 P0 immutable task-scoped relation projection from LIGHT-1 snapshots.

CREATE TABLE rpglema_relation_projection_manifest (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  projection_version VARCHAR(32) NOT NULL,
  projection_status VARCHAR(32) NOT NULL,
  copy_relation_count INT NOT NULL DEFAULT 0,
  call_relation_count INT NOT NULL DEFAULT 0,
  file_access_relation_count INT NOT NULL DEFAULT 0,
  db_file_relation_count INT NOT NULL DEFAULT 0,
  total_relation_count INT NOT NULL DEFAULT 0,
  relation_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_relation_manifest_task (tenant_id, task_id),
  KEY idx_rpglema_relation_manifest_project (tenant_id, project_id, task_id),
  CONSTRAINT chk_rpglema_relation_manifest_status CHECK (projection_status IN ('COMPLETED')),
  CONSTRAINT chk_rpglema_relation_manifest_counts CHECK (
    copy_relation_count >= 0 AND call_relation_count >= 0
    AND file_access_relation_count >= 0 AND db_file_relation_count >= 0
    AND total_relation_count = copy_relation_count + call_relation_count
      + file_access_relation_count + db_file_relation_count
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA relation projection manifest';

CREATE TABLE rpglema_copy_relation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  source_file_id BIGINT NOT NULL,
  upload_batch_id BIGINT NOT NULL,
  parse_result_id BIGINT NOT NULL,
  parser_version VARCHAR(32) NOT NULL,
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  fact_ordinal INT NOT NULL,
  owner_program_id BIGINT DEFAULT NULL,
  reference_name VARCHAR(255) NOT NULL,
  qualified_name VARCHAR(255) NOT NULL,
  source_line INT NOT NULL,
  resolution_status VARCHAR(16) NOT NULL,
  candidate_count INT NOT NULL DEFAULT 0,
  target_source_file_id BIGINT DEFAULT NULL,
  target_parse_result_id BIGINT DEFAULT NULL,
  target_source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  analysis_source VARCHAR(32) NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_copy_relation_fact (tenant_id, task_id, parse_result_id, fact_ordinal),
  KEY idx_rpglema_copy_relation_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_copy_relation_owner (tenant_id, task_id, owner_program_id),
  CONSTRAINT chk_rpglema_copy_relation_fact CHECK (fact_ordinal > 0 AND source_line > 0 AND candidate_count >= 0),
  CONSTRAINT chk_rpglema_copy_relation_resolution CHECK (
    resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
    AND ((resolution_status = 'RESOLVED' AND candidate_count = 1
      AND target_source_file_id IS NOT NULL AND target_parse_result_id IS NOT NULL
      AND target_source_checksum IS NOT NULL)
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL
      AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL
      AND target_source_checksum IS NULL))
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA COPY relation facts';

CREATE TABLE rpglema_call_relation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL, source_file_id BIGINT NOT NULL,
  upload_batch_id BIGINT NOT NULL, parse_result_id BIGINT NOT NULL,
  parser_version VARCHAR(32) NOT NULL,
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  fact_ordinal INT NOT NULL, caller_program_id BIGINT NOT NULL, caller_procedure_id BIGINT DEFAULT NULL,
  call_name VARCHAR(255) NOT NULL, call_type VARCHAR(16) NOT NULL, source_line INT NOT NULL,
  resolution_status VARCHAR(16) NOT NULL, candidate_count INT NOT NULL DEFAULT 0,
  target_kind VARCHAR(16) DEFAULT NULL, target_program_id BIGINT DEFAULT NULL,
  target_procedure_id BIGINT DEFAULT NULL, target_source_file_id BIGINT DEFAULT NULL,
  target_parse_result_id BIGINT DEFAULT NULL,
  target_source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  analysis_source VARCHAR(32) NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_call_relation_fact (tenant_id, task_id, parse_result_id, fact_ordinal),
  KEY idx_rpglema_call_relation_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_call_relation_caller (tenant_id, task_id, caller_program_id),
  CONSTRAINT chk_rpglema_call_relation_fact CHECK (fact_ordinal > 0 AND source_line > 0 AND candidate_count >= 0),
  CONSTRAINT chk_rpglema_call_relation_type CHECK (call_type IN ('CALL', 'CALLP', 'CL_CALL', 'SBMJOB')),
  CONSTRAINT chk_rpglema_call_relation_resolution CHECK (
    resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
    AND ((resolution_status = 'RESOLVED' AND candidate_count = 1
      AND target_kind IN ('PROGRAM', 'PROCEDURE') AND target_source_file_id IS NOT NULL
      AND target_parse_result_id IS NOT NULL AND target_source_checksum IS NOT NULL
      AND ((target_kind = 'PROGRAM' AND target_program_id IS NOT NULL AND target_procedure_id IS NULL)
        OR (target_kind = 'PROCEDURE' AND target_program_id IS NULL AND target_procedure_id IS NOT NULL)))
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1 AND target_kind IS NULL
      AND target_program_id IS NULL AND target_procedure_id IS NULL AND target_source_file_id IS NULL
      AND target_parse_result_id IS NULL AND target_source_checksum IS NULL))
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA call relation facts';

CREATE TABLE rpglema_file_access_relation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL, source_file_id BIGINT NOT NULL,
  upload_batch_id BIGINT NOT NULL, parse_result_id BIGINT NOT NULL,
  parser_version VARCHAR(32) NOT NULL,
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  fact_ordinal INT NOT NULL, caller_program_id BIGINT NOT NULL, caller_procedure_id BIGINT DEFAULT NULL,
  object_name VARCHAR(255) NOT NULL, access_type VARCHAR(32) NOT NULL,
  operation VARCHAR(32) NOT NULL, source_line INT NOT NULL,
  resolution_status VARCHAR(16) NOT NULL, candidate_count INT NOT NULL DEFAULT 0,
  target_db_file_id BIGINT DEFAULT NULL, target_source_file_id BIGINT DEFAULT NULL,
  target_parse_result_id BIGINT DEFAULT NULL,
  target_source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  analysis_source VARCHAR(32) NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_file_access_fact (tenant_id, task_id, parse_result_id, fact_ordinal),
  KEY idx_rpglema_file_access_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_file_access_caller (tenant_id, task_id, caller_program_id),
  CONSTRAINT chk_rpglema_file_access_fact CHECK (fact_ordinal > 0 AND source_line > 0 AND candidate_count >= 0),
  CONSTRAINT chk_rpglema_file_access_resolution CHECK (
    resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
    AND ((resolution_status = 'RESOLVED' AND candidate_count = 1 AND target_db_file_id IS NOT NULL
      AND target_source_file_id IS NOT NULL AND target_parse_result_id IS NOT NULL
      AND target_source_checksum IS NOT NULL)
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0 AND target_db_file_id IS NULL
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1 AND target_db_file_id IS NULL
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL AND target_source_checksum IS NULL))
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA file access relation facts';

CREATE TABLE rpglema_db_file_relation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL, source_file_id BIGINT NOT NULL,
  upload_batch_id BIGINT NOT NULL, parse_result_id BIGINT NOT NULL,
  parser_version VARCHAR(32) NOT NULL,
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  fact_ordinal INT NOT NULL, source_db_file_id BIGINT NOT NULL,
  reference_name VARCHAR(255) NOT NULL, relation_type VARCHAR(32) NOT NULL, source_line INT NOT NULL,
  resolution_status VARCHAR(16) NOT NULL, candidate_count INT NOT NULL DEFAULT 0,
  target_db_file_id BIGINT DEFAULT NULL, target_source_file_id BIGINT DEFAULT NULL,
  target_parse_result_id BIGINT DEFAULT NULL,
  target_source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  analysis_source VARCHAR(32) NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_db_file_relation_fact (tenant_id, task_id, parse_result_id, fact_ordinal),
  KEY idx_rpglema_db_file_relation_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_db_file_relation_source (tenant_id, task_id, source_db_file_id),
  CONSTRAINT chk_rpglema_db_file_relation_fact CHECK (fact_ordinal > 0 AND source_line > 0 AND candidate_count >= 0),
  CONSTRAINT chk_rpglema_db_file_relation_type CHECK (relation_type IN ('LF_BASED_ON_PF')),
  CONSTRAINT chk_rpglema_db_file_relation_resolution CHECK (
    resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
    AND ((resolution_status = 'RESOLVED' AND candidate_count = 1 AND target_db_file_id IS NOT NULL
      AND target_source_file_id IS NOT NULL AND target_parse_result_id IS NOT NULL
      AND target_source_checksum IS NOT NULL)
    OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0 AND target_db_file_id IS NULL
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL AND target_source_checksum IS NULL)
    OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1 AND target_db_file_id IS NULL
      AND target_source_file_id IS NULL AND target_parse_result_id IS NULL AND target_source_checksum IS NULL))
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA LF to PF relation facts';
