-- Manual notes are append-only task-scoped overlays, separate from immutable parser snapshots.
CREATE TABLE rpglema_field_note (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  db_file_id BIGINT NOT NULL,
  field_id BIGINT NOT NULL,
  revision INT NOT NULL,
  overridden BIT(1) NOT NULL,
  note_text VARCHAR(2048) DEFAULT NULL,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_rpglema_field_note_revision (tenant_id, field_id, revision),
  KEY idx_rpglema_field_note_task (tenant_id, project_id, task_id, field_id, revision),
  CONSTRAINT chk_rpglema_field_note_revision CHECK (revision > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='RPGLE-MA manual field documentation history';
