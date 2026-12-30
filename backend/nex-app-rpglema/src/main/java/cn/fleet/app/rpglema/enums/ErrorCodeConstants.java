package cn.fleet.app.rpglema.enums;

import cn.fleet.framework.common.exception.ErrorCode;

/** RPGLE-MA application error codes. */
public interface ErrorCodeConstants {
    ErrorCode FIELD_NOTE_CONFLICT = new ErrorCode(1_100_011_001, "字段说明已被更新，请刷新后再保存");

    ErrorCode PROJECT_NOT_EXISTS = new ErrorCode(1_100_001_001, "项目不存在");
    ErrorCode PROJECT_CODE_DUPLICATE = new ErrorCode(1_100_001_002, "项目编码已存在");
    ErrorCode PROJECT_ACCESS_DENIED = new ErrorCode(1_100_001_003, "无权访问该项目");
    ErrorCode PROJECT_MEMBER_NOT_EXISTS = new ErrorCode(1_100_001_004, "项目成员不存在");
    ErrorCode PROJECT_ROLE_INVALID = new ErrorCode(1_100_001_005, "项目角色不合法");
    ErrorCode PROJECT_OWNER_REQUIRED = new ErrorCode(1_100_001_006, "项目必须保留至少一个启用的负责人");

    ErrorCode SOURCE_UPLOAD_EMPTY = new ErrorCode(1_100_002_001, "上传内容不能为空");
    ErrorCode SOURCE_UPLOAD_INVALID_PATH = new ErrorCode(1_100_002_002, "源码路径不安全");
    ErrorCode SOURCE_UPLOAD_FAILED = new ErrorCode(1_100_002_003, "源码上传失败");
    ErrorCode SOURCE_FILE_NOT_EXISTS = new ErrorCode(1_100_002_004, "源码文件不存在");
    ErrorCode SOURCE_FILE_TOO_LARGE = new ErrorCode(1_100_002_005, "源码文件过大，暂不支持在线查看");
    ErrorCode SOURCE_UPLOAD_DUPLICATE_PATH = new ErrorCode(1_100_002_006, "上传内容包含重复相对路径：{}");
    ErrorCode SOURCE_ARCHIVE_TOO_LARGE = new ErrorCode(1_100_002_007, "ZIP 文件超过允许大小");
    ErrorCode SOURCE_ENTRY_TOO_LARGE = new ErrorCode(1_100_002_008, "单个源码文件超过允许大小");
    ErrorCode SOURCE_ENTRY_COUNT_EXCEEDED = new ErrorCode(1_100_002_009, "上传文件数量超过限制");
    ErrorCode SOURCE_EXPANDED_SIZE_EXCEEDED = new ErrorCode(1_100_002_010, "解压后源码总量超过限制");
    ErrorCode SOURCE_COMPRESSION_RATIO_EXCEEDED = new ErrorCode(1_100_002_011, "ZIP 压缩比异常");
    ErrorCode SOURCE_ENCODING_INVALID = new ErrorCode(1_100_002_012, "源码编码不受支持");
    ErrorCode SOURCE_VIEW_RANGE_INVALID = new ErrorCode(1_100_002_013, "单次查看源码行数超过限制");
    ErrorCode SOURCE_DIRECTORY_MAPPING_INVALID = new ErrorCode(1_100_002_014, "目录文件与相对路径不匹配");
    ErrorCode SOURCE_VERSION_PREVIEW_STALE = new ErrorCode(1_100_002_015, "当前源码已变化，请重新导入并核对差异");
    ErrorCode SOURCE_VERSION_CONTENT_INVALID = new ErrorCode(1_100_002_016, "源码版本文件不可用或校验失败");
    ErrorCode SOURCE_IMPORT_JOB_INVALID = new ErrorCode(1_100_002_017, "导入记录状态或内容不匹配，请刷新核对");

    ErrorCode ANALYSIS_TASK_NOT_EXISTS = new ErrorCode(1_100_003_001, "分析任务不存在");
    ErrorCode ANALYSIS_TASK_RUNNING = new ErrorCode(1_100_003_002, "项目已有执行中的分析任务");
    ErrorCode ANALYSIS_SOURCE_EMPTY = new ErrorCode(1_100_003_003, "项目暂无可分析源码");
    ErrorCode ANALYSIS_BATCH_NOT_EXISTS = new ErrorCode(1_100_003_004, "上传批次不存在");
    ErrorCode ANALYSIS_TENANT_REQUIRED = new ErrorCode(1_100_003_005, "分析任务缺少租户上下文");
    ErrorCode ANALYSIS_BATCH_SOURCE_UNAVAILABLE = new ErrorCode(1_100_003_007,
            "该批次的部分或全部源码已被后续上传替换，无法按原批次重跑；请新建分析选择当前源码批次");

    ErrorCode PARSER_HISTORY_REANALYSIS_REQUIRED = new ErrorCode(1_100_003_006, "请创建新分析任务，历史证据不重新投影");

    ErrorCode MODEL_RESULT_NOT_EXISTS = new ErrorCode(1_100_004_001, "程序或数据库模型不存在");
    ErrorCode SOURCE_ANALYSIS_VERSION_CHANGED = new ErrorCode(1_100_004_020, "源码与本次分析版本不一致，请选择对应版本或重新分析");
    ErrorCode RELATION_RESULT_NOT_EXISTS = new ErrorCode(1_100_005_001, "关系投影结果不存在");

    ErrorCode REPORT_NOT_EXISTS = new ErrorCode(1_100_006_001, "报告不存在");
    ErrorCode REPORT_TYPE_UNSUPPORTED = new ErrorCode(1_100_006_002, "报告类型不受支持：{}");
    ErrorCode REPORT_FORMAT_UNSUPPORTED = new ErrorCode(1_100_006_003, "报告格式不受支持：{}");
    ErrorCode REPORT_INPUT_INVALID = new ErrorCode(1_100_006_004, "报告输入快照不存在或不一致");
    ErrorCode REPORT_CONTENT_TOO_LARGE = new ErrorCode(1_100_006_005, "报告内容超过允许大小");
    ErrorCode REPORT_GENERATION_FAILED = new ErrorCode(1_100_006_006, "报告生成失败");
    ErrorCode REPORT_CONTENT_INVALID = new ErrorCode(1_100_006_007, "报告内容校验失败");
    ErrorCode LINEAGE_RESULT_UNAVAILABLE = new ErrorCode(1_100_007_001, "血缘证据不可访问或不可用");
    ErrorCode LINEAGE_QUERY_INVALID = new ErrorCode(1_100_007_002, "血缘证据查询参数不合法");
    ErrorCode RULE_RESULT_UNAVAILABLE = new ErrorCode(1_100_008_001, "业务规则候选不可访问或不可用");
    ErrorCode RULE_CANDIDATE_NOT_EXISTS = new ErrorCode(1_100_008_002, "业务规则候选不存在");
    ErrorCode RULE_DECISION_INVALID = new ErrorCode(1_100_008_003, "业务规则确认状态不合法");
    ErrorCode RISK_RESULT_UNAVAILABLE = new ErrorCode(1_100_009_001, "风险评估结果不可访问或不可用");
    ErrorCode RISK_CANDIDATE_NOT_EXISTS = new ErrorCode(1_100_009_002, "风险项不存在");
    ErrorCode RISK_QUERY_INVALID = new ErrorCode(1_100_009_003, "风险查询参数不合法");
    ErrorCode RISK_DECISION_INVALID = new ErrorCode(1_100_009_004, "风险处置参数不合法");
    ErrorCode PLANNING_RESULT_UNAVAILABLE = new ErrorCode(1_100_010_001, "迁移规划结果不可访问或不可用");
    ErrorCode OBJECT_TAG_NOT_EXISTS = new ErrorCode(1_100_010_002, "对象标签不存在");
    ErrorCode OBJECT_TAG_INVALID = new ErrorCode(1_100_010_003, "对象标签与分析任务不一致");

}
