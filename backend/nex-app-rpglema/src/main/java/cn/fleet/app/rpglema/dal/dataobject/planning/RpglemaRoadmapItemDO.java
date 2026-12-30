package cn.fleet.app.rpglema.dal.dataobject.planning;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_roadmap_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaRoadmapItemDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long stageId;
    private String itemNo;
    private String itemType;
    private String itemCategory;
    private Long itemRefId;
    private String itemName;
    private String itemDescription;
    private String priority;
    private String reason;
    private String manualRemark;
}
