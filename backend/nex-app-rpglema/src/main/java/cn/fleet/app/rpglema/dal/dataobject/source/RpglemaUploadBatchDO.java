package cn.fleet.app.rpglema.dal.dataobject.source;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_upload_batch")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaUploadBatchDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long projectId;
    private String batchNo;
    private String uploadType;
    private String originalFileName;
    private String originalObjectKey;
    private String contentRootObjectKey;
    private Integer fileCount;
    private Long totalSize;
    private String uploadStatus;

}
