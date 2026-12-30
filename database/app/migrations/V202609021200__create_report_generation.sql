-- RM-04 P0 immutable deterministic report metadata; content stays in application storage.

CREATE TABLE rpglema_report (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  report_no VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  report_name VARCHAR(128) NOT NULL,
  report_type VARCHAR(32) NOT NULL,
  renderer_version VARCHAR(32) NOT NULL,
  report_status VARCHAR(32) NOT NULL,
  project_code VARCHAR(64) NOT NULL,
  project_name VARCHAR(128) NOT NULL,
  generated_by BIGINT NOT NULL,
  generated_time DATETIME NOT NULL,
  relation_projection_version VARCHAR(32) NOT NULL,
  relation_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  input_descriptor VARCHAR(2000) NOT NULL,
  input_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  markdown_object_key VARCHAR(1000) NOT NULL,
  markdown_bytes BIGINT NOT NULL,
  markdown_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  html_object_key VARCHAR(1000) NOT NULL,
  html_bytes BIGINT NOT NULL,
  html_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  rendered_evidence_rows INT NOT NULL DEFAULT 0,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_report_no (tenant_id, report_no),
  KEY idx_rpglema_report_project_time (tenant_id, project_id, generated_time, id),
  KEY idx_rpglema_report_project_task (tenant_id, project_id, task_id, id),
  KEY idx_rpglema_report_project_type (tenant_id, project_id, report_type, id),
  CONSTRAINT chk_rpglema_report_type CHECK (report_type IN ('SUMMARY', 'CALL', 'DATA_ACCESS')),
  CONSTRAINT chk_rpglema_report_version CHECK (renderer_version IN ('REPORT-1')),
  CONSTRAINT chk_rpglema_report_status CHECK (report_status IN ('COMPLETED')),
  CONSTRAINT chk_rpglema_report_sizes CHECK (
    markdown_bytes > 0 AND html_bytes > 0 AND rendered_evidence_rows >= 0
  ),
  CONSTRAINT chk_rpglema_report_digests CHECK (
    CHAR_LENGTH(relation_digest) = 64 AND relation_digest = LOWER(relation_digest)
    AND CHAR_LENGTH(input_digest) = 64 AND input_digest = LOWER(input_digest)
    AND CHAR_LENGTH(markdown_digest) = 64 AND markdown_digest = LOWER(markdown_digest)
    AND CHAR_LENGTH(html_digest) = 64 AND html_digest = LOWER(html_digest)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA immutable generated report metadata';
