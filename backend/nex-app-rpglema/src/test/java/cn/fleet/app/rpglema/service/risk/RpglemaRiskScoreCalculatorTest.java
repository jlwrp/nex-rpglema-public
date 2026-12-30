package cn.fleet.app.rpglema.service.risk;

import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskDecisionDO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RpglemaRiskScoreCalculatorTest {
    @Test
    void appliesFrozenWeightsManualLevelAndTerminalExclusions() {
        var critical = risk(1L, "CRITICAL"); var high = risk(2L, "HIGH");
        var medium = risk(3L, "MEDIUM"); var low = risk(4L, "LOW");
        var ignored = decision(2L, "IGNORED", null); var resolved = decision(3L, "RESOLVED", "CRITICAL");
        var adjusted = decision(4L, "CONFIRMED", "HIGH");
        assertEquals(new BigDecimal("30.00"), RpglemaRiskScoreCalculator.calculate(
                List.of(critical, high, medium, low), List.of(ignored, resolved, adjusted)));
    }

    @Test
    void capsScoreAtOneHundred() {
        assertEquals(new BigDecimal("100.00"), RpglemaRiskScoreCalculator.calculate(
                java.util.stream.LongStream.rangeClosed(1, 6).mapToObj(id -> risk(id, "CRITICAL")).toList(), List.of()));
    }
    private static RpglemaRiskCandidateDO risk(Long id, String level) { var item = new RpglemaRiskCandidateDO(); item.setId(id); item.setRiskLevel(level); return item; }
    private static RpglemaRiskDecisionDO decision(Long id, String status, String level) { var item = new RpglemaRiskDecisionDO(); item.setCandidateId(id); item.setDecisionStatus(status); item.setManualLevel(level); return item; }
}
