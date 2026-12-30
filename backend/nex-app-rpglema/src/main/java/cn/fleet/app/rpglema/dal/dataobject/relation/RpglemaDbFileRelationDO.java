package cn.fleet.app.rpglema.dal.dataobject.relation;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_db_file_relation")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbFileRelationDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long sourceFileId; private Long uploadBatchId;
    private Long parseResultId; private String parserVersion; private String sourceChecksum;
    private Integer factOrdinal; private Long sourceDbFileId; private String referenceName;
    private String relationType; private Integer sourceLine; private String resolutionStatus;
    private Integer candidateCount; private Long targetDbFileId; private Long targetSourceFileId;
    private Long targetParseResultId; private String targetSourceChecksum; private String analysisSource;
}
