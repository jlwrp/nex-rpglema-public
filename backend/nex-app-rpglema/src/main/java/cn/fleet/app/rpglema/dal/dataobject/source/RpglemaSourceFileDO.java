package cn.fleet.app.rpglema.dal.dataobject.source;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_source_file")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaSourceFileDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long projectId;
    private Long uploadBatchId;
    private Long sourceVersionId;
    private String relativePath;
    private String relativePathKey;
    private String fileName;
    private String memberName;
    private String moduleName;
    private String sourceFileName;
    private String libraryName;
    private String fileType;
    private String manualFileType;
    private String encoding;
    private Long fileSize;
    private Integer lineCount;
    private Integer codeLineCount;
    private Integer commentLineCount;
    private Integer blankLineCount;
    private String storageObjectKey;
    private String parseStatus;
    private String parseMessage;
    private String checksum;
    private String description;

}
