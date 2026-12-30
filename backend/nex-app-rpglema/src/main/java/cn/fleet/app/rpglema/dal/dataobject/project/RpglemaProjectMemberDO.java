package cn.fleet.app.rpglema.dal.dataobject.project;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_project_member")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProjectMemberDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long projectId;
    private Long userId;
    private String projectRole;
    private Boolean enabled;
    private String remark;

}
