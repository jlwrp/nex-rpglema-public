-- REPORT-2 adds manual conclusions while retaining immutable REPORT-1 artifacts.
ALTER TABLE rpglema_report
  DROP CHECK chk_rpglema_report_version,
  ADD CONSTRAINT chk_rpglema_report_version CHECK (renderer_version IN ('REPORT-1', 'REPORT-2'));
