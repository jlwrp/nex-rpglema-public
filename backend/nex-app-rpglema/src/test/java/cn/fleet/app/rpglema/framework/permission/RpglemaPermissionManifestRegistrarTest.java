package cn.fleet.app.rpglema.framework.permission;

import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestItemReqDTO;
import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestItemTypeEnum;
import cn.fleet.module.system.api.permission.dto.ApplicationPermissionManifestRegisterReqDTO;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RpglemaPermissionManifestRegistrarTest {

    @Test
    void manifestExposesStableProjectRouteAndKeepsButtonsHidden() {
        ApplicationPermissionManifestRegisterReqDTO manifest =
                new RpglemaPermissionManifestRegistrar().buildManifest();

        assertEquals("rpglema", manifest.getApplicationCode());
        assertEquals(35, manifest.getItems().size());
        ApplicationPermissionManifestItemReqDTO root = manifest.getItems().get(0);
        assertEquals(ApplicationPermissionManifestItemTypeEnum.DIRECTORY, root.getType());
        assertEquals("/rpglema", root.getPath());
        assertTrue(root.getVisible());
        ApplicationPermissionManifestItemReqDTO projects = manifest.getItems().get(1);
        assertEquals(ApplicationPermissionManifestItemTypeEnum.MENU, projects.getType());
        assertEquals("projects", projects.getPath());
        assertTrue(projects.getVisible());
        assertTrue(manifest.getItems().stream()
                .filter(item -> item.getType() == ApplicationPermissionManifestItemTypeEnum.BUTTON)
                .noneMatch(ApplicationPermissionManifestItemReqDTO::getVisible));
        Set<String> permissions = manifest.getItems().stream()
                .map(ApplicationPermissionManifestItemReqDTO::getPermission)
                .filter(permission -> permission != null)
                .collect(Collectors.toSet());
        assertEquals(Set.of("rpglema:project:query", "rpglema:project:create", "rpglema:project:update",
                "rpglema:project:delete", "rpglema:project:admin", "rpglema:project-member:manage",
                "rpglema:source:query", "rpglema:source:upload", "rpglema:source:update",
                "rpglema:analysis:query", "rpglema:analysis:run", "rpglema:model:query", "rpglema:model:maintain",
                "rpglema:relation:query", "rpglema:report:generate", "rpglema:report:query",
                "rpglema:report:export", "rpglema:rule:query", "rpglema:rule:confirm",
                "rpglema:risk:query", "rpglema:risk:handle", "rpglema:migration:query",
                "rpglema:migration:manage", "rpglema:test:query", "rpglema:test:manage",
                "rpglema:roadmap:query", "rpglema:roadmap:manage", "rpglema:tag:query",
                "rpglema:tag:manage", "rpglema:graph:query", "rpglema:overview:query",
                "rpglema:ai:query", "rpglema:ai:generate", "rpglema:ai:confirm"), permissions);
        assertTrue(manifest.getItems().stream().allMatch(item -> item.getStableKey().matches("[a-z0-9.-]+")));
    }

}
