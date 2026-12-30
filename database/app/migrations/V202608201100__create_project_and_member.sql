-- RM-04 P0 project/member domain. No legacy business data is inserted.

CREATE TABLE rpglema_project (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  project_code VARCHAR(64) NOT NULL COMMENT 'Project code',
  project_name VARCHAR(128) NOT NULL COMMENT 'Project name',
  system_name VARCHAR(128) DEFAULT NULL COMMENT 'System name',
  subsystem_name VARCHAR(128) DEFAULT NULL COMMENT 'Subsystem name',
  description VARCHAR(1024) DEFAULT NULL COMMENT 'Description',
  source_origin VARCHAR(32) NOT NULL COMMENT 'Source origin',
  default_encoding VARCHAR(32) DEFAULT NULL COMMENT 'Default source encoding',
  base_package VARCHAR(255) DEFAULT NULL COMMENT 'Java migration base package',
  project_status VARCHAR(32) NOT NULL COMMENT 'Project status',
  latest_task_id BIGINT DEFAULT NULL COMMENT 'Latest analysis task ID',
  latest_analysis_time DATETIME DEFAULT NULL COMMENT 'Latest analysis time',
  completeness_score DECIMAL(5,2) DEFAULT NULL COMMENT 'Completeness score',
  risk_score DECIMAL(5,2) DEFAULT NULL COMMENT 'Risk score',
  remark VARCHAR(1024) DEFAULT NULL COMMENT 'Remark',
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_project_tenant_code (tenant_id, project_code),
  KEY idx_rpglema_project_tenant_status (tenant_id, project_status),
  KEY idx_rpglema_project_latest_task (latest_task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA project';

CREATE TABLE rpglema_project_member (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  project_id BIGINT NOT NULL COMMENT 'Project ID',
  user_id BIGINT NOT NULL COMMENT 'Platform admin user ID',
  project_role VARCHAR(32) NOT NULL COMMENT 'PROJECT_OWNER or VIEWER',
  enabled BIT(1) NOT NULL DEFAULT b'1',
  remark VARCHAR(512) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_project_member (tenant_id, project_id, user_id),
  KEY idx_rpglema_project_member_user (tenant_id, user_id),
  KEY idx_rpglema_project_member_project (tenant_id, project_id),
  CONSTRAINT chk_rpglema_project_member_role CHECK (project_role IN ('PROJECT_OWNER', 'VIEWER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RPGLE-MA project member';
