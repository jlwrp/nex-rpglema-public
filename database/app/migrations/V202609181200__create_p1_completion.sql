-- RM-10 remaining P1 records, deterministic suggestions, roadmap and task-bound tags.
-- Empty application-owned tables only; no legacy import and no Platform-table write.

ALTER TABLE rpglema_report
  DROP CHECK chk_rpglema_report_type,
  ADD CONSTRAINT chk_rpglema_report_type
    CHECK (report_type IN ('SUMMARY', 'CALL', 'DATA_ACCESS', 'FULL'));

CREATE TABLE rpglema_ai_generation_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  target_type VARCHAR(32) NOT NULL, target_id BIGINT DEFAULT NULL,
  generation_type VARCHAR(32) NOT NULL,
  model_provider VARCHAR(64) DEFAULT NULL, model_name VARCHAR(128) DEFAULT NULL,
  prompt_summary VARCHAR(2000) DEFAULT NULL, output_content LONGTEXT DEFAULT NULL,
  source_refs JSON DEFAULT NULL,
  generation_status VARCHAR(16) NOT NULL, error_message VARCHAR(2000) DEFAULT NULL,
  confirm_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  retry_of_id BIGINT DEFAULT NULL,
  confirmed_by BIGINT DEFAULT NULL, confirmed_time DATETIME DEFAULT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  KEY idx_rpglema_ai_task (tenant_id, project_id, task_id, id),
  KEY idx_rpglema_ai_target (tenant_id, project_id, task_id, target_type, target_id),
  KEY idx_rpglema_ai_retry (tenant_id, retry_of_id),
  CONSTRAINT chk_rpglema_ai_target CHECK (target_type IN ('PROGRAM','RULE','RISK','MIGRATION','TEST','ROADMAP','REPORT')),
  CONSTRAINT chk_rpglema_ai_generation_type CHECK (generation_type IN ('SUMMARY','EXPLANATION','SUGGESTION')),
  CONSTRAINT chk_rpglema_ai_status CHECK (generation_status IN ('SUCCESS','FAILED','TIMEOUT','DISABLED')),
  CONSTRAINT chk_rpglema_ai_confirm CHECK (confirm_status IN ('PENDING','CONFIRMED','IGNORED')),
  CONSTRAINT chk_rpglema_ai_content CHECK (
    (generation_status = 'SUCCESS' AND output_content IS NOT NULL AND error_message IS NULL)
    OR (generation_status <> 'SUCCESS' AND output_content IS NULL)
  ),
  CONSTRAINT chk_rpglema_ai_confirmed CHECK (
    (confirm_status = 'PENDING' AND confirmed_by IS NULL AND confirmed_time IS NULL)
    OR (confirm_status <> 'PENDING' AND confirmed_by IS NOT NULL AND confirmed_time IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA append-only AI generation attempt and manual conclusion';

CREATE TABLE rpglema_migration_suggestion (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  suggestion_no VARCHAR(64) NOT NULL,
  source_type VARCHAR(16) NOT NULL, source_id BIGINT NOT NULL, source_name VARCHAR(128) NOT NULL,
  target_layer VARCHAR(16) NOT NULL,
  target_package VARCHAR(255) DEFAULT NULL, target_class_name VARCHAR(128) DEFAULT NULL,
  target_method_name VARCHAR(128) DEFAULT NULL,
  suggestion_content LONGTEXT NOT NULL, code_snippet LONGTEXT DEFAULT NULL,
  risk_note VARCHAR(2000) DEFAULT NULL,
  ai_generated_flag BIT(1) NOT NULL DEFAULT b'0', confidence VARCHAR(16) NOT NULL,
  confirm_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  confirmed_by BIGINT DEFAULT NULL, confirmed_time DATETIME DEFAULT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_migration_no (tenant_id, suggestion_no),
  KEY idx_rpglema_migration_task (tenant_id, project_id, task_id, target_layer, id),
  KEY idx_rpglema_migration_source (tenant_id, project_id, task_id, source_type, source_id),
  CONSTRAINT chk_rpglema_migration_source CHECK (source_type IN ('PROGRAM','DB_FILE','COPY')),
  CONSTRAINT chk_rpglema_migration_layer CHECK (target_layer IN ('SERVICE','CONTROLLER','ENTITY','MAPPER','DTO','CONSTANT')),
  CONSTRAINT chk_rpglema_migration_confidence CHECK (confidence IN ('HIGH','MEDIUM','LOW')),
  CONSTRAINT chk_rpglema_migration_confirm CHECK (confirm_status IN ('PENDING','CONFIRMED','IGNORED')),
  CONSTRAINT chk_rpglema_migration_confirmed CHECK (
    (confirm_status = 'PENDING' AND confirmed_by IS NULL AND confirmed_time IS NULL)
    OR (confirm_status <> 'PENDING' AND confirmed_by IS NOT NULL AND confirmed_time IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA task-scoped Java Spring migration suggestion';

CREATE TABLE rpglema_test_suggestion (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  case_no VARCHAR(64) NOT NULL, case_name VARCHAR(255) NOT NULL,
  case_type VARCHAR(32) NOT NULL,
  related_program_id BIGINT DEFAULT NULL, related_rule_id BIGINT DEFAULT NULL,
  related_risk_id BIGINT DEFAULT NULL, related_migration_id BIGINT DEFAULT NULL,
  priority VARCHAR(16) NOT NULL,
  test_objective VARCHAR(2000) NOT NULL, precondition VARCHAR(2000) DEFAULT NULL,
  input_data LONGTEXT DEFAULT NULL, test_steps LONGTEXT NOT NULL,
  expected_result LONGTEXT NOT NULL, source_basis VARCHAR(2000) NOT NULL,
  ai_generated_flag BIT(1) NOT NULL DEFAULT b'0', confidence VARCHAR(16) NOT NULL,
  confirm_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  confirmed_by BIGINT DEFAULT NULL, confirmed_time DATETIME DEFAULT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_test_no (tenant_id, case_no),
  KEY idx_rpglema_test_task (tenant_id, project_id, task_id, case_type, id),
  KEY idx_rpglema_test_program (tenant_id, project_id, task_id, related_program_id),
  CONSTRAINT chk_rpglema_test_type CHECK (case_type IN ('PROGRAM','INTEGRATION','RULE','RISK','DATA_ACCESS','FIELD_BOUNDARY','MIGRATION_REGRESSION')),
  CONSTRAINT chk_rpglema_test_priority CHECK (priority IN ('HIGH','MEDIUM','LOW')),
  CONSTRAINT chk_rpglema_test_confidence CHECK (confidence IN ('HIGH','MEDIUM','LOW')),
  CONSTRAINT chk_rpglema_test_confirm CHECK (confirm_status IN ('PENDING','CONFIRMED','IGNORED')),
  CONSTRAINT chk_rpglema_test_confirmed CHECK (
    (confirm_status = 'PENDING' AND confirmed_by IS NULL AND confirmed_time IS NULL)
    OR (confirm_status <> 'PENDING' AND confirmed_by IS NOT NULL AND confirmed_time IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA task-scoped deterministic test suggestion';

CREATE TABLE rpglema_roadmap_stage (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  stage_no INT NOT NULL, stage_name VARCHAR(128) NOT NULL,
  stage_goal VARCHAR(2000) NOT NULL, stage_status VARCHAR(16) NOT NULL,
  priority VARCHAR(16) NOT NULL, expected_output VARCHAR(2000) NOT NULL,
  acceptance_criteria VARCHAR(2000) NOT NULL,
  ai_generated_flag BIT(1) NOT NULL DEFAULT b'0',
  confirm_status VARCHAR(16) NOT NULL DEFAULT 'PENDING', manual_remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_roadmap_stage (tenant_id, task_id, stage_no),
  KEY idx_rpglema_roadmap_project (tenant_id, project_id, task_id, stage_no),
  CONSTRAINT chk_rpglema_roadmap_stage_no CHECK (stage_no BETWEEN 1 AND 6),
  CONSTRAINT chk_rpglema_roadmap_stage_status CHECK (stage_status IN ('PENDING','IN_PROGRESS','COMPLETED','DEFERRED')),
  CONSTRAINT chk_rpglema_roadmap_stage_priority CHECK (priority IN ('HIGH','MEDIUM','LOW')),
  CONSTRAINT chk_rpglema_roadmap_stage_confirm CHECK (confirm_status IN ('PENDING','CONFIRMED','IGNORED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA task-scoped six-stage migration roadmap';

CREATE TABLE rpglema_roadmap_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL, stage_id BIGINT NOT NULL,
  item_no VARCHAR(64) NOT NULL, item_type VARCHAR(32) NOT NULL,
  item_category VARCHAR(16) NOT NULL DEFAULT 'NORMAL', item_ref_id BIGINT DEFAULT NULL,
  item_name VARCHAR(255) NOT NULL, item_description VARCHAR(2000) DEFAULT NULL,
  priority VARCHAR(16) NOT NULL, reason VARCHAR(2000) NOT NULL,
  manual_remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_roadmap_item (tenant_id, task_id, item_no),
  KEY idx_rpglema_roadmap_item_stage (tenant_id, project_id, task_id, stage_id, id),
  KEY idx_rpglema_roadmap_item_ref (tenant_id, project_id, task_id, item_type, item_ref_id),
  CONSTRAINT chk_rpglema_roadmap_item_type CHECK (item_type IN ('PROJECT','MODULE','PROGRAM','DB_FILE','COPY','RULE','RISK','MIGRATION','TEST')),
  CONSTRAINT chk_rpglema_roadmap_item_category CHECK (item_category IN ('NORMAL','PILOT','DEFERRED')),
  CONSTRAINT chk_rpglema_roadmap_item_priority CHECK (priority IN ('HIGH','MEDIUM','LOW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA stable roadmap item';

CREATE TABLE rpglema_object_tag (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL, task_id BIGINT NOT NULL,
  object_type VARCHAR(16) NOT NULL, object_id BIGINT DEFAULT NULL,
  object_name VARCHAR(128) NOT NULL, tag_type VARCHAR(32) NOT NULL,
  tag_value VARCHAR(255) DEFAULT NULL, remark VARCHAR(1000) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '', create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '', update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_object_tag (tenant_id, task_id, object_type, object_id, object_name, tag_type),
  KEY idx_rpglema_object_tag_project (tenant_id, project_id, task_id, object_type, tag_type),
  CONSTRAINT chk_rpglema_object_tag_type CHECK (object_type IN ('PROGRAM','DB_FILE','COPY','MODULE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA task-bound manual object tag';
