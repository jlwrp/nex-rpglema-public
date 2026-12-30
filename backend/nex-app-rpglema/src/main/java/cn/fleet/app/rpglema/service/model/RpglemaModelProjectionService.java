package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightSourceParser;
import cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots;
import cn.fleet.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class RpglemaModelProjectionService {
    private static final String ANALYSIS_SOURCE = RpglemaLightSourceParser.VERSION;
    private static final Set<String> PROGRAM_TYPES = Set.of(RpglemaSourceFileType.RPGLE,
            RpglemaSourceFileType.SQLRPGLE, RpglemaSourceFileType.CL, RpglemaSourceFileType.C);
    private static final Set<String> DB_TYPES = Set.of(RpglemaSourceFileType.DDS_PF,
            RpglemaSourceFileType.DDS_LF);

    @Resource private RpglemaSourceParseResultMapper parseResultMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;
    @Resource private RpglemaAnalysisProperties properties;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaModelProjectionOutcome project(RpglemaAnalysisTaskDO task) {
        List<ProgramPlan> programs = new ArrayList<>();
        List<DbFilePlan> dbFiles = new ArrayList<>();
        List<RpglemaSourceParseResultDO> inputs = parseResultMapper.selectListByTaskId(task.getId());
        if (inputs.stream().anyMatch(i -> "SUCCESS".equals(i.getParseStatus()) && !Set.of("LIGHT-3","LIGHT-4","LIGHT-5","LIGHT-6","LIGHT-7","LIGHT-8","LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(i.getParserVersion()))) {
            if (!hasExisting(task.getId())) throw cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.fleet.app.rpglema.enums.ErrorCodeConstants.PARSER_HISTORY_REANALYSIS_REQUIRED);
            if (inputs.stream().filter(i -> "SUCCESS".equals(i.getParseStatus())).anyMatch(i -> !RpglemaParserSnapshots.valid(i)))
                throw new IllegalStateException("invalid historical model inputs");
            return outcome(List.of(), programMapper.selectListByTaskId(task.getId()).size(),
                    Math.toIntExact(procedureMapper.selectCountByTaskId(task.getId())),
                    dbFileMapper.selectListByTaskId(task.getId()).size(), Math.toIntExact(dbFieldMapper.selectCountByTaskId(task.getId())));
        }
        List<RpglemaModelProjectionOutcome.Diagnostic> diagnostics = new ArrayList<>();
        var copyProofs = new cn.fleet.app.rpglema.service.analysis.RpglemaCopyContext.ProofValidator(inputs);
        for (RpglemaSourceParseResultDO snapshot : parseResultMapper.selectListByTaskId(task.getId())) {
            if (!"SUCCESS".equals(snapshot.getParseStatus()) || !isModelType(snapshot.getObjectType())) continue;
            RpglemaLightParseResult parsed = parseAndValidate(task, snapshot);
            if (parsed == null || !copyProofs.valid(snapshot)) {
                diagnostics.add(new RpglemaModelProjectionOutcome.Diagnostic(snapshot.getSourceFileId(),
                        "MODEL_SNAPSHOT_INVALID"));
                continue;
            }
            if (PROGRAM_TYPES.contains(snapshot.getObjectType())) {
                if (parsed.isProgramModelEligible()) programs.add(new ProgramPlan(snapshot, parsed));
            }
            else if (!parsed.getRecordFormats().isEmpty()) dbFiles.add(new DbFilePlan(snapshot, parsed));
            else diagnostics.add(new RpglemaModelProjectionOutcome.Diagnostic(snapshot.getSourceFileId(), "DDS_RECORD_FORMAT_MISSING"));
        }
        int procedureCount = programs.stream().mapToInt(plan -> plan.parsed().getProcedures().size()).sum();
        int fieldCount = dbFiles.stream().mapToInt(plan -> plan.parsed().getFields().size()).sum();
        long totalRows = (long) programs.size() + procedureCount + dbFiles.size() + fieldCount;
        if (totalRows > properties.getMaxModelRowsPerTask()) {
            throw new IllegalStateException("model projection row limit exceeded");
        }
        if (hasExisting(task.getId())) {
            verifyExisting(task.getId(), programs, procedureCount, dbFiles, fieldCount);
            return outcome(diagnostics, programs.size(), procedureCount, dbFiles.size(), fieldCount);
        }
        for (ProgramPlan plan : programs) insertProgram(task, plan);
        for (DbFilePlan plan : dbFiles) insertDbFile(task, plan);
        return outcome(diagnostics, programs.size(), procedureCount, dbFiles.size(), fieldCount);
    }

    private RpglemaLightParseResult parseAndValidate(RpglemaAnalysisTaskDO task,
                                                     RpglemaSourceParseResultDO snapshot) {
        if (!RpglemaParserSnapshots.valid(snapshot)
                || snapshot.getResultJson() == null || snapshot.getId() == null
                || !Objects.equals(task.getId(), snapshot.getTaskId())
                || !Objects.equals(task.getProjectId(), snapshot.getProjectId())
                || snapshot.getSourceFileId() == null || snapshot.getUploadBatchId() == null
                || snapshot.getSourceChecksum() == null) return null;
        RpglemaLightParseResult parsed = JsonUtils.parseObjectQuietly(snapshot.getResultJson(),
                RpglemaLightParseResult.class);
        if (parsed == null || !Objects.equals(snapshot.getParserVersion(), parsed.getParserVersion())
                || !Objects.equals(snapshot.getObjectName(), parsed.getObjectName())
                || !Objects.equals(snapshot.getObjectType(), parsed.getObjectType())
                || !hasFactCollections(parsed) || !hasValidModelClassification(parsed)
                || snapshot.getFactCount() == null
                || snapshot.getFactCount() < 0 || snapshot.getFactCount() != parsed.factCount()
                || parsed.getLineCount() < 0) return null;
        if (PROGRAM_TYPES.contains(snapshot.getObjectType())) {
            return validProcedures(parsed) ? parsed : null;
        }
        return validFields(parsed) ? parsed : null;
    }

    private boolean hasFactCollections(RpglemaLightParseResult parsed) {
        return parsed.getProcedures() != null && parsed.getCopyReferences() != null && parsed.getCalls() != null
                && parsed.getFileAccesses() != null && parsed.getFields() != null
                && parsed.getBasedOnFiles() != null;
    }

    private boolean hasValidModelClassification(RpglemaLightParseResult parsed) {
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
        if("C".equals(parsed.getObjectType())) return "MODULE".equals(parsed.getModelRole())&&"IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope());
        return RpglemaLightParseResult.MODEL_ROLE_OTHER.equals(parsed.getModelRole());
    }

    private boolean validProcedures(RpglemaLightParseResult parsed) {
        return parsed.getProcedures().stream().allMatch(item -> item.getName() != null && !item.getName().isBlank()
                && item.getStartLine() > 0 && item.getEndLine() >= item.getStartLine()
                && item.getEndLine() <= parsed.getLineCount());
    }

    private boolean validFields(RpglemaLightParseResult parsed) {
        return parsed.getFields().stream().allMatch(item -> item.getName() != null && !item.getName().isBlank()
                && item.getLine() > 0 && item.getLine() <= parsed.getLineCount()
                && (item.getLength() == null || item.getLength() >= 0)
                && (item.getDecimalPlaces() == null || item.getDecimalPlaces() >= 0));
    }

    private void insertProgram(RpglemaAnalysisTaskDO task, ProgramPlan plan) {
        RpglemaSourceParseResultDO snapshot = plan.snapshot();
        RpglemaLightParseResult parsed = plan.parsed();
        RpglemaProgramModelDO program = new RpglemaProgramModelDO();
        copyRootProvenance(task, snapshot, program);
        program.setProgramName(parsed.getObjectName());
        program.setModelRole(parsed.getModelRole());program.setModelEvidence(parsed.getModelEvidence());
        program.setAnalysisScope(parsed.getAnalysisScope());program.setSourceRelativePath(parsed.getSourceRelativePath());
        program.setProgramType(parsed.getObjectType());
        program.setLineCount(parsed.getLineCount());
        program.setProcedureCount(parsed.getProcedures().size());
        program.setCopyReferenceCount(parsed.getCopyReferences().size());
        program.setOutboundCallCount(parsed.getCalls().size());
        program.setFileAccessCount(parsed.getFileAccesses().size());
        program.setSqlAccessCount((int) parsed.getFileAccesses().stream()
                .filter(access -> "SQL".equals(access.getDialect()) || access.getOperation() != null && access.getOperation().startsWith("SQL_"))
                .count());
        program.setSourceParseStatus(snapshot.getParseStatus());
        program.setProjectionStatus("SUCCESS");
        program.setAnalysisSource(snapshot.getParserVersion());
        programMapper.insert(program);
        for (RpglemaLightParseResult.Procedure fact : parsed.getProcedures()) {
            RpglemaProcedureModelDO procedure = new RpglemaProcedureModelDO();
            copyChildProvenance(task, snapshot, procedure);
            procedure.setProgramId(program.getId());
            procedure.setProcedureName(fact.getName()); procedure.setExported(fact.getExported());
            procedure.setStartLine(fact.getStartLine());
            procedure.setEndLine(fact.getEndLine());
            procedure.setAnalysisSource(snapshot.getParserVersion());
            procedureMapper.insert(procedure);
        }
    }

    private void insertDbFile(RpglemaAnalysisTaskDO task, DbFilePlan plan) {
        RpglemaSourceParseResultDO snapshot = plan.snapshot();
        RpglemaLightParseResult parsed = plan.parsed();
        RpglemaDbFileModelDO dbFile = new RpglemaDbFileModelDO();
        copyRootProvenance(task, snapshot, dbFile);
        dbFile.setObjectName(parsed.getObjectName());
        dbFile.setLfAccessPathJson(parsed.getLfAccessPath()==null?null:JsonUtils.toJsonString(parsed.getLfAccessPath()));
        dbFile.setObjectType(parsed.getObjectType());
        dbFile.setFieldCount(parsed.getFields().size());
        dbFile.setKeyFieldCount((int) parsed.getFields().stream().filter(RpglemaLightParseResult.DdsField::isKey).count());
        dbFile.setSourceParseStatus(snapshot.getParseStatus());
        dbFile.setProjectionStatus("SUCCESS");
        dbFile.setAnalysisSource(snapshot.getParserVersion());
        dbFileMapper.insert(dbFile);
        for (int index = 0; index < parsed.getFields().size(); index++) {
            RpglemaLightParseResult.DdsField fact = parsed.getFields().get(index);
            RpglemaDbFieldModelDO field = new RpglemaDbFieldModelDO();
            copyChildProvenance(task, snapshot, field);
            field.setDbFileId(dbFile.getId());
            field.setFieldName(fact.getName()); field.setKeyDirection(fact.getKeyDirection());field.setKeyOrdinal(fact.getKeyOrdinal());
            field.setDataType(fact.getDataType()); field.setFieldText(fact.getFieldText()); field.setRecordFormat(fact.getRecordFormat());
            field.setFieldLength(fact.getLength());
            field.setFieldScale(fact.getDecimalPlaces());
            field.setKeyFlag(fact.isKey());
            field.setOrdinalPosition(index + 1);
            field.setSourceLine(fact.getLine());
            field.setAnalysisSource(snapshot.getParserVersion());
            dbFieldMapper.insert(field);
        }
    }

    private void copyRootProvenance(RpglemaAnalysisTaskDO task, RpglemaSourceParseResultDO snapshot,
                                    Object target) {
        if (target instanceof RpglemaProgramModelDO item) {
            item.setProjectId(task.getProjectId()); item.setTaskId(task.getId());
            item.setSourceFileId(snapshot.getSourceFileId()); item.setUploadBatchId(snapshot.getUploadBatchId());
            item.setParseResultId(snapshot.getId()); item.setParserVersion(snapshot.getParserVersion());
            item.setSourceChecksum(snapshot.getSourceChecksum());
        } else if (target instanceof RpglemaDbFileModelDO item) {
            item.setProjectId(task.getProjectId()); item.setTaskId(task.getId());
            item.setSourceFileId(snapshot.getSourceFileId()); item.setUploadBatchId(snapshot.getUploadBatchId());
            item.setParseResultId(snapshot.getId()); item.setParserVersion(snapshot.getParserVersion());
            item.setSourceChecksum(snapshot.getSourceChecksum());
        }
    }

    private void copyChildProvenance(RpglemaAnalysisTaskDO task, RpglemaSourceParseResultDO snapshot,
                                     Object target) {
        if (target instanceof RpglemaProcedureModelDO item) {
            item.setProjectId(task.getProjectId()); item.setTaskId(task.getId());
            item.setSourceFileId(snapshot.getSourceFileId()); item.setUploadBatchId(snapshot.getUploadBatchId());
            item.setParseResultId(snapshot.getId()); item.setParserVersion(snapshot.getParserVersion());
            item.setSourceChecksum(snapshot.getSourceChecksum());
        } else if (target instanceof RpglemaDbFieldModelDO item) {
            item.setProjectId(task.getProjectId()); item.setTaskId(task.getId());
            item.setSourceFileId(snapshot.getSourceFileId()); item.setUploadBatchId(snapshot.getUploadBatchId());
            item.setParseResultId(snapshot.getId()); item.setParserVersion(snapshot.getParserVersion());
            item.setSourceChecksum(snapshot.getSourceChecksum());
        }
    }

    private boolean hasExisting(Long taskId) {
        return !programMapper.selectListByTaskId(taskId).isEmpty() || !dbFileMapper.selectListByTaskId(taskId).isEmpty()
                || procedureMapper.selectCountByTaskId(taskId) > 0 || dbFieldMapper.selectCountByTaskId(taskId) > 0;
    }

    private void verifyExisting(Long taskId, List<ProgramPlan> programs, int procedureCount,
                                List<DbFilePlan> dbFiles, int fieldCount) {
        List<RpglemaProgramModelDO> existingPrograms = programMapper.selectListByTaskId(taskId);
        List<RpglemaDbFileModelDO> existingDbFiles = dbFileMapper.selectListByTaskId(taskId);
        if (existingPrograms.size() != programs.size() || existingDbFiles.size() != dbFiles.size()
                || procedureMapper.selectCountByTaskId(taskId) != procedureCount
                || dbFieldMapper.selectCountByTaskId(taskId) != fieldCount
                || !rootKeys(existingPrograms, true).equals(planKeys(programs))
                || !rootKeys(existingDbFiles, false).equals(dbPlanKeys(dbFiles))) {
            throw new IllegalStateException("conflicting model projection already exists");
        }
        for (ProgramPlan plan : programs) if (Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(plan.snapshot().getParserVersion())) {
            var stored = existingPrograms.stream().filter(p -> p.getSourceFileId().equals(plan.snapshot().getSourceFileId())).findFirst().orElseThrow();
            var fact = plan.parsed();
            if (!Objects.equals(stored.getModelRole(), fact.getModelRole()) || !Objects.equals(stored.getAnalysisScope(), fact.getAnalysisScope())
                    || !Objects.equals(stored.getSourceRelativePath(), fact.getSourceRelativePath()) || !Objects.equals(stored.getModelEvidence(), fact.getModelEvidence()))
                throw new IllegalStateException("model asset replay evidence mismatch");
        }
        List<RpglemaDbFieldModelDO> storedFields = dbFieldMapper.selectListByTaskId(taskId);
        for (DbFilePlan plan : dbFiles) {
            RpglemaDbFileModelDO parent = existingDbFiles.stream().filter(d -> d.getSourceFileId().equals(plan.snapshot().getSourceFileId())).findFirst().orElseThrow();
            if (Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(plan.snapshot().getParserVersion()) && !Objects.equals(parent.getLfAccessPathJson(),
                    plan.parsed().getLfAccessPath() == null ? null : JsonUtils.toJsonString(plan.parsed().getLfAccessPath())))
                throw new IllegalStateException("LF access path replay evidence mismatch");
            for (int i = 0; i < plan.parsed().getFields().size(); i++) {
                final int position = i + 1;
                RpglemaLightParseResult.DdsField fact = plan.parsed().getFields().get(i);
                List<RpglemaDbFieldModelDO> matches = storedFields.stream().filter(f -> parent.getId().equals(f.getDbFileId())
                        && Objects.equals(f.getOrdinalPosition(), position)).toList();
                if (matches.size() != 1) throw new IllegalStateException("model field replay count mismatch");
                RpglemaDbFieldModelDO f = matches.getFirst();
                if (!Objects.equals(f.getFieldName(), fact.getName()) || !Objects.equals(f.getFieldLength(), fact.getLength())
                        || !Objects.equals(f.getFieldScale(), fact.getDecimalPlaces()) || !Objects.equals(f.getKeyFlag(), fact.isKey())
                        || !Objects.equals(f.getDataType(), fact.getDataType()) || !Objects.equals(f.getFieldText(), fact.getFieldText())
                        || (Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(plan.snapshot().getParserVersion()) && (!Objects.equals(f.getKeyDirection(), fact.getKeyDirection()) || !Objects.equals(f.getKeyOrdinal(), fact.getKeyOrdinal())))
                        || !Objects.equals(f.getRecordFormat(), fact.getRecordFormat()) || !Objects.equals(f.getSourceLine(), fact.getLine())
                        || !Objects.equals(f.getParseResultId(), plan.snapshot().getId()) || !Objects.equals(f.getSourceChecksum(), plan.snapshot().getSourceChecksum()))
                    throw new IllegalStateException("model field replay evidence mismatch");
            }
        }
    }

    private Set<String> rootKeys(List<?> rows, boolean program) {
        Set<String> keys = new HashSet<>();
        for (Object row : rows) {
            if (program) {
                RpglemaProgramModelDO item = (RpglemaProgramModelDO) row;
                keys.add(key(item.getSourceFileId(), item.getParseResultId(), item.getSourceChecksum()));
            } else {
                RpglemaDbFileModelDO item = (RpglemaDbFileModelDO) row;
                keys.add(key(item.getSourceFileId(), item.getParseResultId(), item.getSourceChecksum()));
            }
        }
        return keys;
    }

    private Set<String> planKeys(List<ProgramPlan> plans) {
        Set<String> keys = new HashSet<>();
        plans.forEach(plan -> keys.add(key(plan.snapshot().getSourceFileId(), plan.snapshot().getId(),
                plan.snapshot().getSourceChecksum())));
        return keys;
    }

    private Set<String> dbPlanKeys(List<DbFilePlan> plans) {
        Set<String> keys = new HashSet<>();
        plans.forEach(plan -> keys.add(key(plan.snapshot().getSourceFileId(), plan.snapshot().getId(),
                plan.snapshot().getSourceChecksum())));
        return keys;
    }

    private String key(Long sourceFileId, Long parseResultId, String checksum) {
        return sourceFileId + ":" + parseResultId + ":" + checksum;
    }

    private boolean isModelType(String type) {
        return PROGRAM_TYPES.contains(type) || DB_TYPES.contains(type);
    }

    private RpglemaModelProjectionOutcome outcome(List<RpglemaModelProjectionOutcome.Diagnostic> diagnostics,
                                                   int programs, int procedures, int dbFiles, int fields) {
        Set<Long> partialSourceIds = new LinkedHashSet<>();
        diagnostics.forEach(item -> partialSourceIds.add(item.sourceFileId()));
        return new RpglemaModelProjectionOutcome(partialSourceIds, programs, procedures, dbFiles, fields,
                diagnostics);
    }

    private record ProgramPlan(RpglemaSourceParseResultDO snapshot, RpglemaLightParseResult parsed) {}
    private record DbFilePlan(RpglemaSourceParseResultDO snapshot, RpglemaLightParseResult parsed) {}
}
