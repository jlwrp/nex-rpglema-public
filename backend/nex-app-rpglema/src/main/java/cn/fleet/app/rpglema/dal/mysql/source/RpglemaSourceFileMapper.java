package cn.fleet.app.rpglema.dal.mysql.source;

import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFilePageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaSourceFileMapper extends BaseMapperX<RpglemaSourceFileDO> {
    @org.apache.ibatis.annotations.Select("SELECT COALESCE((SELECT v.analysis_batch_id FROM rpglema_source_version_head h JOIN rpglema_source_version v ON v.id=h.version_id AND v.tenant_id=h.tenant_id WHERE h.project_id=#{projectId} AND h.deleted=0 AND v.deleted=0),0)")
    Long currentScope(Long projectId);


    default Long selectCountByProjectIdAndUploadBatchId(Long projectId, Long uploadBatchId) {
        LambdaQueryWrapperX<RpglemaSourceFileDO> query = new LambdaQueryWrapperX<RpglemaSourceFileDO>()
                .eq(RpglemaSourceFileDO::getProjectId, projectId);
        if (uploadBatchId == null) query.eq(RpglemaSourceFileDO::getSourceVersionId, currentScope(projectId));
        else query.eq(RpglemaSourceFileDO::getUploadBatchId, uploadBatchId);
        return selectCount(query);
    }

    default PageResult<RpglemaSourceFileDO> selectSourceFilePage(RpglemaSourceFilePageReqVO request) {
        LambdaQueryWrapperX<RpglemaSourceFileDO> query = new LambdaQueryWrapperX<RpglemaSourceFileDO>()
                .eq(RpglemaSourceFileDO::getProjectId, request.getProjectId())
                .eq(RpglemaSourceFileDO::getSourceVersionId, currentScope(request.getProjectId()))
                .eqIfPresent(RpglemaSourceFileDO::getFileType, request.getFileType())
                .eqIfPresent(RpglemaSourceFileDO::getParseStatus, request.getParseStatus());
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            String keyword = request.getKeyword().trim();
            query.and(wrapper -> wrapper.like(RpglemaSourceFileDO::getRelativePath, keyword)
                    .or().like(RpglemaSourceFileDO::getFileName, keyword)
                    .or().like(RpglemaSourceFileDO::getMemberName, keyword));
        }
        return selectPage(request, query.orderByAsc(RpglemaSourceFileDO::getRelativePath));
    }

    default List<RpglemaSourceFileDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSourceFileDO>()
                .eq(RpglemaSourceFileDO::getProjectId, projectId)
                .eq(RpglemaSourceFileDO::getSourceVersionId, currentScope(projectId))
                .orderByAsc(RpglemaSourceFileDO::getRelativePath));
    }

    default List<RpglemaSourceFileDO> selectListByProjectIdAndUploadBatchId(Long projectId, Long uploadBatchId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSourceFileDO>()
                .eq(RpglemaSourceFileDO::getProjectId, projectId)
                .eq(RpglemaSourceFileDO::getUploadBatchId, uploadBatchId)
                .orderByAsc(RpglemaSourceFileDO::getRelativePath));
    }

    default RpglemaSourceFileDO selectByProjectIdAndRelativePathKey(Long projectId, String relativePathKey) {
        return selectOne(new LambdaQueryWrapperX<RpglemaSourceFileDO>()
                .eq(RpglemaSourceFileDO::getProjectId, projectId)
                .eq(RpglemaSourceFileDO::getSourceVersionId, 0L)
                .eq(RpglemaSourceFileDO::getRelativePathKey, relativePathKey));
    }

}
