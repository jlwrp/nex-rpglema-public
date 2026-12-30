-- RM-07A immutable SEMANTIC-1 evidence snapshots derived from application-owned RPGLE sources.

CREATE TABLE rpglema_semantic_snapshot (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL COMMENT 'Project ID',
  task_id BIGINT NOT NULL COMMENT 'Analysis task ID',
  source_file_id BIGINT NOT NULL COMMENT 'Source file ID',
  upload_batch_id BIGINT NOT NULL COMMENT 'Immutable source upload batch ID',
  parse_result_id BIGINT NOT NULL COMMENT 'Owning LIGHT-1 parse result ID',
  semantic_version VARCHAR(32) NOT NULL COMMENT 'Semantic evidence compatibility version',
  source_checksum CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  object_name VARCHAR(255) NOT NULL,
  object_type VARCHAR(32) NOT NULL,
  extraction_status VARCHAR(32) NOT NULL COMMENT 'SUCCESS or PARTIAL',
  fact_count INT NOT NULL DEFAULT 0,
  diagnostic_count INT NOT NULL DEFAULT 0,
  semantic_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  result_json MEDIUMTEXT DEFAULT NULL COMMENT 'Immutable ordered semantic facts',
  error_code VARCHAR(64) DEFAULT NULL COMMENT 'Sanitized bounded diagnostic code',
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_semantic_task_source (tenant_id, task_id, source_file_id),
  KEY idx_rpglema_semantic_project_task (tenant_id, project_id, task_id),
  KEY idx_rpglema_semantic_source_version
    (tenant_id, source_file_id, semantic_version, source_checksum),
  KEY idx_rpglema_semantic_parse_result (tenant_id, parse_result_id),
  CONSTRAINT chk_rpglema_semantic_status CHECK (extraction_status IN ('SUCCESS', 'PARTIAL')),
  CONSTRAINT chk_rpglema_semantic_counts CHECK (fact_count >= 0 AND diagnostic_count >= 0),
  CONSTRAINT chk_rpglema_semantic_payload CHECK (
    (extraction_status = 'SUCCESS' AND semantic_digest IS NOT NULL AND result_json IS NOT NULL
      AND diagnostic_count = 0 AND error_code IS NULL)
    OR
    (extraction_status = 'PARTIAL' AND semantic_digest IS NULL AND result_json IS NULL
      AND diagnostic_count > 0 AND error_code IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable SEMANTIC-1 evidence snapshot';
