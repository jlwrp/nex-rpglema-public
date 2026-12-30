package cn.fleet.app.rpglema.controller.admin;

import cn.fleet.app.rpglema.controller.admin.analysis.RpglemaAnalysisTaskController;
import cn.fleet.app.rpglema.controller.admin.model.RpglemaModelController;
import cn.fleet.app.rpglema.controller.admin.relation.RpglemaRelationController;
import cn.fleet.app.rpglema.controller.admin.report.RpglemaReportController;
import cn.fleet.app.rpglema.controller.admin.rule.RpglemaBusinessRuleController;
import cn.fleet.app.rpglema.controller.admin.risk.RpglemaRiskController;
import cn.fleet.app.rpglema.controller.admin.ai.RpglemaAiGenerationController;
import cn.fleet.app.rpglema.controller.admin.graph.RpglemaGraphController;
import cn.fleet.app.rpglema.controller.admin.overview.RpglemaOverviewController;
import cn.fleet.app.rpglema.controller.admin.planning.RpglemaPlanningController;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;

class ControllerParameterBindingTest {

    @Test
    void controllerPathAndRequestParametersDeclareExplicitNames() {
        List.of(RpglemaAnalysisTaskController.class, RpglemaModelController.class, cn.fleet.app.rpglema.controller.admin.model.RpglemaProgramWorkbenchController.class,
                        RpglemaRelationController.class, cn.fleet.app.rpglema.controller.admin.relation.RpglemaDependencyController.class, RpglemaReportController.class,
                        RpglemaBusinessRuleController.class, RpglemaRiskController.class,
                        RpglemaAiGenerationController.class, RpglemaGraphController.class,
                        RpglemaOverviewController.class, RpglemaPlanningController.class)
                .forEach(ControllerParameterBindingTest::assertExplicitParameterNames);
    }

    private static void assertExplicitParameterNames(Class<?> controllerType) {
        for (Method method : controllerType.getDeclaredMethods()) {
            for (Parameter parameter : method.getParameters()) {
                PathVariable pathVariable = parameter.getAnnotation(PathVariable.class);
                if (pathVariable != null) {
                    assertFalse(pathVariable.value().isBlank() && pathVariable.name().isBlank(),
                            () -> controllerType.getSimpleName() + "." + method.getName()
                                    + " has an unnamed @PathVariable");
                }
                RequestParam requestParam = parameter.getAnnotation(RequestParam.class);
                if (requestParam != null) {
                    assertFalse(requestParam.value().isBlank() && requestParam.name().isBlank(),
                            () -> controllerType.getSimpleName() + "." + method.getName()
                                    + " has an unnamed @RequestParam");
                }
            }
        }
    }
}
