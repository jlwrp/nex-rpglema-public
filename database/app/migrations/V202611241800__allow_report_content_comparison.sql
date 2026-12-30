-- REPORT-5 records a digest of both actual renderings for read-only comparison.
-- Keep every earlier renderer valid; do not rewrite report rows or stored files.
ALTER TABLE rpglema_report
  DROP CHECK chk_rpglema_report_version,
  ADD CONSTRAINT chk_rpglema_report_version CHECK (
    renderer_version IN ('REPORT-1', 'REPORT-2', 'REPORT-3', 'REPORT-4', 'REPORT-5')
  );
