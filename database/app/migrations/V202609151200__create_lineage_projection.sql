-- RM-07B1 immutable LINEAGE-1 projection from same-task SEMANTIC-1 evidence and models.

CREATE TABLE rpglema_lineage_projection_manifest (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  projection_version VARCHAR(32) NOT NULL,
  projection_status VARCHAR(32) NOT NULL,
  semantic_snapshot_count INT NOT NULL DEFAULT 0,
  assign_count INT NOT NULL DEFAULT 0,
  compute_count INT NOT NULL DEFAULT 0,
  condition_count INT NOT NULL DEFAULT 0,
  param_count INT NOT NULL DEFAULT 0,
  output_count INT NOT NULL DEFAULT 0,
  field_use_count INT NOT NULL DEFAULT 0,
  data_write_count INT NOT NULL DEFAULT 0,
  total_evidence_count INT NOT NULL DEFAULT 0,
  lineage_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_lineage_manifest_task (tenant_id, task_id),
  KEY idx_rpglema_lineage_manifest_project (tenant_id, project_id, task_id),
  CONSTRAINT chk_rpglema_lineage_manifest_status CHECK (projection_status IN ('COMPLETED')),
  CONSTRAINT chk_rpglema_lineage_manifest_counts CHECK (
    semantic_snapshot_count >= 0 AND assign_count >= 0 AND compute_count >= 0
    AND condition_count >= 0 AND param_count >= 0 AND output_count >= 0
    AND field_use_count >= 0 AND data_write_count >= 0
    AND total_evidence_count = assign_count + compute_count + condition_count
      + param_count + output_count + field_use_count + data_write_count
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable lineage projection manifest';

CREATE TABLE rpglema_lineage_evidence (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  source_file_id BIGINT NOT NULL,
  upload_batch_id BIGINT NOT NULL,
  parse_result_id BIGINT NOT NULL,
  semantic_snapshot_id BIGINT NOT NULL,
  semantic_version VARCHAR(32) NOT NULL,
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  fact_ordinal INT NOT NULL,
  owner_program_id BIGINT NOT NULL,
  owner_procedure_id BIGINT DEFAULT NULL,
  relation_type VARCHAR(32) NOT NULL,
  edge_role VARCHAR(32) NOT NULL,
  traversable_flag BIT(1) NOT NULL DEFAULT b'0',
  source_kind VARCHAR(32) DEFAULT NULL,
  source_name VARCHAR(255) DEFAULT NULL,
  target_kind VARCHAR(32) DEFAULT NULL,
  target_name VARCHAR(255) DEFAULT NULL,
  resolved_db_file_id BIGINT DEFAULT NULL,
  resolved_db_field_id BIGINT DEFAULT NULL,
  resolution_status VARCHAR(16) DEFAULT NULL,
  candidate_count INT NOT NULL DEFAULT 0,
  expression_text MEDIUMTEXT DEFAULT NULL,
  start_line INT NOT NULL,
  end_line INT NOT NULL,
  statement_text MEDIUMTEXT NOT NULL,
  evidence_source VARCHAR(32) NOT NULL,
  certainty VARCHAR(16) NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_lineage_fact
    (tenant_id, task_id, semantic_snapshot_id, fact_ordinal),
  KEY idx_rpglema_lineage_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_lineage_program (tenant_id, task_id, owner_program_id, owner_procedure_id),
  KEY idx_rpglema_lineage_db_field (tenant_id, task_id, resolved_db_field_id),
  CONSTRAINT chk_rpglema_lineage_fact CHECK (
    fact_ordinal > 0 AND start_line > 0 AND end_line >= start_line AND candidate_count >= 0
  ),
  CONSTRAINT chk_rpglema_lineage_type CHECK (
    relation_type IN ('ASSIGN', 'COMPUTE', 'CONDITION', 'PARAM', 'OUTPUT',
      'FILE_FIELD_USE', 'DATA_WRITE')
  ),
  CONSTRAINT chk_rpglema_lineage_role CHECK (
    (relation_type IN ('ASSIGN', 'COMPUTE', 'PARAM', 'OUTPUT')
      AND edge_role = 'DATA_FLOW' AND traversable_flag = b'1')
    OR (relation_type = 'CONDITION' AND edge_role = 'CONTROL_USE' AND traversable_flag = b'0')
    OR (relation_type = 'FILE_FIELD_USE' AND edge_role = 'FIELD_USE' AND traversable_flag = b'0')
    OR (relation_type = 'DATA_WRITE' AND edge_role = 'WRITE_SINK' AND traversable_flag = b'0')
  ),
  CONSTRAINT chk_rpglema_lineage_resolution CHECK (
    (relation_type NOT IN ('FILE_FIELD_USE', 'DATA_WRITE')
      AND resolution_status IS NULL AND candidate_count = 0
      AND resolved_db_file_id IS NULL AND resolved_db_field_id IS NULL)
    OR (relation_type = 'FILE_FIELD_USE' AND resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
      AND ((resolution_status = 'RESOLVED' AND candidate_count = 1
        AND resolved_db_file_id IS NOT NULL AND resolved_db_field_id IS NOT NULL)
      OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0
        AND resolved_db_file_id IS NULL AND resolved_db_field_id IS NULL)
      OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1
        AND resolved_db_file_id IS NULL AND resolved_db_field_id IS NULL)))
    OR (relation_type = 'DATA_WRITE' AND resolution_status IN ('RESOLVED', 'UNRESOLVED', 'AMBIGUOUS')
      AND ((resolution_status = 'RESOLVED' AND candidate_count = 1
        AND resolved_db_file_id IS NOT NULL AND resolved_db_field_id IS NULL)
      OR (resolution_status = 'UNRESOLVED' AND candidate_count = 0
        AND resolved_db_file_id IS NULL AND resolved_db_field_id IS NULL)
      OR (resolution_status = 'AMBIGUOUS' AND candidate_count > 1
        AND resolved_db_file_id IS NULL AND resolved_db_field_id IS NULL)))
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable LINEAGE-1 evidence';
