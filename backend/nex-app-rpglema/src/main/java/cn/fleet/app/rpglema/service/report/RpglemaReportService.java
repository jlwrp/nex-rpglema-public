package cn.fleet.app.rpglema.service.report;

import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportContentRespVO;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportComparisonRespVO;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportGenerateReqVO;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportDO;
import cn.fleet.framework.common.pojo.PageResult;

public interface RpglemaReportService {
    Long generate(Long projectId, RpglemaReportGenerateReqVO request, Long userId);
    PageResult<RpglemaReportDO> getPage(Long projectId, RpglemaReportPageReqVO request, Long userId);
    RpglemaReportDO get(Long projectId, Long reportId, Long userId);
    RpglemaReportComparisonRespVO compare(Long projectId, Long reportId, Long userId);
    RpglemaReportContentRespVO getContent(Long projectId, Long reportId, String format, Long userId);
    DownloadFile getDownload(Long projectId, Long reportId, String format, Long userId);

    record DownloadFile(String fileName, String contentType, byte[] content) {}
}
