package cn.fleet.app.rpglema.service.risk;

import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskDecisionDO;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class RpglemaRiskScoreCalculator {
    private RpglemaRiskScoreCalculator() {}
    public static BigDecimal calculate(List<RpglemaRiskCandidateDO> candidates, List<RpglemaRiskDecisionDO> decisions) {
        Map<Long, RpglemaRiskDecisionDO> byCandidate = decisions.stream()
                .collect(Collectors.toMap(RpglemaRiskDecisionDO::getCandidateId, Function.identity()));
        int score = candidates.stream().mapToInt(item -> {
            RpglemaRiskDecisionDO decision = byCandidate.get(item.getId());
            if (decision != null && ("IGNORED".equals(decision.getDecisionStatus()) || "RESOLVED".equals(decision.getDecisionStatus()))) return 0;
            String level = decision != null && decision.getManualLevel() != null ? decision.getManualLevel() : item.getRiskLevel();
            return switch (level) { case "CRITICAL" -> 20; case "HIGH" -> 10; case "MEDIUM" -> 4; default -> 1; };
        }).sum();
        return BigDecimal.valueOf(Math.min(100, score)).setScale(2);
    }
}
