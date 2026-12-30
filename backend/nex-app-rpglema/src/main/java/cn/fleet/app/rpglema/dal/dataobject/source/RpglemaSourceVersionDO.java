package cn.fleet.app.rpglema.dal.dataobject.source;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data @EqualsAndHashCode(callSuper = true)
@TableName("rpglema_source_version")
public class RpglemaSourceVersionDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private String versionName;
    private Long baseVersionId;
    private String baseManifestDigest;
    private String versionStatus;
    private String importMode;
    private String manifestJson;
    private String previewJson;
    private String manifestDigest;
    private Integer fileCount;
    private Long analysisBatchId;
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Boolean currentVersion;
}
