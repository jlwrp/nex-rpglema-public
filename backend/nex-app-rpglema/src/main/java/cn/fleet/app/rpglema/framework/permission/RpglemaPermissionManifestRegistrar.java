package cn.fleet.app.rpglema.framework.permission;

import cn.fleet.module.system.api.permission.ApplicationPermissionManifestApi;
import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestItemReqDTO;
import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestItemTypeEnum;
import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestRegisterReqDTO;
import jakarta.annotation.Resource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Idempotently registers RPGLE-MA-owned menu and project permissions through the public platform API. */
@Component
public class RpglemaPermissionManifestRegistrar implements ApplicationRunner {

    @Resource
    private ApplicationPermissionManifestApi manifestApi;

    @Override
    public void run(ApplicationArguments args) {
        manifestApi.registerManifest(buildManifest());
    }

    public ApplicationPermissionManifestRegisterReqDTO buildManifest() {
        List<ApplicationPermissionManifestItemReqDTO> items = new ArrayList<>();
        items.add(new ApplicationPermissionManifestItemReqDTO()
                .setStableKey("root").setName("RPGLE-MA")
                .setType(ApplicationPermissionManifestItemTypeEnum.DIRECTORY).setSort(80)
                .setPath("/rpglema").setIcon("ep:cpu")
                .setVisible(true).setKeepAlive(true).setAlwaysShow(true));
        items.add(new ApplicationPermissionManifestItemReqDTO()
                .setStableKey("projects").setParentStableKey("root").setName("项目管理")
                .setType(ApplicationPermissionManifestItemTypeEnum.MENU).setSort(1)
                .setPath("projects").setIcon("ep:folder")
                .setComponent("rpglema/project/index").setComponentName("RpglemaProject")
                .setPermission("rpglema:project:query")
                .setVisible(true).setKeepAlive(true).setAlwaysShow(false));
        addButton(items, "project-create", "创建项目", "rpglema:project:create", 1);
        addButton(items, "project-update", "更新项目", "rpglema:project:update", 2);
        addButton(items, "project-delete", "删除项目", "rpglema:project:delete", 3);
        addButton(items, "project-admin", "跨项目管理", "rpglema:project:admin", 4);
        addButton(items, "project-member-manage", "管理项目成员", "rpglema:project-member:manage", 5);
        addButton(items, "source-query", "查看源码", "rpglema:source:query", 6);
        addButton(items, "source-upload", "上传源码", "rpglema:source:upload", 7);
        addButton(items, "source-update", "修正源码", "rpglema:source:update", 8);
        addButton(items, "analysis-query", "查看分析任务", "rpglema:analysis:query", 9);
        addButton(items, "analysis-run", "执行分析任务", "rpglema:analysis:run", 10);
        addButton(items, "model-query", "查看程序与数据库模型", "rpglema:model:query", 11);
        addButton(items, "relation-query", "查看源码关系", "rpglema:relation:query", 12);
        addButton(items, "report-generate", "生成报告", "rpglema:report:generate", 13);
        addButton(items, "report-query", "查看报告", "rpglema:report:query", 14);
        addButton(items, "report-export", "导出报告", "rpglema:report:export", 15);
        addButton(items, "rule-query", "查看业务规则", "rpglema:rule:query", 16);
        addButton(items, "rule-confirm", "确认业务规则", "rpglema:rule:confirm", 17);
        addButton(items, "risk-query", "查看风险评估", "rpglema:risk:query", 18);
        addButton(items, "risk-handle", "处置风险", "rpglema:risk:handle", 19);
        addButton(items, "migration-query", "查看迁移建议", "rpglema:migration:query", 20);
        addButton(items, "migration-manage", "管理迁移建议", "rpglema:migration:manage", 21);
        addButton(items, "test-query", "查看测试建议", "rpglema:test:query", 22);
        addButton(items, "test-manage", "管理测试建议", "rpglema:test:manage", 23);
        addButton(items, "roadmap-query", "查看迁移路线图", "rpglema:roadmap:query", 24);
        addButton(items, "roadmap-manage", "管理迁移路线图", "rpglema:roadmap:manage", 25);
        addButton(items, "tag-query", "查看对象标签", "rpglema:tag:query", 26);
        addButton(items, "tag-manage", "管理对象标签", "rpglema:tag:manage", 27);
        addButton(items, "graph-query", "查看依赖图谱", "rpglema:graph:query", 28);
        addButton(items, "overview-query", "查看迁移概览", "rpglema:overview:query", 29);
        addButton(items, "ai-query", "查看 AI 建议", "rpglema:ai:query", 30);
        addButton(items, "ai-generate", "生成 AI 建议", "rpglema:ai:generate", 31);
        addButton(items, "ai-confirm", "确认 AI 建议", "rpglema:ai:confirm", 32);
        addButton(items, "model-maintain", "维护字段说明", "rpglema:model:maintain", 33);
        return new ApplicationPermissionManifestRegisterReqDTO().setApplicationCode("rpglema").setItems(items);
    }

    private void addButton(List<ApplicationPermissionManifestItemReqDTO> items, String stableKey, String name,
                           String permission, int sort) {
        items.add(new ApplicationPermissionManifestItemReqDTO()
                .setStableKey(stableKey).setParentStableKey("projects").setName(name)
                .setType(ApplicationPermissionManifestItemTypeEnum.BUTTON).setSort(sort)
                .setPermission(permission).setVisible(false).setKeepAlive(false).setAlwaysShow(false));
    }

}
