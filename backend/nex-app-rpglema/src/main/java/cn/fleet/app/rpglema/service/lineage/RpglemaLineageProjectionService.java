package cn.fleet.app.rpglema.service.lineage;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFieldModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProcedureModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaRelationProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaFileAccessRelationMapper;
import cn.fleet.app.rpglema.dal.dataobject.semantic.RpglemaSemanticSnapshotDO;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFieldModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProcedureModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaRelationProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.semantic.RpglemaSemanticSnapshotMapper;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticParseResult;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticSourceParser;
import cn.fleet.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RpglemaLineageProjectionService {
    static final String PROJECTION_VERSION = "LINEAGE-2";
    public static boolean supportedVersion(String version) { return Set.of("LINEAGE-1", "LINEAGE-2").contains(Objects.toString(version, "")); }
    private static final String COMPLETED = "COMPLETED";
    private static final Set<String> FACT_TYPES = Set.of("ASSIGN", "COMPUTE", "CONDITION", "PARAM", "OUTPUT",
            "FILE_FIELD_USE", "DATA_WRITE");
    private static final Set<String> DATA_FLOW_TYPES = Set.of("ASSIGN", "COMPUTE", "PARAM", "OUTPUT");

    @Resource private RpglemaSemanticSnapshotMapper semanticMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;
    @Resource private RpglemaRelationProjectionManifestMapper relationManifestMapper;
    @Resource private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Resource private RpglemaLineageProjectionManifestMapper manifestMapper;
    @Resource private RpglemaLineageEvidenceMapper evidenceMapper;
    @Resource private RpglemaSemanticSourceParser semanticParser;
    @Resource private RpglemaAnalysisProperties properties;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaLineageProjectionOutcome project(RpglemaAnalysisTaskDO task) {
        RpglemaRelationProjectionManifestDO relationManifest = requireCompletedRelationProjection(task);
        List<RpglemaLineageProjectionOutcome.Diagnostic> diagnostics = new ArrayList<>();
        List<RpglemaSemanticSnapshotDO> inputs = semanticMapper.selectListByTaskId(task.getId());
        List<RpglemaFileAccessRelationDO> accesses = fileAccessMapper.selectListByTaskId(task.getId()).stream()
                .filter(a -> a != null && Objects.equals(task.getProjectId(), a.getProjectId())
                        && Objects.equals(task.getId(), a.getTaskId())).toList();
        List<String> inputRows = new ArrayList<>(inputs.stream().map(this::snapshotCanonical).toList());
        inputRows.add(values("VERSION", PROJECTION_VERSION));
        inputRows.add(values("RELATION", relationManifest.getProjectionVersion(), relationManifest.getRelationDigest()));
        accesses.forEach(a -> inputRows.add(values("ACCESS", a.getId(), a.getProjectId(), a.getTaskId(), a.getSourceFileId(),
                a.getUploadBatchId(), a.getParseResultId(), a.getSourceChecksum(), a.getCallerProgramId(), a.getSourceLine(),
                a.getObjectName(), a.getQualifiedObjectName(), a.getOperation(), a.getDynamicFlag(), a.getAccessDialect(),
                a.getResolutionStatus(), a.getCandidateCount(), a.getTargetDbFileId(), a.getTargetSourceFileId(),
                a.getTargetParseResultId(), a.getTargetSourceChecksum(), a.getRecordFormat())));
        String inputDigest = digest(inputRows.stream().sorted().toList());
        List<SnapshotPlan> snapshots = loadSnapshots(task, inputs, diagnostics);
        List<RpglemaProgramModelDO> programs = programMapper.selectListByTaskId(task.getId());
        List<RpglemaProcedureModelDO> procedures = procedureMapper.selectListByTaskId(task.getId());
        List<RpglemaDbFileModelDO> dbFiles = dbFileMapper.selectListByTaskId(task.getId()).stream()
                .filter(item -> item != null && item.getId() != null
                        && item.getSourceFileId() != null && item.getUploadBatchId() != null
                        && item.getParseResultId() != null && validChecksum(item.getSourceChecksum())
                        && Objects.equals(task.getId(), item.getTaskId())
                        && Objects.equals(task.getProjectId(), item.getProjectId())).toList();
        List<RpglemaDbFieldModelDO> dbFields = dbFieldMapper.selectListByTaskId(task.getId()).stream()
                .filter(item -> item != null && item.getId() != null
                        && Objects.equals(task.getId(), item.getTaskId())
                        && Objects.equals(task.getProjectId(), item.getProjectId())).toList();
        Map<Long, List<RpglemaProgramModelDO>> programsBySource = group(programs, RpglemaProgramModelDO::getSourceFileId);
        Map<Long, List<RpglemaProcedureModelDO>> proceduresByProgram = group(procedures,
                RpglemaProcedureModelDO::getProgramId);
        Map<String, List<RpglemaDbFileModelDO>> dbFilesByName = group(dbFiles,
                item -> upper(item.getObjectName()));
        Map<Long, List<RpglemaDbFieldModelDO>> fieldsByFile = group(dbFields,
                RpglemaDbFieldModelDO::getDbFileId);
        Map<Long, RpglemaDbFileModelDO> filesById = dbFiles.stream().collect(Collectors.toMap(RpglemaDbFileModelDO::getId, Function.identity()));
        Map<Long, List<RpglemaFileAccessRelationDO>> accessesBySource = group(accesses, RpglemaFileAccessRelationDO::getSourceFileId);

        List<RpglemaLineageEvidenceDO> rows = new ArrayList<>();
        int projectedSnapshots = 0;
        for (SnapshotPlan snapshot : snapshots) {
            List<RpglemaProgramModelDO> owners = programsBySource.getOrDefault(snapshot.row().getSourceFileId(), List.of());
            if (owners.size() != 1 || !validOwner(task, snapshot.row(), owners.isEmpty() ? null : owners.getFirst())) {
                addDiagnostic(diagnostics, snapshot.row().getSourceFileId(),
                        owners.size() > 1 ? "LINEAGE_PROGRAM_AMBIGUOUS" : "LINEAGE_PROGRAM_UNRESOLVED");
                continue;
            }
            projectedSnapshots++;
            RpglemaProgramModelDO owner = owners.getFirst();
            List<RpglemaProcedureModelDO> ownerProcedures = proceduresByProgram.getOrDefault(owner.getId(), List.of())
                    .stream().filter(item -> item.getId() != null
                            && Objects.equals(owner.getProjectId(), item.getProjectId())
                            && Objects.equals(owner.getTaskId(), item.getTaskId())
                            && Objects.equals(owner.getSourceFileId(), item.getSourceFileId())
                            && Objects.equals(owner.getUploadBatchId(), item.getUploadBatchId())
                            && Objects.equals(owner.getParseResultId(), item.getParseResultId())
                            && Objects.equals(owner.getSourceChecksum(), item.getSourceChecksum())).toList();
            for (RpglemaSemanticParseResult.Fact fact : snapshot.parsed().getFacts()) {
                if (rows.size() >= properties.getMaxLineageRowsPerTask()) {
                    throw new IllegalStateException("lineage projection row limit exceeded");
                }
                RpglemaLineageEvidenceDO row = row(task, snapshot.row(), owner, ownerProcedures, fact);
                if (!"DATA_WRITE".equals(fact.getFactType()) || !resolveWriteFromAccess(row, fact,
                        accessesBySource.getOrDefault(row.getSourceFileId(), List.of()), filesById))
                    resolveDatabaseSubject(row, fact, dbFilesByName, fieldsByFile);
                if (row.getResolutionStatus() != null && !"RESOLVED".equals(row.getResolutionStatus())) {
                    addDiagnostic(diagnostics, snapshot.row().getSourceFileId(),
                            "LINEAGE_DATABASE_" + row.getResolutionStatus());
                }
                rows.add(row);
            }
        }
        if (rows.size() > properties.getMaxLineageRowsPerTask()) {
            throw new IllegalStateException("lineage projection row limit exceeded");
        }
        String digest = projectionDigest(inputDigest, rows);
        RpglemaLineageProjectionOutcome outcome = outcome(diagnostics, projectedSnapshots, rows);
        RpglemaLineageProjectionManifestDO existing = manifestMapper.selectByTaskId(task.getId());
        if (existing != null || !evidenceMapper.selectListByTaskId(task.getId()).isEmpty()) {
            verifyExisting(task, existing, outcome, inputDigest, digest);
            return outcome;
        }
        rows.forEach(evidenceMapper::insert);
        manifestMapper.insert(manifest(task, outcome, digest));
        return outcome;
    }

    private RpglemaRelationProjectionManifestDO requireCompletedRelationProjection(RpglemaAnalysisTaskDO task) {
        RpglemaRelationProjectionManifestDO manifest = relationManifestMapper.selectByTaskId(task.getId());
        if (manifest == null || !COMPLETED.equals(manifest.getProjectionStatus())
                || !Objects.equals(task.getId(), manifest.getTaskId())
                || !Objects.equals(task.getProjectId(), manifest.getProjectId())) {
            throw new IllegalStateException("lineage relation projection unavailable");
        }
        return manifest;
    }

    /** Reuse published file-access resolution, including declared record formats and RENAME.
     * Matching rows are authoritative: unresolved/dynamic/invalid rows cannot fall back to a
     * coincidentally named file and turn an alias into a false association.
     */
    private boolean resolveWriteFromAccess(RpglemaLineageEvidenceDO row, RpglemaSemanticParseResult.Fact fact,
            List<RpglemaFileAccessRelationDO> accesses, Map<Long, RpglemaDbFileModelDO> files) {
        String statement = Objects.toString(fact.getStatement(), "").trim().toUpperCase(Locale.ROOT)
                .replaceFirst("^EXEC\\s+SQL\\s+", "");
        var matcher = java.util.regex.Pattern.compile("^(WRITE|INSERT|UPDATE|DELETE|MERGE)\\b").matcher(statement);
        if (!matcher.find()) return false;
        String operation = matcher.group(1);
        List<RpglemaFileAccessRelationDO> matches = accesses.stream()
                .filter(a -> Objects.equals(row.getOwnerProgramId(), a.getCallerProgramId())
                        && Objects.equals(row.getStartLine(), a.getSourceLine())
                        && (qualified(a.getObjectName()).equals(qualified(row.getTargetName()))
                            || qualified(a.getQualifiedObjectName()).equals(qualified(row.getTargetName())))
                        && Objects.toString(a.getOperation(), "").toUpperCase(Locale.ROOT).matches(operation + "(?:\\s.*)?"))
                .toList();
        if (matches.isEmpty()) return false;
        applyResolution(row, 0);
        if (matches.stream().anyMatch(a -> !Objects.equals(row.getParseResultId(), a.getParseResultId())
                || !Objects.equals(row.getUploadBatchId(), a.getUploadBatchId())
                || !Objects.equals(row.getSourceChecksum(), a.getSourceChecksum())
                || Boolean.TRUE.equals(a.getDynamicFlag()))) return true;
        if (matches.stream().anyMatch(a -> !"RESOLVED".equals(a.getResolutionStatus()))) {
            int ambiguous = matches.stream().filter(a -> "AMBIGUOUS".equals(a.getResolutionStatus()))
                    .mapToInt(a -> a.getCandidateCount() == null ? 0 : a.getCandidateCount()).max().orElse(0);
            if (ambiguous > 1) applyResolution(row, ambiguous);
            return true;
        }
        Set<Long> targets = new HashSet<>();
        for (var access : matches) {
            var file = files.get(access.getTargetDbFileId());
            if (file == null || !Integer.valueOf(1).equals(access.getCandidateCount())
                    || !Objects.equals(file.getSourceFileId(), access.getTargetSourceFileId())
                    || !Objects.equals(file.getParseResultId(), access.getTargetParseResultId())
                    || !Objects.equals(file.getSourceChecksum(), access.getTargetSourceChecksum())) return true;
            targets.add(file.getId());
        }
        applyResolution(row, targets.size());
        if (targets.size() == 1) row.setResolvedDbFileId(targets.iterator().next());
        return true;
    }
    private String qualified(String value) { return upper(value).replace('/', '.'); }

    private List<SnapshotPlan> loadSnapshots(RpglemaAnalysisTaskDO task, List<RpglemaSemanticSnapshotDO> inputs,
            List<RpglemaLineageProjectionOutcome.Diagnostic> diagnostics) {
        List<SnapshotPlan> result = new ArrayList<>();
        for (RpglemaSemanticSnapshotDO row : inputs) {
            RpglemaSemanticParseResult parsed = parseAndValidate(task, row);
            if (parsed == null) {
                addDiagnostic(diagnostics, row == null ? null : row.getSourceFileId(), "LINEAGE_SEMANTIC_SNAPSHOT_INVALID");
            } else {
                result.add(new SnapshotPlan(row, parsed));
            }
        }
        return result;
    }

    private RpglemaSemanticParseResult parseAndValidate(RpglemaAnalysisTaskDO task,
                                                         RpglemaSemanticSnapshotDO row) {
        if (row == null || row.getId() == null || !"SUCCESS".equals(row.getExtractionStatus())
                || !Objects.equals(task.getId(), row.getTaskId()) || !Objects.equals(task.getProjectId(), row.getProjectId())
                || row.getSourceFileId() == null || row.getUploadBatchId() == null || row.getParseResultId() == null
                || !Set.of("SEMANTIC-1", "SEMANTIC-2", "SEMANTIC-3").contains(row.getSemanticVersion())
                || !validChecksum(row.getSourceChecksum()) || !validChecksum(row.getSemanticDigest())
                || row.getResultJson() == null || row.getFactCount() == null || row.getFactCount() < 0
                || row.getFactCount() > properties.getMaxLineageFactsPerSource()
                || row.getResultJson().length() > properties.getMaxResultJsonBytes()
                || row.getResultJson().getBytes(StandardCharsets.UTF_8).length > properties.getMaxResultJsonBytes()
                || !("RPGLE".equals(row.getObjectType()) || "SQLRPGLE".equals(row.getObjectType()))) return null;
        JsonNode raw = JsonUtils.parseObjectQuietly(row.getResultJson(), JsonNode.class);
        if (raw == null || !raw.isObject() || !raw.path("facts").isArray()) return null;
        RpglemaSemanticParseResult parsed = JsonUtils.parseObjectQuietly(row.getResultJson(),
                RpglemaSemanticParseResult.class);
        if (parsed == null || !Objects.equals(row.getSemanticVersion(), parsed.getSemanticVersion())
                || !Objects.equals(row.getObjectName(), parsed.getObjectName())
                || !Objects.equals(row.getObjectType(), parsed.getObjectType()) || parsed.getFacts() == null
                || parsed.getLineCount() < 0 || parsed.getFacts().size() != row.getFactCount()
                || parsed.getFacts().size() > properties.getMaxLineageFactsPerSource()) return null;
        for (int index = 0; index < parsed.getFacts().size(); index++) {
            if (!validFact(parsed.getFacts().get(index), index + 1, parsed.getLineCount())) return null;
        }
        return row.getSemanticDigest().equals(semanticParser.digest(parsed)) ? parsed : null;
    }

    private boolean validFact(RpglemaSemanticParseResult.Fact fact, int ordinal, int lineCount) {
        return fact != null && fact.getOrdinal() == ordinal && fact.getFactType() != null
                && FACT_TYPES.contains(fact.getFactType())
                && fact.getStartLine() > 0 && fact.getEndLine() >= fact.getStartLine()
                && fact.getEndLine() <= lineCount && bounded(fact.getSourceKind(), 32, true)
                && bounded(fact.getSourceName(), 255, true) && bounded(fact.getTargetKind(), 32, true)
                && bounded(fact.getTargetName(), 255, true) && bounded(fact.getEvidenceSource(), 32, false)
                && "EXPLICIT".equals(fact.getCertainty()) && fact.getStatement() != null;
    }

    private RpglemaLineageEvidenceDO row(RpglemaAnalysisTaskDO task, RpglemaSemanticSnapshotDO snapshot,
            RpglemaProgramModelDO owner, List<RpglemaProcedureModelDO> procedures,
            RpglemaSemanticParseResult.Fact fact) {
        RpglemaLineageEvidenceDO row = new RpglemaLineageEvidenceDO();
        row.setProjectId(task.getProjectId()); row.setTaskId(task.getId());
        row.setSourceFileId(snapshot.getSourceFileId()); row.setUploadBatchId(snapshot.getUploadBatchId());
        row.setParseResultId(snapshot.getParseResultId()); row.setSemanticSnapshotId(snapshot.getId());
        row.setSemanticVersion(snapshot.getSemanticVersion()); row.setSourceChecksum(snapshot.getSourceChecksum());
        row.setFactOrdinal(fact.getOrdinal()); row.setOwnerProgramId(owner.getId());
        row.setOwnerProcedureId(containingProcedure(procedures, fact.getStartLine(), fact.getEndLine()));
        row.setRelationType(fact.getFactType()); row.setEdgeRole(edgeRole(fact.getFactType()));
        row.setTraversableFlag(DATA_FLOW_TYPES.contains(fact.getFactType()));
        row.setSourceKind(fact.getSourceKind()); row.setSourceName(fact.getSourceName());
        row.setTargetKind(fact.getTargetKind()); row.setTargetName(fact.getTargetName());
        row.setCandidateCount(0); row.setExpressionText(fact.getExpression());
        row.setStartLine(fact.getStartLine()); row.setEndLine(fact.getEndLine());
        row.setStatementText(fact.getStatement()); row.setEvidenceSource(fact.getEvidenceSource());
        row.setCertainty(fact.getCertainty());
        return row;
    }

    private void resolveDatabaseSubject(RpglemaLineageEvidenceDO row, RpglemaSemanticParseResult.Fact fact,
            Map<String, List<RpglemaDbFileModelDO>> filesByName,
            Map<Long, List<RpglemaDbFieldModelDO>> fieldsByFile) {
        if ("FILE_FIELD_USE".equals(fact.getFactType())) {
            List<FieldCandidate> candidates = new ArrayList<>();
            for (RpglemaDbFileModelDO file : filesByName.getOrDefault(upper(fact.getSourceName()), List.of())) {
                for (RpglemaDbFieldModelDO field : fieldsByFile.getOrDefault(file.getId(), List.of())) {
                    if (Objects.equals(file.getSourceFileId(), field.getSourceFileId())
                            && Objects.equals(file.getUploadBatchId(), field.getUploadBatchId())
                            && Objects.equals(file.getParseResultId(), field.getParseResultId())
                            && Objects.equals(file.getSourceChecksum(), field.getSourceChecksum())
                            && upper(field.getFieldName()).equals(upper(fact.getTargetName()))) {
                        candidates.add(new FieldCandidate(file, field));
                    }
                }
            }
            applyResolution(row, candidates.size());
            if (candidates.size() == 1) {
                row.setResolvedDbFileId(candidates.getFirst().file().getId());
                row.setResolvedDbFieldId(candidates.getFirst().field().getId());
            }
        } else if ("DATA_WRITE".equals(fact.getFactType())) {
            List<RpglemaDbFileModelDO> candidates = filesByName.getOrDefault(upper(fact.getTargetName()), List.of());
            applyResolution(row, candidates.size());
            if (candidates.size() == 1) row.setResolvedDbFileId(candidates.getFirst().getId());
        }
    }

    private void applyResolution(RpglemaLineageEvidenceDO row, int candidates) {
        row.setCandidateCount(candidates);
        row.setResolutionStatus(candidates == 0 ? "UNRESOLVED" : candidates == 1 ? "RESOLVED" : "AMBIGUOUS");
    }

    private boolean validOwner(RpglemaAnalysisTaskDO task, RpglemaSemanticSnapshotDO snapshot,
                               RpglemaProgramModelDO owner) {
        return owner != null && owner.getId() != null && Objects.equals(task.getProjectId(), owner.getProjectId())
                && Objects.equals(task.getId(), owner.getTaskId())
                && Objects.equals(snapshot.getSourceFileId(), owner.getSourceFileId())
                && Objects.equals(snapshot.getUploadBatchId(), owner.getUploadBatchId())
                && Objects.equals(snapshot.getParseResultId(), owner.getParseResultId())
                && upper(snapshot.getObjectName()).equals(upper(owner.getProgramName()))
                && Objects.equals(snapshot.getSourceChecksum(), owner.getSourceChecksum());
    }

    private Long containingProcedure(List<RpglemaProcedureModelDO> procedures, int start, int end) {
        List<RpglemaProcedureModelDO> matches = procedures.stream()
                .filter(item -> item.getStartLine() != null && item.getEndLine() != null
                        && item.getStartLine() <= start && item.getEndLine() >= end).toList();
        return matches.size() == 1 ? matches.getFirst().getId() : null;
    }

    private String edgeRole(String type) {
        if (DATA_FLOW_TYPES.contains(type)) return "DATA_FLOW";
        return switch (type) {
            case "CONDITION" -> "CONTROL_USE";
            case "FILE_FIELD_USE" -> "FIELD_USE";
            case "DATA_WRITE" -> "WRITE_SINK";
            default -> throw new IllegalArgumentException("unsupported lineage fact type");
        };
    }

    private RpglemaLineageProjectionOutcome outcome(List<RpglemaLineageProjectionOutcome.Diagnostic> diagnostics,
            int snapshotCount, List<RpglemaLineageEvidenceDO> rows) {
        Map<String, Integer> counts = new HashMap<>();
        rows.forEach(row -> counts.merge(row.getRelationType(), 1, Integer::sum));
        Set<Long> partialIds = diagnostics.stream().map(RpglemaLineageProjectionOutcome.Diagnostic::sourceFileId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        return new RpglemaLineageProjectionOutcome(partialIds, snapshotCount,
                counts.getOrDefault("ASSIGN", 0), counts.getOrDefault("COMPUTE", 0),
                counts.getOrDefault("CONDITION", 0), counts.getOrDefault("PARAM", 0),
                counts.getOrDefault("OUTPUT", 0), counts.getOrDefault("FILE_FIELD_USE", 0),
                counts.getOrDefault("DATA_WRITE", 0), List.copyOf(diagnostics));
    }

    private RpglemaLineageProjectionManifestDO manifest(RpglemaAnalysisTaskDO task,
            RpglemaLineageProjectionOutcome outcome, String digest) {
        RpglemaLineageProjectionManifestDO row = new RpglemaLineageProjectionManifestDO();
        row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setProjectionVersion(PROJECTION_VERSION);
        row.setProjectionStatus(COMPLETED); row.setSemanticSnapshotCount(outcome.semanticSnapshotCount());
        row.setAssignCount(outcome.assignCount()); row.setComputeCount(outcome.computeCount());
        row.setConditionCount(outcome.conditionCount()); row.setParamCount(outcome.paramCount());
        row.setOutputCount(outcome.outputCount()); row.setFieldUseCount(outcome.fieldUseCount());
        row.setDataWriteCount(outcome.dataWriteCount()); row.setTotalEvidenceCount(outcome.totalEvidenceCount());
        row.setLineageDigest(digest); return row;
    }

    private void verifyExisting(RpglemaAnalysisTaskDO task, RpglemaLineageProjectionManifestDO manifest,
            RpglemaLineageProjectionOutcome outcome, String inputDigest, String plannedDigest) {
        List<RpglemaLineageEvidenceDO> existing = evidenceMapper.selectListByTaskId(task.getId());
        String existingDigest = projectionDigest(inputDigest, existing);
        if (manifest == null || !COMPLETED.equals(manifest.getProjectionStatus())
                || !Objects.equals(task.getId(), manifest.getTaskId())
                || !Objects.equals(task.getProjectId(), manifest.getProjectId())
                || !PROJECTION_VERSION.equals(manifest.getProjectionVersion())
                || !Objects.equals(manifest.getSemanticSnapshotCount(), outcome.semanticSnapshotCount())
                || !Objects.equals(manifest.getAssignCount(), outcome.assignCount())
                || !Objects.equals(manifest.getComputeCount(), outcome.computeCount())
                || !Objects.equals(manifest.getConditionCount(), outcome.conditionCount())
                || !Objects.equals(manifest.getParamCount(), outcome.paramCount())
                || !Objects.equals(manifest.getOutputCount(), outcome.outputCount())
                || !Objects.equals(manifest.getFieldUseCount(), outcome.fieldUseCount())
                || !Objects.equals(manifest.getDataWriteCount(), outcome.dataWriteCount())
                || !Objects.equals(manifest.getTotalEvidenceCount(), outcome.totalEvidenceCount())
                || !plannedDigest.equals(manifest.getLineageDigest()) || !plannedDigest.equals(existingDigest)) {
            throw new IllegalStateException("conflicting lineage projection already exists");
        }
    }

    private String canonical(RpglemaLineageEvidenceDO row) {
        return values(row.getProjectId(), row.getTaskId(), row.getSourceFileId(), row.getUploadBatchId(),
                row.getParseResultId(), row.getSemanticSnapshotId(), row.getSemanticVersion(), row.getSourceChecksum(),
                row.getFactOrdinal(), row.getOwnerProgramId(), row.getOwnerProcedureId(), row.getRelationType(),
                row.getEdgeRole(), row.getTraversableFlag(), row.getSourceKind(), row.getSourceName(),
                row.getTargetKind(), row.getTargetName(), row.getResolvedDbFileId(), row.getResolvedDbFieldId(),
                row.getResolutionStatus(), row.getCandidateCount(), row.getExpressionText(), row.getStartLine(),
                row.getEndLine(), row.getStatementText(), row.getEvidenceSource(), row.getCertainty());
    }

    private String values(Object... values) {
        return Arrays.stream(values).map(this::atom).collect(Collectors.joining());
    }

    private String atom(Object value) {
        if (value == null) return "-1:";
        String text = String.valueOf(value);
        return text.length() + ":" + text;
    }

    private String digest(List<String> rows) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            rows.forEach(row -> digest.update((row + "\n").getBytes(StandardCharsets.UTF_8)));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static <K, T> Map<K, List<T>> group(Collection<T> rows, Function<T, K> key) {
        return rows.stream().filter(Objects::nonNull).filter(item -> key.apply(item) != null)
                .collect(Collectors.groupingBy(key));
    }

    private String snapshotCanonical(RpglemaSemanticSnapshotDO row) {
        if (row == null) return values((Object) null);
        return values(row.getId(), row.getProjectId(), row.getTaskId(), row.getSourceFileId(),
                row.getUploadBatchId(), row.getParseResultId(), row.getSemanticVersion(), row.getSourceChecksum(),
                row.getObjectName(), row.getObjectType(), row.getExtractionStatus(), row.getFactCount(),
                row.getSemanticDigest(), digest(List.of(atom(row.getResultJson()))));
    }

    private String projectionDigest(String inputDigest, List<RpglemaLineageEvidenceDO> rows) {
        List<String> canonicalRows = new ArrayList<>();
        canonicalRows.add(values("INPUT", inputDigest));
        rows.stream().map(this::canonical).sorted().forEach(item -> canonicalRows.add(values("ROW", item)));
        return digest(canonicalRows);
    }

    private boolean bounded(String value, int max, boolean nullable) {
        return value == null ? nullable : !value.isBlank() && value.length() <= max;
    }

    private boolean validChecksum(String value) {
        return value != null && value.matches("[0-9a-f]{64}");
    }

    private void addDiagnostic(List<RpglemaLineageProjectionOutcome.Diagnostic> diagnostics,
                               Long sourceFileId, String code) {
        RpglemaLineageProjectionOutcome.Diagnostic item =
                new RpglemaLineageProjectionOutcome.Diagnostic(sourceFileId, code);
        if (!diagnostics.contains(item)) diagnostics.add(item);
    }

    private String upper(String value) {
        return value == null ? "" : value.toUpperCase(Locale.ROOT);
    }

    private record SnapshotPlan(RpglemaSemanticSnapshotDO row, RpglemaSemanticParseResult parsed) {}
    private record FieldCandidate(RpglemaDbFileModelDO file, RpglemaDbFieldModelDO field) {}
}
