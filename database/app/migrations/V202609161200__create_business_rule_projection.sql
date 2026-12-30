-- RM-08 RULE-1 deterministic business-rule candidates and manual decisions.

CREATE TABLE rpglema_business_rule_projection_manifest (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  projection_version VARCHAR(32) NOT NULL,
  projection_status VARCHAR(32) NOT NULL,
  lineage_manifest_id BIGINT NOT NULL,
  lineage_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  candidate_count INT NOT NULL DEFAULT 0,
  rule_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_rule_manifest_task (tenant_id, task_id),
  KEY idx_rpglema_rule_manifest_project (tenant_id, project_id, task_id),
  CONSTRAINT chk_rpglema_rule_manifest_status CHECK (projection_status = 'COMPLETED'),
  CONSTRAINT chk_rpglema_rule_manifest_count CHECK (candidate_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable RULE-1 projection manifest';

CREATE TABLE rpglema_business_rule_candidate (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  lineage_manifest_id BIGINT NOT NULL,
  lineage_evidence_id BIGINT NOT NULL,
  source_file_id BIGINT NOT NULL,
  owner_program_id BIGINT NOT NULL,
  owner_procedure_id BIGINT DEFAULT NULL,
  rule_ordinal INT NOT NULL,
  rule_no VARCHAR(64) NOT NULL,
  rule_type VARCHAR(32) NOT NULL,
  rule_title VARCHAR(255) NOT NULL,
  rule_summary VARCHAR(1000) NOT NULL,
  condition_text MEDIUMTEXT DEFAULT NULL,
  related_fields VARCHAR(1000) DEFAULT NULL,
  related_objects VARCHAR(1000) DEFAULT NULL,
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
  UNIQUE KEY uk_rpglema_rule_no (tenant_id, rule_no),
  UNIQUE KEY uk_rpglema_rule_evidence (tenant_id, task_id, lineage_evidence_id),
  KEY idx_rpglema_rule_task (tenant_id, project_id, task_id, rule_ordinal),
  KEY idx_rpglema_rule_program (tenant_id, task_id, owner_program_id),
  CONSTRAINT chk_rpglema_rule_ordinal CHECK (rule_ordinal > 0 AND start_line > 0 AND end_line >= start_line),
  CONSTRAINT chk_rpglema_rule_type CHECK (
    rule_type IN ('VALIDATION', 'CALCULATION', 'STATUS', 'EXCEPTION', 'CONDITION', 'DATA_WRITE')
  ),
  CONSTRAINT chk_rpglema_rule_certainty CHECK (certainty IN ('HIGH', 'MEDIUM', 'LOW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable deterministic business-rule candidate';

CREATE TABLE rpglema_business_rule_decision (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  candidate_id BIGINT NOT NULL,
  decision_status VARCHAR(16) NOT NULL,
  manual_title VARCHAR(255) DEFAULT NULL,
  manual_summary VARCHAR(1000) DEFAULT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL,
  decided_by BIGINT NOT NULL,
  decided_time DATETIME NOT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_rule_decision_candidate (tenant_id, candidate_id),
  KEY idx_rpglema_rule_decision_task (tenant_id, project_id, task_id, decision_status),
  CONSTRAINT chk_rpglema_rule_decision_status CHECK (
    decision_status IN ('CONFIRMED', 'REJECTED')
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA manual decision overlay for immutable rule candidates';
