package cn.fleet.app.rpglema.controller.admin.planning.vo;

import cn.fleet.app.rpglema.dal.dataobject.planning.*;

import java.util.List;

public record RpglemaPlanningSnapshotRespVO(Long taskId,
                                             List<Migration> migrations,
                                             List<TestCase> tests,
                                             List<Stage> stages,
                                             List<Item> items) {
    public static RpglemaPlanningSnapshotRespVO of(Long taskId,
            List<RpglemaMigrationSuggestionDO> migrations, List<RpglemaTestSuggestionDO> tests,
            List<RpglemaRoadmapStageDO> stages, List<RpglemaRoadmapItemDO> items) {
        return new RpglemaPlanningSnapshotRespVO(taskId,
                migrations.stream().map(Migration::of).toList(), tests.stream().map(TestCase::of).toList(),
                stages.stream().map(Stage::of).toList(), items.stream().map(Item::of).toList());
    }

    public record Migration(Long id, String suggestionNo, String sourceType, Long sourceId, String sourceName,
                            String targetLayer, String targetPackage, String targetClassName,
                            String targetMethodName, String suggestionContent, String codeSnippet, String riskNote,
                            String confidence, String confirmStatus, String manualRemark) {
        public static Migration of(RpglemaMigrationSuggestionDO value) {
            return new Migration(value.getId(), value.getSuggestionNo(), value.getSourceType(), value.getSourceId(),
                    value.getSourceName(), value.getTargetLayer(), value.getTargetPackage(), value.getTargetClassName(),
                    value.getTargetMethodName(), value.getSuggestionContent(), value.getCodeSnippet(), value.getRiskNote(),
                    value.getConfidence(), value.getConfirmStatus(), value.getManualRemark());
        }
    }

    public record TestCase(Long id, String caseNo, String caseName, String caseType, Long relatedProgramId,
                           Long relatedRuleId, Long relatedRiskId, Long relatedMigrationId, String priority,
                           String testObjective, String precondition, String testSteps, String expectedResult,
                           String inputData, String sourceBasis, String confidence, String confirmStatus, String manualRemark) {
        public static TestCase of(RpglemaTestSuggestionDO value) {
            return new TestCase(value.getId(), value.getCaseNo(), value.getCaseName(), value.getCaseType(),
                    value.getRelatedProgramId(), value.getRelatedRuleId(), value.getRelatedRiskId(),
                    value.getRelatedMigrationId(), value.getPriority(), value.getTestObjective(), value.getPrecondition(),
                    value.getTestSteps(), value.getExpectedResult(), value.getInputData(), value.getSourceBasis(),
                    value.getConfidence(), value.getConfirmStatus(), value.getManualRemark());
        }
    }

    public record Stage(Long id, Integer stageNo, String stageName, String stageGoal, String stageStatus,
                        String priority, String expectedOutput, String acceptanceCriteria, String confirmStatus,
                        String manualRemark) {
        public static Stage of(RpglemaRoadmapStageDO value) {
            return new Stage(value.getId(), value.getStageNo(), value.getStageName(), value.getStageGoal(),
                    value.getStageStatus(), value.getPriority(), value.getExpectedOutput(),
                    value.getAcceptanceCriteria(), value.getConfirmStatus(), value.getManualRemark());
        }
    }

    public record Item(Long id, Long stageId, String itemNo, String itemType, String itemCategory,
                       Long itemRefId, String itemName, String itemDescription, String priority, String reason,
                       String manualRemark) {
        public static Item of(RpglemaRoadmapItemDO value) {
            return new Item(value.getId(), value.getStageId(), value.getItemNo(), value.getItemType(),
                    value.getItemCategory(), value.getItemRefId(), value.getItemName(), value.getItemDescription(),
                    value.getPriority(), value.getReason(), value.getManualRemark());
        }
    }
}
