package cn.fleet.app.rpglema.service.lineage;

import cn.fleet.app.rpglema.controller.admin.lineage.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.*;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.*;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.LINEAGE_RESULT_UNAVAILABLE;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
@Transactional(readOnly = true)
public class RpglemaLineageQueryService {
    static final int TEXT_LIMIT = 64 * 1024;
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaLineageProjectionManifestMapper manifestMapper;
    @Resource private RpglemaLineageEvidenceMapper evidenceMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;
    @Resource private RpglemaLineageExplanationService explanationService;

    public RpglemaLineageSummaryRespVO summary(Long projectId, Long taskId, Long userId) {
        positive(taskId);
        projectService.getProject(projectId, userId);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(taskId, task.getId())
                || !Objects.equals(projectId, task.getProjectId())) throw exception(LINEAGE_RESULT_UNAVAILABLE);
        RpglemaLineageSummaryRespVO result = new RpglemaLineageSummaryRespVO();
        result.setTaskId(taskId); result.setTaskStatus(task.getTaskStatus());
        if (!Set.of("SUCCESS", "PARTIAL").contains(Objects.toString(task.getTaskStatus(), ""))) {
            result.setState("TASK_NOT_USABLE"); return result;
        }
        RpglemaLineageProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId);
        if (manifest == null) { result.setState("NOT_PUBLISHED"); return result; }
        if (!Objects.equals(projectId, manifest.getProjectId()) || !Objects.equals(taskId, manifest.getTaskId())) {
            throw exception(LINEAGE_RESULT_UNAVAILABLE);
        }
        if (!RpglemaLineageProjectionService.supportedVersion(manifest.getProjectionVersion())
                || !"COMPLETED".equals(manifest.getProjectionStatus())) {
            result.setState("UNSUPPORTED_VERSION"); return result;
        }
        result = BeanUtils.toBean(manifest, RpglemaLineageSummaryRespVO.class);
        result.setTaskStatus(task.getTaskStatus()); result.setState("AVAILABLE"); return result;
    }

    public PageResult<RpglemaLineageEvidenceRespVO> page(Long projectId, RpglemaLineagePageReqVO request, Long userId) {
        validate(request);
        available(summary(projectId, request.getTaskId(), userId));
        PageResult<RpglemaLineageEvidenceDO> page = evidenceMapper.selectEvidencePage(projectId, request);
        if (page.getList().stream().anyMatch(row -> !Objects.equals(projectId, row.getProjectId())
                || !Objects.equals(request.getTaskId(), row.getTaskId()))) throw exception(LINEAGE_RESULT_UNAVAILABLE);
        List<RpglemaLineageEvidenceRespVO> rows = page.getList().stream()
                .map(row -> BeanUtils.toBean(row, RpglemaLineageEvidenceRespVO.class)).toList();
        enrich(projectId, request.getTaskId(), rows);
        explanationService.explain(projectId, request.getTaskId(), page.getList(), rows);
        return new PageResult<>(rows, page.getTotal());
    }

    public RpglemaLineageDetailRespVO detail(Long projectId, Long taskId, Long evidenceId, Long userId) {
        positive(evidenceId);
        available(summary(projectId, taskId, userId));
        RpglemaLineageEvidenceDO row = evidenceMapper.selectEvidence(projectId, taskId, evidenceId);
        if (row == null || !Objects.equals(projectId, row.getProjectId()) || !Objects.equals(taskId, row.getTaskId())
                || !Objects.equals(evidenceId, row.getId())) throw exception(LINEAGE_RESULT_UNAVAILABLE);
        RpglemaLineageDetailRespVO result = BeanUtils.toBean(row, RpglemaLineageDetailRespVO.class);
        Text statement = text(row.getStatementText()); Text expression = text(row.getExpressionText());
        result.setStatementText(statement.value()); result.setStatementOriginalBytes(statement.bytes());
        result.setStatementTruncated(statement.truncated());
        result.setExpressionText(expression.value()); result.setExpressionOriginalBytes(expression.bytes());
        result.setExpressionTruncated(expression.truncated());
        enrich(projectId, taskId, List.of(result));
        explanationService.explain(projectId, taskId, List.of(row), List.of(result)); return result;
    }

    private void enrich(Long projectId, Long taskId, List<? extends RpglemaLineageEvidenceRespVO> rows) {
        Set<Long> programs = ids(rows, RpglemaLineageEvidenceRespVO::getOwnerProgramId);
        Set<Long> files = ids(rows, RpglemaLineageEvidenceRespVO::getResolvedDbFileId);
        Set<Long> fields = ids(rows, RpglemaLineageEvidenceRespVO::getResolvedDbFieldId);
        Map<Long, String> programNames = new HashMap<>(), fileNames = new HashMap<>(), fieldNames = new HashMap<>();
        if (!programs.isEmpty()) programMapper.selectList(new LambdaQueryWrapperX<RpglemaProgramModelDO>()
                .eq(RpglemaProgramModelDO::getProjectId, projectId).eq(RpglemaProgramModelDO::getTaskId, taskId)
                .in(RpglemaProgramModelDO::getId, programs)
                .select(RpglemaProgramModelDO::getId, RpglemaProgramModelDO::getProgramName))
                .forEach(item -> programNames.put(item.getId(), item.getProgramName()));
        if (!files.isEmpty()) dbFileMapper.selectList(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getProjectId, projectId).eq(RpglemaDbFileModelDO::getTaskId, taskId)
                .in(RpglemaDbFileModelDO::getId, files)
                .select(RpglemaDbFileModelDO::getId, RpglemaDbFileModelDO::getObjectName))
                .forEach(item -> fileNames.put(item.getId(), item.getObjectName()));
        if (!fields.isEmpty()) dbFieldMapper.selectList(new LambdaQueryWrapperX<RpglemaDbFieldModelDO>()
                .eq(RpglemaDbFieldModelDO::getProjectId, projectId).eq(RpglemaDbFieldModelDO::getTaskId, taskId)
                .in(RpglemaDbFieldModelDO::getId, fields)
                .select(RpglemaDbFieldModelDO::getId, RpglemaDbFieldModelDO::getFieldName))
                .forEach(item -> fieldNames.put(item.getId(), item.getFieldName()));
        rows.forEach(row -> {
            row.setOwnerProgramName(programNames.get(row.getOwnerProgramId()));
            row.setResolvedDbFileName(fileNames.get(row.getResolvedDbFileId()));
            row.setResolvedDbFieldName(fieldNames.get(row.getResolvedDbFieldId()));
        });
    }

    private Set<Long> ids(List<? extends RpglemaLineageEvidenceRespVO> rows,
                          Function<RpglemaLineageEvidenceRespVO, Long> key) {
        return rows.stream().map(key).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private void available(RpglemaLineageSummaryRespVO summary) {
        if (!"AVAILABLE".equals(summary.getState())) throw exception(LINEAGE_RESULT_UNAVAILABLE);
    }

    private void positive(Long value) {
        if (value == null || value <= 0) throw exception(cn.fleet.app.rpglema.enums.ErrorCodeConstants.LINEAGE_QUERY_INVALID);
    }

    private void validate(RpglemaLineagePageReqVO request) {
        positive(request.getTaskId());
        if (request.getPageNo() == null || request.getPageNo() < 1 || request.getPageSize() == null
                || request.getPageSize() < 1 || request.getPageSize() > 100) invalid();
        for (Long id : Arrays.asList(request.getSourceFileId(), request.getOwnerProgramId(),
                request.getResolvedDbFileId(), request.getResolvedDbFieldId())) if (id != null) positive(id);
        request.setRelationType(enumValue(request.getRelationType(), Set.of("ASSIGN", "COMPUTE", "CONDITION",
                "PARAM", "OUTPUT", "FILE_FIELD_USE", "DATA_WRITE")));
        request.setEdgeRole(enumValue(request.getEdgeRole(), Set.of("DATA_FLOW", "CONTROL_USE", "FIELD_USE", "WRITE_SINK")));
        request.setResolutionStatus(enumValue(request.getResolutionStatus(), Set.of("RESOLVED", "UNRESOLVED", "AMBIGUOUS")));
        if (request.getName() != null) {
            request.setName(request.getName().trim()); if (request.getName().length() > 128) invalid();
        }
    }

    private String enumValue(String value, Set<String> allowed) {
        if (value == null || value.isBlank()) return null;
        if (!allowed.contains(value)) invalid(); return value;
    }

    private void invalid() { throw exception(cn.fleet.app.rpglema.enums.ErrorCodeConstants.LINEAGE_QUERY_INVALID); }

    static Text text(String input) {
        if (input == null) return new Text(null, 0, false);
        int bytes = input.getBytes(StandardCharsets.UTF_8).length;
        if (bytes <= TEXT_LIMIT) return new Text(input, bytes, false);
        int end = 0, used = 0;
        while (end < input.length()) {
            int codePoint = input.codePointAt(end);
            int size = codePoint <= 0x7f ? 1 : codePoint <= 0x7ff ? 2 : codePoint <= 0xffff ? 3 : 4;
            if (used + size > TEXT_LIMIT) break;
            used += size; end += Character.charCount(codePoint);
        }
        return new Text(input.substring(0, end), bytes, true);
    }

    record Text(String value, int bytes, boolean truncated) {}
}
