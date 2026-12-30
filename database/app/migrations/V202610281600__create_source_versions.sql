-- Source versions are independent of mutable legacy upload batches.
CREATE TABLE rpglema_source_version (
 id BIGINT NOT NULL,
 project_id BIGINT NOT NULL,
 version_name VARCHAR(128) NOT NULL,
 base_version_id BIGINT DEFAULT NULL,
 base_manifest_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 version_status VARCHAR(24) NOT NULL,
 import_mode VARCHAR(16) NOT NULL,
 manifest_json LONGTEXT NOT NULL,
 preview_json LONGTEXT NOT NULL,
 manifest_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 file_count INT NOT NULL,
 analysis_batch_id BIGINT DEFAULT NULL,
 creator VARCHAR(64) DEFAULT '',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updater VARCHAR(64) DEFAULT '',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 deleted BIT(1) NOT NULL DEFAULT b'0',
 tenant_id BIGINT NOT NULL,
 PRIMARY KEY(id),
 KEY idx_source_version_project(tenant_id,project_id,id),
 CONSTRAINT chk_source_version_status CHECK(version_status IN ('DRAFT','PUBLISHED')),
 CONSTRAINT chk_source_version_mode CHECK(import_mode IN ('MERGE','REPLACE')),
 CONSTRAINT chk_source_version_count CHECK(file_count > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE rpglema_source_version_head (
 id BIGINT NOT NULL,
 project_id BIGINT NOT NULL,
 version_id BIGINT NOT NULL,
 creator VARCHAR(64) DEFAULT '',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updater VARCHAR(64) DEFAULT '',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 deleted BIT(1) NOT NULL DEFAULT b'0',
 tenant_id BIGINT NOT NULL,
 PRIMARY KEY(id),
 UNIQUE KEY uk_source_version_head(tenant_id,project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE rpglema_source_file ADD COLUMN source_version_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE rpglema_source_file DROP INDEX uk_rpglema_source_path,
 ADD UNIQUE KEY uk_rpglema_source_path(tenant_id,project_id,source_version_id,relative_path_key);

CREATE TABLE rpglema_source_import_job (
 id BIGINT NOT NULL, project_id BIGINT NOT NULL, version_name VARCHAR(128) NOT NULL,
 import_mode VARCHAR(16) NOT NULL, job_status VARCHAR(24) NOT NULL,
 version_id BIGINT DEFAULT NULL, creator VARCHAR(64) DEFAULT '',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, updater VARCHAR(64) DEFAULT '',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL,
 PRIMARY KEY(id), KEY idx_source_import_job_project(tenant_id,project_id,id),
 CONSTRAINT chk_source_import_job_mode CHECK(import_mode IN ('MERGE','REPLACE')),
 CONSTRAINT chk_source_import_job_status CHECK(job_status IN ('WAITING','PROCESSING','SUCCESS','FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
