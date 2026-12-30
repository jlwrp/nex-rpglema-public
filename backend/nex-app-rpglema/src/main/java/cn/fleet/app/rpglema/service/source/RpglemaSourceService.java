package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFilePageReqVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFileUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceTreeNodeRespVO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.framework.common.pojo.PageResult;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface RpglemaSourceService {

    RpglemaUploadBatchDO uploadZip(Long projectId, MultipartFile file, Long loginUserId);

    RpglemaUploadBatchDO uploadDirectory(Long projectId, MultipartFile[] files, String[] relativePaths,
                                          Long loginUserId);

    PageResult<RpglemaSourceFileDO> getSourceFilePage(RpglemaSourceFilePageReqVO request, Long loginUserId);

    List<RpglemaSourceTreeNodeRespVO> getSourceTree(Long projectId, Long loginUserId);

    RpglemaSourceFileDO getSourceFile(Long projectId, Long sourceFileId, Long loginUserId);

    RpglemaSourceContentRespVO getSourceContent(Long projectId, Long sourceFileId, Integer line,
                                                Integer endLine, Long loginUserId);

    RpglemaSourceContentRespVO getVerifiedSourceContent(Long projectId, Long sourceFileId,
            String expectedChecksum, Integer line, Integer endLine, Long loginUserId);

    void updateSourceFile(Long projectId, Long sourceFileId, RpglemaSourceFileUpdateReqVO request,
                          Long loginUserId);

    List<RpglemaUploadBatchDO> getUploadBatches(Long projectId, Long loginUserId);

}
