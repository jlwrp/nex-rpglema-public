-- RM-09 deterministic risk projection and manual handling overlay.

CREATE TABLE rpglema_risk_projection_manifest (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  projection_version VARCHAR(32) NOT NULL,
  projection_status VARCHAR(32) NOT NULL,
  relation_manifest_id BIGINT NOT NULL,
  lineage_manifest_id BIGINT NOT NULL,
  rule_manifest_id BIGINT NOT NULL,
  risk_count INT NOT NULL DEFAULT 0,
  risk_score DECIMAL(5,2) NOT NULL DEFAULT 0,
  risk_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_risk_manifest_task (tenant_id, task_id),
  KEY idx_rpglema_risk_manifest_project (tenant_id, project_id, task_id),
  CONSTRAINT chk_rpglema_risk_manifest_status CHECK (projection_status = 'COMPLETED'),
  CONSTRAINT chk_rpglema_risk_manifest_values CHECK (risk_count >= 0 AND risk_score >= 0 AND risk_score <= 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable RISK-1 projection manifest';

CREATE TABLE rpglema_risk_candidate (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  source_file_id BIGINT DEFAULT NULL, owner_program_id BIGINT DEFAULT NULL,
  risk_ordinal INT NOT NULL, risk_no VARCHAR(64) NOT NULL,
  risk_category VARCHAR(32) NOT NULL, risk_level VARCHAR(16) NOT NULL,
  risk_title VARCHAR(255) NOT NULL, risk_description VARCHAR(1000) NOT NULL,
  impact VARCHAR(1000) DEFAULT NULL, suggestion VARCHAR(1000) DEFAULT NULL,
  evidence_type VARCHAR(32) NOT NULL, evidence_id BIGINT NOT NULL,
  source_line INT DEFAULT NULL, statement_text MEDIUMTEXT DEFAULT NULL,
  confidence VARCHAR(16) NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_risk_no (tenant_id, risk_no),
  UNIQUE KEY uk_rpglema_risk_evidence (tenant_id, task_id, evidence_type, evidence_id),
  KEY idx_rpglema_risk_task (tenant_id, project_id, task_id, risk_ordinal),
  CONSTRAINT chk_rpglema_risk_ordinal CHECK (risk_ordinal > 0),
  CONSTRAINT chk_rpglema_risk_category CHECK (risk_category IN ('PARSE_COMPLETENESS','DEPENDENCY','DYNAMIC','DATA','LINEAGE','RULE','MIGRATION','TEST')),
  CONSTRAINT chk_rpglema_risk_level CHECK (risk_level IN ('CRITICAL','HIGH','MEDIUM','LOW')),
  CONSTRAINT chk_rpglema_risk_confidence CHECK (confidence IN ('HIGH','MEDIUM','LOW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA immutable deterministic risk candidate';

CREATE TABLE rpglema_risk_decision (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL, candidate_id BIGINT NOT NULL,
  decision_status VARCHAR(16) NOT NULL, manual_level VARCHAR(16) DEFAULT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL, handled_by BIGINT NOT NULL, handled_time DATETIME NOT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_risk_decision_candidate (tenant_id, candidate_id),
  KEY idx_rpglema_risk_decision_task (tenant_id, project_id, task_id, decision_status),
  CONSTRAINT chk_rpglema_risk_decision_status CHECK (decision_status IN ('CONFIRMED','IGNORED','RESOLVED')),
  CONSTRAINT chk_rpglema_risk_decision_level CHECK (manual_level IS NULL OR manual_level IN ('CRITICAL','HIGH','MEDIUM','LOW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA manual handling overlay for immutable risk candidates';
