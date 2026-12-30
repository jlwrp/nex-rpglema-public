package cn.fleet.app.rpglema.dal.dataobject.source;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data @EqualsAndHashCode(callSuper = true)
@TableName("rpglema_source_version_head")
public class RpglemaSourceVersionHeadDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long versionId;
}
