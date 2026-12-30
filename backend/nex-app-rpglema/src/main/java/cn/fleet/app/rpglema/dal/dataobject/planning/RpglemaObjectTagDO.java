package cn.fleet.app.rpglema.dal.dataobject.planning;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_object_tag")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaObjectTagDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String objectType;
    private Long objectId;
    private String objectName;
    private String tagType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String tagValue;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}
