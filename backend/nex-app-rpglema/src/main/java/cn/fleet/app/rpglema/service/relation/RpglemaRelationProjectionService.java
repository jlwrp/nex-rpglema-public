package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightSourceParser;
import cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots;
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
public class RpglemaRelationProjectionService {
    static final String PROJECTION_VERSION = "RELATION-4";
    // Exact documented APIs, never a Q-prefix heuristic. Local candidates take priority.
    private static final Set<String> SYSTEM_PROGRAMS = Set.of("QCMDEXC", "QSNDDTAQ", "QP2SHELL");
    private static final String ANALYSIS_SOURCE = RpglemaLightSourceParser.VERSION;
    private static final String COMPLETED = "COMPLETED";
    private static final Set<String> PROGRAM_TYPES = Set.of(RpglemaSourceFileType.RPGLE,
            RpglemaSourceFileType.SQLRPGLE, RpglemaSourceFileType.CL, RpglemaSourceFileType.C);
    private static final Set<String> COPY_OWNER_TYPES = Set.of(RpglemaSourceFileType.RPGLE,
            RpglemaSourceFileType.SQLRPGLE, RpglemaSourceFileType.COPY);
    private static final Set<String> SUPPORTED_TYPES = Set.of(RpglemaSourceFileType.RPGLE,
            RpglemaSourceFileType.SQLRPGLE, RpglemaSourceFileType.COPY, RpglemaSourceFileType.CL,
            RpglemaSourceFileType.DDS_PF, RpglemaSourceFileType.DDS_LF, RpglemaSourceFileType.C);
    private static final Set<String> CALL_TYPES = Set.of("CALL", "CALLP", "CL_CALL", "SBMJOB", "DYNAMIC");

    @Resource private RpglemaSourceParseResultMapper parseResultMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Resource private RpglemaDbFileRelationMapper dbFileRelationMapper;
    @Resource private RpglemaAnalysisProperties properties;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaRelationProjectionOutcome project(RpglemaAnalysisTaskDO task) {
        RpglemaRelationProjectionManifestDO historical = manifestMapper.selectByTaskId(task.getId());
        if (historical != null && Set.of("RELATION-1", "RELATION-2", "RELATION-3").contains(historical.getProjectionVersion())) return historical(task, historical);
        if (parseResultMapper.selectListByTaskId(task.getId()).stream().anyMatch(i -> "SUCCESS".equals(i.getParseStatus())
                && !Set.of("LIGHT-3","LIGHT-4","LIGHT-5","LIGHT-6","LIGHT-7","LIGHT-8","LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(i.getParserVersion()))) throw cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.fleet.app.rpglema.enums.ErrorCodeConstants.PARSER_HISTORY_REANALYSIS_REQUIRED);
        List<RpglemaRelationProjectionOutcome.Diagnostic> diagnostics = new ArrayList<>();
        Map<Long, SnapshotPlan> snapshots = loadValidSnapshots(task, diagnostics);
        List<RpglemaProgramModelDO> programs = programMapper.selectListByTaskId(task.getId());
        List<RpglemaProcedureModelDO> procedures = procedureMapper.selectListByTaskId(task.getId());
        List<RpglemaDbFileModelDO> dbFiles = dbFileMapper.selectListByTaskId(task.getId());
        ProjectionPlan plan = buildPlan(task, snapshots, programs, procedures, dbFiles, diagnostics);
        if (plan.totalCount() > properties.getMaxRelationRowsPerTask()) {
            throw new IllegalStateException("relation projection row limit exceeded");
        }
        String digest = digest(canonicalRows(plan.copies(), plan.calls(), plan.fileAccesses(),
                plan.dbFileRelations()));
        RpglemaRelationProjectionManifestDO existing = manifestMapper.selectByTaskId(task.getId());
        if (existing != null) {
            verifyExisting(task.getId(), existing, plan, digest);
            return outcome(plan, diagnostics);
        }
        if (hasExistingRows(task.getId())) {
            throw new IllegalStateException("relation rows exist without completed manifest");
        }
        plan.copies().forEach(copyMapper::insert);
        plan.calls().forEach(callMapper::insert);
        plan.fileAccesses().forEach(fileAccessMapper::insert);
        plan.dbFileRelations().forEach(dbFileRelationMapper::insert);
        manifestMapper.insert(manifest(task, plan, digest));
        return outcome(plan, diagnostics);
    }

    private RpglemaRelationProjectionOutcome historical(RpglemaAnalysisTaskDO task, RpglemaRelationProjectionManifestDO manifest) {
        List<RpglemaCopyRelationDO> copies = copyMapper.selectListByTaskId(task.getId());
        List<RpglemaCallRelationDO> calls = callMapper.selectListByTaskId(task.getId());
        List<RpglemaFileAccessRelationDO> accesses = fileAccessMapper.selectListByTaskId(task.getId());
        List<RpglemaDbFileRelationDO> db = dbFileRelationMapper.selectListByTaskId(task.getId());
        ProjectionPlan plan = new ProjectionPlan(copies, calls, accesses, db);
        if (!task.getProjectId().equals(manifest.getProjectId()) || !task.getId().equals(manifest.getTaskId())
                || !COMPLETED.equals(manifest.getProjectionStatus()) || !Objects.equals(manifest.getCopyRelationCount(), copies.size())
                || !Objects.equals(manifest.getCallRelationCount(), calls.size()) || !Objects.equals(manifest.getFileAccessRelationCount(), accesses.size())
                || !Objects.equals(manifest.getDbFileRelationCount(), db.size()) || !Objects.equals(manifest.getTotalRelationCount(), plan.totalCount())
                || !digest(canonicalRows(copies, calls, accesses, db)).equals(manifest.getRelationDigest()))
            throw new IllegalStateException("historical relation evidence mismatch");
        return outcome(plan, List.of());
    }

    private Map<Long, SnapshotPlan> loadValidSnapshots(RpglemaAnalysisTaskDO task,
            List<RpglemaRelationProjectionOutcome.Diagnostic> diagnostics) {
        Map<Long, SnapshotPlan> valid = new LinkedHashMap<>();
        var inputs = parseResultMapper.selectListByTaskId(task.getId());
        var copyProofs = new cn.fleet.app.rpglema.service.analysis.RpglemaCopyContext.ProofValidator(inputs);
        for (RpglemaSourceParseResultDO snapshot : inputs) {
            if (!"SUCCESS".equals(snapshot.getParseStatus()) || !SUPPORTED_TYPES.contains(snapshot.getObjectType())) {
                continue;
            }
            RpglemaLightParseResult parsed = parseAndValidate(task, snapshot);
            if (parsed == null || !copyProofs.valid(snapshot)) {
                diagnostics.add(new RpglemaRelationProjectionOutcome.Diagnostic(snapshot.getSourceFileId(),
                        "RELATION_SNAPSHOT_INVALID"));
            } else {
                valid.put(snapshot.getSourceFileId(), new SnapshotPlan(snapshot, parsed));
            }
        }
        return valid;
    }

    private ProjectionPlan buildPlan(RpglemaAnalysisTaskDO task, Map<Long, SnapshotPlan> snapshots,
            List<RpglemaProgramModelDO> programs, List<RpglemaProcedureModelDO> procedures,
            List<RpglemaDbFileModelDO> dbFiles,
            List<RpglemaRelationProjectionOutcome.Diagnostic> diagnostics) {
        Map<Long, RpglemaProgramModelDO> programBySource = uniqueBySource(programs,
                RpglemaProgramModelDO::getSourceFileId, "duplicate program model source");
        Map<Long, RpglemaDbFileModelDO> dbFileBySource = uniqueBySource(dbFiles,
                RpglemaDbFileModelDO::getSourceFileId, "duplicate database model source");
        Map<String, List<RpglemaProgramModelDO>> programsByName = group(programs,
                RpglemaProgramModelDO::getProgramName);
        // RPG names are normalized by its parser; C / EXTPROC symbols remain case sensitive.
        Map<String, List<RpglemaProcedureModelDO>> proceduresByName = procedures.stream()
                .collect(Collectors.groupingBy(RpglemaProcedureModelDO::getProcedureName));
        Map<Long, List<RpglemaProcedureModelDO>> proceduresByProgram = procedures.stream()
                .collect(Collectors.groupingBy(RpglemaProcedureModelDO::getProgramId));
        Map<String, List<RpglemaDbFileModelDO>> dbFilesByName = group(dbFiles,
                RpglemaDbFileModelDO::getObjectName);
        Map<String, List<RpglemaDbFileModelDO>> pfsByName = group(dbFiles.stream()
                .filter(item -> RpglemaSourceFileType.DDS_PF.equals(item.getObjectType())).toList(),
                RpglemaDbFileModelDO::getObjectName);
        Map<String, List<RpglemaDbFileModelDO>> recordsByName = new HashMap<>();
        for (SnapshotPlan target : snapshots.values()) {
            RpglemaDbFileModelDO db = dbFileBySource.get(target.snapshot().getSourceFileId());
            if (db != null) for (RpglemaLightParseResult.Reference record : target.parsed().getRecordFormats())
                recordsByName.computeIfAbsent(record.getName(), k -> new ArrayList<>()).add(db);
        }
        Map<String, List<SnapshotPlan>> copiesByName = group(snapshots.values().stream()
                .filter(item -> COPY_OWNER_TYPES.contains(item.snapshot().getObjectType())).toList(),
                item -> item.parsed().getObjectName());

        List<RpglemaCopyRelationDO> copies = new ArrayList<>();
        List<RpglemaCallRelationDO> calls = new ArrayList<>();
        List<RpglemaFileAccessRelationDO> accesses = new ArrayList<>();
        List<RpglemaDbFileRelationDO> dbRelations = new ArrayList<>();
        for (SnapshotPlan snapshot : snapshots.values()) {
            String type = snapshot.snapshot().getObjectType();
            int sourceFacts = relevantFactCount(type, snapshot.parsed());
            if (sourceFacts > properties.getMaxRelationFactsPerSource()) {
                diagnostics.add(new RpglemaRelationProjectionOutcome.Diagnostic(
                        snapshot.snapshot().getSourceFileId(), "RELATION_SOURCE_LIMIT"));
                continue;
            }
            RpglemaProgramModelDO ownerProgram = programBySource.get(snapshot.snapshot().getSourceFileId());
            RpglemaDbFileModelDO ownerDbFile = dbFileBySource.get(snapshot.snapshot().getSourceFileId());
            if (PROGRAM_TYPES.contains(type) && ownerProgram == null && snapshot.parsed().isProgramModelEligible()) {
                diagnostics.add(new RpglemaRelationProjectionOutcome.Diagnostic(
                        snapshot.snapshot().getSourceFileId(), "RELATION_OWNER_MODEL_MISSING"));
                continue;
            }
            if (RpglemaSourceFileType.DDS_LF.equals(type) && ownerDbFile == null) {
                diagnostics.add(new RpglemaRelationProjectionOutcome.Diagnostic(
                        snapshot.snapshot().getSourceFileId(), "RELATION_OWNER_MODEL_MISSING"));
                continue;
            }
            boolean incomplete = false;
            if (COPY_OWNER_TYPES.contains(type)) {
                for (int index = 0; index < snapshot.parsed().getCopyReferences().size(); index++) {
                    RpglemaCopyRelationDO row = copyRow(task, snapshot, ownerProgram, index,
                            copiesByName.getOrDefault(snapshot.parsed().getCopyReferences().get(index).getName(), List.of()));
                    copies.add(row);
                    incomplete |= !"RESOLVED".equals(row.getResolutionStatus());
                }
            }
            if (PROGRAM_TYPES.contains(type) && ownerProgram != null) {
                List<RpglemaProcedureModelDO> ownerProcedures = proceduresByProgram.getOrDefault(ownerProgram.getId(), List.of());
                for (int index = 0; index < snapshot.parsed().getCalls().size(); index++) {
                    RpglemaCallRelationDO row = callRow(task, snapshot, ownerProgram, ownerProcedures, index,
                            programsByName, proceduresByName);
                    calls.add(row);
                    incomplete |= !Set.of("RESOLVED", "EXTERNAL").contains(row.getResolutionStatus());
                }
                for (int index = 0; index < snapshot.parsed().getFileAccesses().size(); index++) {
                    RpglemaFileAccessRelationDO row = accessRow(task, snapshot, ownerProgram, ownerProcedures,
                            index, dbFilesByName, snapshots, recordsByName);
                    accesses.add(row);
                    incomplete |= !"RESOLVED".equals(row.getResolutionStatus());
                }
            }
            if (RpglemaSourceFileType.DDS_LF.equals(type)) {
                for (int index = 0; index < snapshot.parsed().getBasedOnFiles().size(); index++) {
                    RpglemaDbFileRelationDO row = dbFileRow(task, snapshot, ownerDbFile, index, pfsByName);
                    dbRelations.add(row);
                    incomplete |= !"RESOLVED".equals(row.getResolutionStatus());
                }
            }
            if (incomplete) diagnostics.add(new RpglemaRelationProjectionOutcome.Diagnostic(
                    snapshot.snapshot().getSourceFileId(), "RELATION_TARGET_INCOMPLETE"));
        }
        return new ProjectionPlan(copies, calls, accesses, dbRelations);
    }

    private RpglemaCopyRelationDO copyRow(RpglemaAnalysisTaskDO task, SnapshotPlan owner,
            RpglemaProgramModelDO ownerProgram, int index, List<SnapshotPlan> candidates) {
        RpglemaLightParseResult.Reference fact = owner.parsed().getCopyReferences().get(index);
        RpglemaCopyRelationDO row = new RpglemaCopyRelationDO();
        copyOwner(task, owner.snapshot(), row); row.setFactOrdinal(index + 1);
        row.setOwnerProgramId(ownerProgram == null ? null : ownerProgram.getId()); row.setReferenceName(fact.getName());
        row.setQualifiedName(fact.getQualifiedName()); row.setSourceLine(fact.getLine());
        candidates = cn.fleet.app.rpglema.service.analysis.RpglemaCopyResolver.select(fact, candidates, SnapshotPlan::parsed, owner.snapshot().getParserVersion());
        applyResolution(row, candidates.size());
        if (candidates.size() == 1) {
            RpglemaSourceParseResultDO target = candidates.getFirst().snapshot();
            row.setTargetSourceFileId(target.getSourceFileId()); row.setTargetParseResultId(target.getId());
            row.setTargetSourceChecksum(target.getSourceChecksum());
        }
        return row;
    }

    private RpglemaCallRelationDO callRow(RpglemaAnalysisTaskDO task, SnapshotPlan owner,
            RpglemaProgramModelDO caller, List<RpglemaProcedureModelDO> callerProcedures, int index,
            Map<String, List<RpglemaProgramModelDO>> programsByName,
            Map<String, List<RpglemaProcedureModelDO>> proceduresByName) {
        RpglemaLightParseResult.Call fact = owner.parsed().getCalls().get(index);
        RpglemaCallRelationDO row = new RpglemaCallRelationDO();
        copyOwner(task, owner.snapshot(), row); row.setFactOrdinal(index + 1); row.setCallerProgramId(caller.getId());
        row.setCallerProcedureId(containingProcedure(callerProcedures, fact.getLine()));
        row.setCallName(fact.getName()); row.setCallType(fact.getCallType()); row.setSourceLine(fact.getLine());
        row.setExternalName(fact.getExternalName());row.setExternalBinding(fact.getExternalBinding());
        row.setPrototypeLine(fact.getPrototypeLine());row.setPrototypeSourcePath(fact.getPrototypeSourcePath());
        if ("DYNAMIC".equals(fact.getCallType())) {
            if ("CL".equals(owner.parsed().getObjectType()) && !fact.getName().startsWith("&"))
                row.setCallName("&" + fact.getName());
            row.setCallCategory("DYNAMIC"); applyResolution(row, 0); return row;
        }
        if ("CALLP".equals(fact.getCallType())) {
            if("AMBIGUOUS".equals(fact.getExternalBinding())) {
                row.setCallCategory("UNKNOWN_EXTERNAL");applyResolution(row,0);return row;
            }
            if("EXTPGM".equals(fact.getExternalBinding())) {
                resolveProgram(row,programsByName.getOrDefault(fact.getExternalName().toUpperCase(Locale.ROOT),List.of()));
            } else {
            String symbol=fact.getExternalName()==null?fact.getName():fact.getExternalName();
            List<RpglemaProcedureModelDO> local = callerProcedures.stream()
                    .filter(item -> symbol.equals(item.getProcedureName())).toList();
            List<RpglemaProcedureModelDO> procedures = local.isEmpty()
                    ? proceduresByName.getOrDefault(symbol,List.of()).stream().filter(p -> !Boolean.FALSE.equals(p.getExported())).toList() : local;
            resolveProcedure(row,procedures);
            }
        } else {
            resolveProgram(row, programsByName.getOrDefault(fact.getName(), List.of()));
        }
        row.setCallCategory(row.getCandidateCount() > 0 ? "LOCAL" : "UNKNOWN_EXTERNAL");
        String symbol=fact.getExternalName()==null?fact.getName():fact.getExternalName();
        if(row.getCandidateCount()==0&&"CALLP".equals(fact.getCallType())&&"EXTPROC".equals(fact.getExternalBinding())
                && Set.of("memcpy","memmove","memset","strlen","strcmp","strcpy","malloc","calloc","realloc","free").contains(symbol)) {
            row.setCallCategory("SYSTEM");row.setResolutionStatus("EXTERNAL");row.setTargetKind("RUNTIME_FUNCTION");
        } else if(row.getCandidateCount()==0&&"CALLP".equals(fact.getCallType())&&"EXTPROC".equals(fact.getExternalBinding())&&"_MEMMOVE".equals(symbol)) {
            row.setCallCategory("SYSTEM");row.setResolutionStatus("EXTERNAL");row.setTargetKind("COMPILER_BUILTIN");
        } else if (row.getCandidateCount() == 0 && (!"CALLP".equals(fact.getCallType())||"EXTPGM".equals(fact.getExternalBinding()))
                && (SYSTEM_PROGRAMS.contains(symbol)||symbol.startsWith("QSYS/")&&SYSTEM_PROGRAMS.contains(symbol.substring(5)))) {
            row.setCallCategory("SYSTEM"); row.setResolutionStatus("EXTERNAL");
            row.setTargetKind("SYSTEM_PROGRAM");
        }
        return row;
    }

    private RpglemaFileAccessRelationDO accessRow(RpglemaAnalysisTaskDO task, SnapshotPlan owner,
            RpglemaProgramModelDO caller, List<RpglemaProcedureModelDO> callerProcedures, int index,
            Map<String, List<RpglemaDbFileModelDO>> dbFilesByName, Map<Long, SnapshotPlan> snapshots,
            Map<String, List<RpglemaDbFileModelDO>> recordsByName) {
        RpglemaLightParseResult.FileAccess fact = owner.parsed().getFileAccesses().get(index);
        List<RpglemaDbFileModelDO> candidates = Boolean.TRUE.equals(fact.getDynamicFlag()) ? List.of()
                : dbFilesByName.getOrDefault(fact.getObjectName(), List.of());
        String recordFormat = null;
        boolean declaredRename = !Boolean.TRUE.equals(fact.getDynamicFlag()) && "RPG".equals(fact.getDialect())
                && owner.parsed().getFileDeclarations().stream().anyMatch(d -> d.getRecordRenames().stream()
                        .anyMatch(n -> fact.getObjectName().equals(n.getRenamedName())));
        if (declaredRename) {
            List<RpglemaDbFileModelDO> renamed = owner.parsed().getFileDeclarations().stream()
                    .filter(d -> d.getRecordRenames() != null)
                    .flatMap(d -> d.getRecordRenames().stream()
                            .filter(n -> fact.getObjectName().equals(n.getRenamedName()))
                            .flatMap(n -> dbFilesByName.getOrDefault(d.getName(), List.of()).stream()
                                    .filter(f -> recordsByName.getOrDefault(n.getOriginalName(), List.of()).contains(f))))
                    .distinct().toList();
            candidates = renamed; recordFormat = fact.getObjectName();
        }
        if (candidates.isEmpty() && !declaredRename && !Boolean.TRUE.equals(fact.getDynamicFlag()) && "RPG".equals(fact.getDialect())) {
            List<RpglemaDbFileModelDO> records = recordsByName.getOrDefault(fact.getObjectName(), List.of()).stream()
                    .filter(f -> owner.parsed().getFileDeclarations().stream().anyMatch(d -> d.getName().equals(f.getObjectName())
                            && d.getRecordRenames().stream().noneMatch(n -> fact.getObjectName().equals(n.getOriginalName())
                                    && !fact.getObjectName().equals(n.getRenamedName()))))
                    .distinct().toList();
            if (!records.isEmpty()) { candidates = records; recordFormat = fact.getObjectName(); }
        }
        if (fact.getQualifiedName() != null && fact.getQualifiedName().contains("/")) {
            String library = fact.getQualifiedName().substring(0, fact.getQualifiedName().lastIndexOf('/'));
            candidates = candidates.stream().filter(c -> {
                SnapshotPlan target = snapshots.get(c.getSourceFileId());
                return target != null && target.parsed().getSourceLibraryName() != null
                        && library.equals(target.parsed().getSourceLibraryName().toUpperCase(Locale.ROOT));
            }).toList();
        }
        RpglemaFileAccessRelationDO row = new RpglemaFileAccessRelationDO();
        copyOwner(task, owner.snapshot(), row); row.setFactOrdinal(index + 1); row.setCallerProgramId(caller.getId());
        row.setCallerProcedureId(containingProcedure(callerProcedures, fact.getLine()));
        row.setObjectName(fact.getObjectName()); row.setAccessType(fact.getAccessType());
        row.setDynamicFlag(fact.getDynamicFlag()); row.setAccessDialect(fact.getDialect());
        row.setQualifiedObjectName(fact.getQualifiedName()); row.setRecordFormat(recordFormat);
        row.setOperation(fact.getOperation()); row.setSourceLine(fact.getLine()); applyResolution(row, candidates.size());
        if (candidates.size() == 1) setDbTarget(row, candidates.getFirst());
        return row;
    }

    private RpglemaDbFileRelationDO dbFileRow(RpglemaAnalysisTaskDO task, SnapshotPlan owner,
            RpglemaDbFileModelDO source, int index, Map<String, List<RpglemaDbFileModelDO>> pfsByName) {
        RpglemaLightParseResult.Reference fact = owner.parsed().getBasedOnFiles().get(index);
        List<RpglemaDbFileModelDO> candidates = pfsByName.getOrDefault(fact.getName(), List.of());
        RpglemaDbFileRelationDO row = new RpglemaDbFileRelationDO();
        copyOwner(task, owner.snapshot(), row); row.setFactOrdinal(index + 1); row.setSourceDbFileId(source.getId());
        row.setReferenceName(fact.getName()); row.setRelationType("LF_BASED_ON_PF"); row.setSourceLine(fact.getLine());
        applyResolution(row, candidates.size()); if (candidates.size() == 1) setDbTarget(row, candidates.getFirst());
        return row;
    }

    private void resolveProgram(RpglemaCallRelationDO row, List<RpglemaProgramModelDO> candidates) {
        // A C source filename alone does not prove an executable *PGM binding.
        candidates = candidates.stream().filter(p -> !"C".equals(p.getProgramType())).toList();
        applyResolution(row, candidates.size());
        if (candidates.size() == 1) {
            RpglemaProgramModelDO target = candidates.getFirst(); row.setTargetKind("C".equals(target.getProgramType())?"MODULE":"PROGRAM");
            row.setTargetProgramId(target.getId()); setCallTarget(row, target.getSourceFileId(),
                    target.getParseResultId(), target.getSourceChecksum());
        }
    }

    private void resolveProcedure(RpglemaCallRelationDO row, List<RpglemaProcedureModelDO> candidates) {
        applyResolution(row, candidates.size());
        if (candidates.size() == 1) {
            RpglemaProcedureModelDO target = candidates.getFirst(); row.setTargetKind("PROCEDURE");
            row.setTargetProcedureId(target.getId()); setCallTarget(row, target.getSourceFileId(),
                    target.getParseResultId(), target.getSourceChecksum());
        }
    }

    private Long containingProcedure(List<RpglemaProcedureModelDO> procedures, int line) {
        List<RpglemaProcedureModelDO> matches = procedures.stream()
                .filter(item -> item.getStartLine() <= line && item.getEndLine() >= line).toList();
        return matches.size() == 1 ? matches.getFirst().getId() : null;
    }

    private RpglemaLightParseResult parseAndValidate(RpglemaAnalysisTaskDO task,
            RpglemaSourceParseResultDO snapshot) {
        if (!RpglemaParserSnapshots.valid(snapshot) || snapshot.getResultJson() == null
                || snapshot.getId() == null || !Objects.equals(task.getId(), snapshot.getTaskId())
                || !Objects.equals(task.getProjectId(), snapshot.getProjectId()) || snapshot.getSourceFileId() == null
                || snapshot.getUploadBatchId() == null || !validChecksum(snapshot.getSourceChecksum())) return null;
        if (!rawCollectionsPresent(snapshot.getResultJson())) return null;
        RpglemaLightParseResult parsed = JsonUtils.parseObjectQuietly(snapshot.getResultJson(), RpglemaLightParseResult.class);
        if (parsed == null || !Objects.equals(snapshot.getParserVersion(), parsed.getParserVersion())
                || !Objects.equals(snapshot.getObjectName(), parsed.getObjectName())
                || !Objects.equals(snapshot.getObjectType(), parsed.getObjectType())
                || snapshot.getFactCount() == null || parsed.getLineCount() < 0 || !collectionsPresent(parsed)
                || !validModelClassification(parsed)
                || snapshot.getFactCount() != parsed.factCount()) return null;
        return validFacts(parsed) ? parsed : null;
    }

    private boolean rawCollectionsPresent(String resultJson) {
        try {
            JsonNode root = JsonUtils.getObjectMapper().readTree(resultJson);
            return root != null && arrayField(root, "procedures") && arrayField(root, "copyReferences")
                    && arrayField(root, "calls") && arrayField(root, "fileAccesses")
                    && arrayField(root, "fields") && arrayField(root, "basedOnFiles");
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean arrayField(JsonNode root, String name) {
        JsonNode value = root.get(name);
        return value != null && value.isArray();
    }

    private boolean collectionsPresent(RpglemaLightParseResult parsed) {
        return parsed.getProcedures() != null && parsed.getCopyReferences() != null && parsed.getCalls() != null
                && parsed.getFileAccesses() != null && parsed.getFields() != null && parsed.getBasedOnFiles() != null
                && parsed.getFileDeclarations() != null && parsed.getRecordFormats() != null;
    }

    private boolean validModelClassification(RpglemaLightParseResult parsed) {
        if ("LIGHT-1".equals(parsed.getParserVersion())) return true;
        if (parsed.getModelEvidence() == null || parsed.getModelEvidence().isBlank()) return false;
        if (Set.of(RpglemaSourceFileType.RPGLE, RpglemaSourceFileType.SQLRPGLE)
                .contains(parsed.getObjectType())) {
            return Set.of(RpglemaLightParseResult.MODEL_ROLE_PROGRAM,
                    RpglemaLightParseResult.MODEL_ROLE_MODULE,
                    RpglemaLightParseResult.MODEL_ROLE_FRAGMENT).contains(parsed.getModelRole());
        }
        if (RpglemaSourceFileType.CL.equals(parsed.getObjectType())) {
            return RpglemaLightParseResult.MODEL_ROLE_PROGRAM.equals(parsed.getModelRole());
        }
        if ("C".equals(parsed.getObjectType())) return "MODULE".equals(parsed.getModelRole()) && "IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope());
        return RpglemaLightParseResult.MODEL_ROLE_OTHER.equals(parsed.getModelRole());
    }

    private boolean validFacts(RpglemaLightParseResult parsed) {
        int lines = parsed.getLineCount();
        return validName(parsed.getObjectName())
                && parsed.getFileDeclarations().stream().allMatch(d -> d != null && d.getRecordRenames() != null
                    && d.getRecordRenames().stream().allMatch(n -> validName(n.getOriginalName())
                        && validName(n.getRenamedName()) && validLine(n.getLine(), lines)))
                && parsed.getCopyReferences().stream().allMatch(item -> validName(item.getName())
                    && validQualified(item.getQualifiedName()) && validLine(item.getLine(), lines))
                && parsed.getBasedOnFiles().stream().allMatch(item -> validName(item.getName())
                    && validQualified(item.getQualifiedName()) && validLine(item.getLine(), lines))
                && parsed.getCalls().stream().allMatch(item -> validName(item.getName())
                    && CALL_TYPES.contains(item.getCallType()) && validLine(item.getLine(), lines)
                    && (item.getExternalName() == null || bounded(item.getExternalName(),255))
                    && (item.getPrototypeSourcePath() == null || bounded(item.getPrototypeSourcePath(),1024))
                    && (item.getPrototypeLine() == null || item.getPrototypeLine() > 0))
                && parsed.getFileAccesses().stream().allMatch(item -> validName(item.getObjectName())
                    && bounded(item.getAccessType(), 32) && bounded(item.getOperation(), 32)
                    && validLine(item.getLine(), lines))
                && parsed.getProcedures().stream().allMatch(item -> validName(item.getName())
                    && validLine(item.getStartLine(), lines) && item.getEndLine() >= item.getStartLine()
                    && item.getEndLine() <= lines)
                && parsed.getFields().stream().allMatch(item -> validName(item.getName())
                    && validLine(item.getLine(), lines)
                    && (item.getLength() == null || item.getLength() >= 0)
                    && (item.getDecimalPlaces() == null || item.getDecimalPlaces() >= 0));
    }

    private int relevantFactCount(String type, RpglemaLightParseResult parsed) {
        int count = COPY_OWNER_TYPES.contains(type) ? parsed.getCopyReferences().size() : 0;
        if (PROGRAM_TYPES.contains(type)) count += parsed.getCalls().size() + parsed.getFileAccesses().size();
        if (RpglemaSourceFileType.DDS_LF.equals(type)) count += parsed.getBasedOnFiles().size();
        return count;
    }

    private void copyOwner(RpglemaAnalysisTaskDO task, RpglemaSourceParseResultDO source, Object target) {
        if (target instanceof RpglemaCopyRelationDO row) {
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setSourceFileId(source.getSourceFileId());
            row.setUploadBatchId(source.getUploadBatchId()); row.setParseResultId(source.getId());
            row.setParserVersion(source.getParserVersion()); row.setSourceChecksum(source.getSourceChecksum());
            row.setAnalysisSource(source.getParserVersion());
        } else if (target instanceof RpglemaCallRelationDO row) {
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setSourceFileId(source.getSourceFileId());
            row.setUploadBatchId(source.getUploadBatchId()); row.setParseResultId(source.getId());
            row.setParserVersion(source.getParserVersion()); row.setSourceChecksum(source.getSourceChecksum());
            row.setAnalysisSource(source.getParserVersion());
        } else if (target instanceof RpglemaFileAccessRelationDO row) {
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setSourceFileId(source.getSourceFileId());
            row.setUploadBatchId(source.getUploadBatchId()); row.setParseResultId(source.getId());
            row.setParserVersion(source.getParserVersion()); row.setSourceChecksum(source.getSourceChecksum());
            row.setAnalysisSource(source.getParserVersion());
        } else if (target instanceof RpglemaDbFileRelationDO row) {
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setSourceFileId(source.getSourceFileId());
            row.setUploadBatchId(source.getUploadBatchId()); row.setParseResultId(source.getId());
            row.setParserVersion(source.getParserVersion()); row.setSourceChecksum(source.getSourceChecksum());
            row.setAnalysisSource(source.getParserVersion());
        }
    }

    private void applyResolution(Object target, int candidates) {
        String status = candidates == 0 ? "UNRESOLVED" : candidates == 1 ? "RESOLVED" : "AMBIGUOUS";
        if (target instanceof RpglemaCopyRelationDO row) { row.setCandidateCount(candidates); row.setResolutionStatus(status); }
        else if (target instanceof RpglemaCallRelationDO row) { row.setCandidateCount(candidates); row.setResolutionStatus(status); }
        else if (target instanceof RpglemaFileAccessRelationDO row) { row.setCandidateCount(candidates); row.setResolutionStatus(status); }
        else if (target instanceof RpglemaDbFileRelationDO row) { row.setCandidateCount(candidates); row.setResolutionStatus(status); }
    }

    private void setCallTarget(RpglemaCallRelationDO row, Long sourceId, Long parseId, String checksum) {
        row.setTargetSourceFileId(sourceId); row.setTargetParseResultId(parseId); row.setTargetSourceChecksum(checksum);
    }
    private void setDbTarget(RpglemaFileAccessRelationDO row, RpglemaDbFileModelDO target) {
        row.setTargetDbFileId(target.getId()); row.setTargetSourceFileId(target.getSourceFileId());
        row.setTargetParseResultId(target.getParseResultId()); row.setTargetSourceChecksum(target.getSourceChecksum());
    }
    private void setDbTarget(RpglemaDbFileRelationDO row, RpglemaDbFileModelDO target) {
        row.setTargetDbFileId(target.getId()); row.setTargetSourceFileId(target.getSourceFileId());
        row.setTargetParseResultId(target.getParseResultId()); row.setTargetSourceChecksum(target.getSourceChecksum());
    }

    private boolean hasExistingRows(Long taskId) {
        return !copyMapper.selectListByTaskId(taskId).isEmpty() || !callMapper.selectListByTaskId(taskId).isEmpty()
                || !fileAccessMapper.selectListByTaskId(taskId).isEmpty()
                || !dbFileRelationMapper.selectListByTaskId(taskId).isEmpty();
    }

    private void verifyExisting(Long taskId, RpglemaRelationProjectionManifestDO manifest,
            ProjectionPlan plan, String plannedDigest) {
        List<RpglemaCopyRelationDO> copies = copyMapper.selectListByTaskId(taskId);
        List<RpglemaCallRelationDO> calls = callMapper.selectListByTaskId(taskId);
        List<RpglemaFileAccessRelationDO> accesses = fileAccessMapper.selectListByTaskId(taskId);
        List<RpglemaDbFileRelationDO> dbRelations = dbFileRelationMapper.selectListByTaskId(taskId);
        String existingDigest = digest(canonicalRows(copies, calls, accesses, dbRelations));
        if (!COMPLETED.equals(manifest.getProjectionStatus()) || !PROJECTION_VERSION.equals(manifest.getProjectionVersion())
                || !Objects.equals(manifest.getCopyRelationCount(), plan.copies().size())
                || !Objects.equals(manifest.getCallRelationCount(), plan.calls().size())
                || !Objects.equals(manifest.getFileAccessRelationCount(), plan.fileAccesses().size())
                || !Objects.equals(manifest.getDbFileRelationCount(), plan.dbFileRelations().size())
                || !Objects.equals(manifest.getTotalRelationCount(), plan.totalCount())
                || !plannedDigest.equals(manifest.getRelationDigest()) || !existingDigest.equals(plannedDigest)) {
            throw new IllegalStateException("conflicting relation projection already exists");
        }
    }

    private RpglemaRelationProjectionManifestDO manifest(RpglemaAnalysisTaskDO task, ProjectionPlan plan, String digest) {
        RpglemaRelationProjectionManifestDO row = new RpglemaRelationProjectionManifestDO();
        row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setProjectionVersion(PROJECTION_VERSION);
        row.setProjectionStatus(COMPLETED); row.setCopyRelationCount(plan.copies().size());
        row.setCallRelationCount(plan.calls().size()); row.setFileAccessRelationCount(plan.fileAccesses().size());
        row.setDbFileRelationCount(plan.dbFileRelations().size()); row.setTotalRelationCount(plan.totalCount());
        row.setRelationDigest(digest); return row;
    }

    private RpglemaRelationProjectionOutcome outcome(ProjectionPlan plan,
            List<RpglemaRelationProjectionOutcome.Diagnostic> diagnostics) {
        Set<Long> partialIds = diagnostics.stream().map(RpglemaRelationProjectionOutcome.Diagnostic::sourceFileId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new RpglemaRelationProjectionOutcome(partialIds, plan.copies().size(), plan.calls().size(),
                plan.fileAccesses().size(), plan.dbFileRelations().size(), diagnostics);
    }

    private List<String> canonicalRows(List<RpglemaCopyRelationDO> copies, List<RpglemaCallRelationDO> calls,
            List<RpglemaFileAccessRelationDO> accesses, List<RpglemaDbFileRelationDO> dbRelations) {
        List<String> rows = new ArrayList<>();
        copies.forEach(row -> rows.add(canonical(row))); calls.forEach(row -> rows.add(canonical(row)));
        accesses.forEach(row -> rows.add(canonical(row))); dbRelations.forEach(row -> rows.add(canonical(row)));
        rows.sort(Comparator.naturalOrder()); return rows;
    }
    private String canonical(RpglemaCopyRelationDO r) { return values("COPY", r.getProjectId(), r.getTaskId(), r.getSourceFileId(), r.getUploadBatchId(), r.getParseResultId(), r.getParserVersion(), r.getSourceChecksum(), r.getFactOrdinal(), r.getOwnerProgramId(), r.getReferenceName(), r.getQualifiedName(), r.getSourceLine(), r.getResolutionStatus(), r.getCandidateCount(), r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum(), r.getAnalysisSource()); }
    private String canonical(RpglemaCallRelationDO r) { String base = values("CALL", r.getProjectId(), r.getTaskId(), r.getSourceFileId(), r.getUploadBatchId(), r.getParseResultId(), r.getParserVersion(), r.getSourceChecksum(), r.getFactOrdinal(), r.getCallerProgramId(), r.getCallerProcedureId(), r.getCallName(), r.getCallType(), r.getSourceLine(), r.getResolutionStatus(), r.getCandidateCount(), r.getTargetKind(), r.getTargetProgramId(), r.getTargetProcedureId(), r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum(), r.getAnalysisSource()); base = r.getCallCategory() == null ? base : base + values(r.getCallCategory()); return Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(r.getParserVersion()) ? base + values(r.getExternalName(), r.getExternalBinding(), r.getPrototypeLine(), r.getPrototypeSourcePath()) : base; }
    private String canonical(RpglemaFileAccessRelationDO r) { String base = values("ACCESS", r.getProjectId(), r.getTaskId(), r.getSourceFileId(), r.getUploadBatchId(), r.getParseResultId(), r.getParserVersion(), r.getSourceChecksum(), r.getFactOrdinal(), r.getCallerProgramId(), r.getCallerProcedureId(), r.getObjectName(), r.getAccessType(), r.getOperation(), r.getSourceLine(), r.getResolutionStatus(), r.getCandidateCount(), r.getTargetDbFileId(), r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum(), r.getAnalysisSource()); return Set.of("LIGHT-3","LIGHT-4","LIGHT-5","LIGHT-6","LIGHT-7","LIGHT-8","LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(r.getParserVersion()) ? base + values(r.getDynamicFlag(), r.getAccessDialect(), r.getQualifiedObjectName(), r.getRecordFormat()) : base; }
    private String canonical(RpglemaDbFileRelationDO r) { return values("DB", r.getProjectId(), r.getTaskId(), r.getSourceFileId(), r.getUploadBatchId(), r.getParseResultId(), r.getParserVersion(), r.getSourceChecksum(), r.getFactOrdinal(), r.getSourceDbFileId(), r.getReferenceName(), r.getRelationType(), r.getSourceLine(), r.getResolutionStatus(), r.getCandidateCount(), r.getTargetDbFileId(), r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum(), r.getAnalysisSource()); }
    private String values(Object... values) { return Arrays.stream(values).map(this::atom).collect(Collectors.joining()); }
    private String atom(Object value) { String text = value == null ? "" : String.valueOf(value); return text.length() + ":" + text; }
    private String digest(List<String> rows) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            rows.stream().sorted().forEach(row -> digest.update((row + "\n").getBytes(StandardCharsets.UTF_8)));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }

    private static <T> Map<Long, T> uniqueBySource(List<T> rows, Function<T, Long> key, String message) {
        Map<Long, T> result = new HashMap<>();
        for (T row : rows) if (result.put(key.apply(row), row) != null) throw new IllegalStateException(message);
        return result;
    }
    private static <T> Map<String, List<T>> group(Collection<T> rows, Function<T, String> key) {
        return rows.stream().collect(Collectors.groupingBy(item -> key.apply(item).toUpperCase(Locale.ROOT)));
    }
    private boolean validChecksum(String value) { return value != null && value.matches("[0-9a-fA-F]{64}"); }
    private boolean validLine(int line, int total) { return line > 0 && line <= total; }
    private boolean validName(String value) { return bounded(value, 255) && value.matches("[A-Za-z0-9_#$@/.-]+"); }
    private boolean validQualified(String value) { return bounded(value, 255) && value.matches("[A-Z0-9_#$@/,.-]+"); }
    private boolean bounded(String value, int max) { return value != null && !value.isBlank() && value.length() <= max; }

    private record SnapshotPlan(RpglemaSourceParseResultDO snapshot, RpglemaLightParseResult parsed) {}
    private record ProjectionPlan(List<RpglemaCopyRelationDO> copies, List<RpglemaCallRelationDO> calls,
            List<RpglemaFileAccessRelationDO> fileAccesses, List<RpglemaDbFileRelationDO> dbFileRelations) {
        int totalCount() { return copies.size() + calls.size() + fileAccesses.size() + dbFileRelations.size(); }
    }
}
