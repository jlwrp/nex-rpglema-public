package cn.fleet.app.rpglema.controller.admin.ai.vo;

import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;

import java.time.LocalDateTime;

@lombok.Data
public class RpglemaAiRecordRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id;
    private Long taskId;
    private String targetType;
    private Long targetId;
    private String generationType;
    private String modelProvider;
    private String modelName;
    private String promptSummary;
    private String outputContent;
    private String sourceRefs;
    private String generationStatus;
    private String errorMessage;
    private String confirmStatus;
    private Long retryOfId;
    private Long confirmedBy;
    private LocalDateTime confirmedTime;
    private String manualRemark;
    public static RpglemaAiRecordRespVO of(RpglemaAiGenerationRecordDO value) {
        return cn.fleet.framework.common.util.object.BeanUtils.toBean(value, RpglemaAiRecordRespVO.class);
    }
}
