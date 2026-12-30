# Application migrations

Append application-owned migrations here after initialization. Use names such
as `VYYYYMMDDHHMM__change_name.sql`; never edit files under `database/platform/`.

`V202608201100__create_project_and_member.sql` is the first RM-04 business
migration. It creates only empty, application-owned project and member tables;
it does not import legacy users, projects, memberships, or analysis data.

`V202608201200__create_source_ingestion.sql` adds empty upload-batch and source-
file tables. Storage columns contain application-relative object keys; host
absolute paths and legacy files are never inserted.

`V202608231200__create_source_analysis.sql` adds empty analysis-task, task-log,
and immutable lightweight parse-result tables. It records parser facts for
application-owned source files only and does not import legacy analysis or
business data.

`V202608231300__create_model_projection.sql` adds four empty task-scoped model
tables. They retain `LIGHT-1` provenance and contain no source content, storage
path, relation result, legacy data, or platform-table write.

`V202609011200__create_relation_projection.sql` adds one task-level completed-
projection manifest and four empty immutable relation-fact tables. Stable fact
ordinals and a canonical digest preserve duplicate facts and make zero-row
publication repeat-safe. It performs no backfill, business insert, source read,
or platform-table write.

`V202609021200__create_report_generation.sql` adds one empty immutable report-
metadata table. Markdown and HTML remain in application-owned isolated storage;
the table stores relative object keys, sizes and SHA-256 digests only. It imports
no legacy reports and does not change Platform tables.

`V202609141200__create_semantic_snapshot.sql` adds one empty immutable
`SEMANTIC-1` snapshot table. It binds ordered RPGLE/SQLRPGLE evidence to the
owning `LIGHT-1` parse result and source checksum. It performs no backfill,
lineage/rule/risk projection, legacy import, or Platform-table write.

`V202609151200__create_lineage_projection.sql` adds an immutable task-level
`LINEAGE-1` manifest and evidence table. It projects only same-task
`SEMANTIC-1` facts and model identities, keeps ambiguous or missing database
targets explicit, and performs no source read, manual confirmation, graph/UI,
risk/rule generation, legacy import, or Platform-table write.

`V202609151300__require_lineage_database_resolution.sql` adds an explicit
non-NULL resolution constraint for database field/write evidence. MySQL CHECK
constraints otherwise accept UNKNOWN when the detailed resolution expression
evaluates to NULL. It preserves the original migration and changes no data or
Platform tables; existing malformed rows fail adoption rather than being repaired
or silently assigned a guessed resolution state.

`V202609161200__create_business_rule_projection.sql` adds an immutable
`RULE-1` manifest and deterministic candidates derived only from same-task
`LINEAGE-1` evidence. Manual confirmation is stored in a separate decision
overlay, so review never rewrites parser evidence. It performs no legacy-data
backfill and changes no Platform table.

`V202609171200__create_risk_projection.sql` adds an immutable `RISK-1`
manifest and deterministic risk candidates derived from same-task parse,
relation, lineage and rule evidence. Manual handling is stored separately;
score recalculation never rewrites evidence. It performs no legacy-data
backfill and changes no Platform table.

`V202609181200__create_p1_completion.sql` adds empty task-scoped tables for AI
generation attempts, deterministic migration and test suggestions, the six-stage
roadmap and manual object tags. All records remain tenant/project/task bound;
stable numbers make deterministic generation repeat-safe. It imports no legacy
records, stores no AI credential and changes no Platform table.

`V202610141200__classify_call_dependencies.sql` adds a nullable dependency
category to call relations and admits bounded `EXTERNAL / SYSTEM_PROGRAM`
relations with no fabricated source/model targets. Historical rows remain
unchanged. New projections use `RELATION-3`; report constraints also admit
`REPORT-3` while retaining immutable older reports. No Platform asset changes.

`V202610151600__create_field_note_overlay.sql` adds append-only, tenant/project/task/field-scoped manual documentation revisions. Blank overrides and resetting to parsed trailing comments remain distinct. No parser, model, source or Platform row is updated.
