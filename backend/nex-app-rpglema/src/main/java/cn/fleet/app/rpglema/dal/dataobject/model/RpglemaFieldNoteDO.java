package cn.fleet.app.rpglema.dal.dataobject.model;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;

/** Append-only manual overlay; parser evidence is never changed. */
@TableName("rpglema_field_note")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaFieldNoteDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long dbFileId;
    private Long fieldId;
    private Integer revision;
    private Boolean overridden;
    private String noteText;
}
