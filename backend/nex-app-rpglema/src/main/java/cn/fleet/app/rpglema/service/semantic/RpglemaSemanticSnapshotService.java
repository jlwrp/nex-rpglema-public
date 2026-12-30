package cn.fleet.app.rpglema.service.semantic;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.semantic.RpglemaSemanticSnapshotDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.mysql.semantic.RpglemaSemanticSnapshotMapper;
import cn.fleet.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Service
public class RpglemaSemanticSnapshotService {
    @Resource private RpglemaSemanticSnapshotMapper snapshotMapper;
    @Resource private RpglemaSemanticSourceParser parser;
    @Resource private RpglemaAnalysisProperties analysisProperties;

    public boolean supports(String fileType) {
        return parser.supports(fileType);
    }

    public RpglemaSemanticCaptureOutcome capture(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO source,
                                                  RpglemaSourceParseResultDO parseResult, String content) {
        validateProvenance(task, source, parseResult);
        try {
            RpglemaSemanticParseResult parsed = parser.parse(parseResult.getObjectType(), parseResult.getObjectName(),
                    content, analysisProperties.getMaxFactsPerFile());
            String json = JsonUtils.toJsonString(parsed);
            if (json.getBytes(StandardCharsets.UTF_8).length > analysisProperties.getMaxResultJsonBytes()) {
                throw new RpglemaSemanticSourceParser.FactLimitExceededException();
            }
            String digest = parser.digest(parsed);
            RpglemaSemanticSnapshotDO row = baseRow(task, source, parseResult);
            row.setExtractionStatus("SUCCESS");
            row.setFactCount(parsed.getFacts().size());
            row.setDiagnosticCount(0);
            row.setSemanticDigest(digest);
            row.setResultJson(json);
            insertOrVerify(row);
            return RpglemaSemanticCaptureOutcome.success(parsed.getFacts().size());
        } catch (RpglemaSemanticSourceParser.FactLimitExceededException error) {
            RpglemaSemanticSnapshotDO row = baseRow(task, source, parseResult);
            row.setExtractionStatus("PARTIAL");
            row.setFactCount(0);
            row.setDiagnosticCount(1);
            row.setErrorCode("SEMANTIC_RESULT_LIMIT");
            insertOrVerify(row);
            return RpglemaSemanticCaptureOutcome.partial("SEMANTIC_RESULT_LIMIT");
        }
    }

    private void validateProvenance(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO source,
                                    RpglemaSourceParseResultDO parseResult) {
        if (task.getId() == null || task.getProjectId() == null || source.getId() == null
                || source.getUploadBatchId() == null || parseResult.getId() == null
                || !Objects.equals(task.getId(), parseResult.getTaskId())
                || !Objects.equals(task.getProjectId(), parseResult.getProjectId())
                || !Objects.equals(source.getId(), parseResult.getSourceFileId())
                || !Objects.equals(source.getUploadBatchId(), parseResult.getUploadBatchId())
                || parseResult.getSourceChecksum() == null
                || !parseResult.getSourceChecksum().matches("[0-9a-fA-F]{64}")) {
            throw new IllegalStateException("invalid semantic snapshot provenance");
        }
    }

    private RpglemaSemanticSnapshotDO baseRow(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO source,
                                               RpglemaSourceParseResultDO parseResult) {
        RpglemaSemanticSnapshotDO row = new RpglemaSemanticSnapshotDO();
        row.setProjectId(task.getProjectId());
        row.setTaskId(task.getId());
        row.setSourceFileId(source.getId());
        row.setUploadBatchId(source.getUploadBatchId());
        row.setParseResultId(parseResult.getId());
        row.setSemanticVersion(RpglemaSemanticSourceParser.VERSION);
        row.setSourceChecksum(parseResult.getSourceChecksum().toLowerCase());
        row.setObjectName(parseResult.getObjectName());
        row.setObjectType(parseResult.getObjectType());
        return row;
    }

    private void insertOrVerify(RpglemaSemanticSnapshotDO candidate) {
        RpglemaSemanticSnapshotDO existing = snapshotMapper.selectByTaskIdAndSourceFileId(
                candidate.getTaskId(), candidate.getSourceFileId());
        if (existing == null) {
            snapshotMapper.insert(candidate);
            return;
        }
        if (!same(existing, candidate)) throw new IllegalStateException("semantic snapshot immutability conflict");
    }

    private boolean same(RpglemaSemanticSnapshotDO left, RpglemaSemanticSnapshotDO right) {
        return Objects.equals(left.getProjectId(), right.getProjectId())
                && Objects.equals(left.getTaskId(), right.getTaskId())
                && Objects.equals(left.getSourceFileId(), right.getSourceFileId())
                && Objects.equals(left.getUploadBatchId(), right.getUploadBatchId())
                && Objects.equals(left.getParseResultId(), right.getParseResultId())
                && Objects.equals(left.getSemanticVersion(), right.getSemanticVersion())
                && Objects.equals(left.getSourceChecksum(), right.getSourceChecksum())
                && Objects.equals(left.getObjectName(), right.getObjectName())
                && Objects.equals(left.getObjectType(), right.getObjectType())
                && Objects.equals(left.getExtractionStatus(), right.getExtractionStatus())
                && Objects.equals(left.getFactCount(), right.getFactCount())
                && Objects.equals(left.getDiagnosticCount(), right.getDiagnosticCount())
                && Objects.equals(left.getSemanticDigest(), right.getSemanticDigest())
                && Objects.equals(left.getResultJson(), right.getResultJson())
                && Objects.equals(left.getErrorCode(), right.getErrorCode());
    }
}
