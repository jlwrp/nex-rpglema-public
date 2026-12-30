package cn.fleet.app.rpglema.service.graph;

import cn.fleet.app.rpglema.controller.admin.graph.vo.RpglemaGraphReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCallRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFieldModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaCallRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaDbFileRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaFileAccessRelationMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RpglemaGraphQueryServiceTest {
    @Mock RpglemaProjectService projectService; @Mock RpglemaAnalysisTaskMapper taskMapper;
    @Mock RpglemaProgramModelMapper programMapper; @Mock RpglemaDbFileModelMapper dbFileMapper;
    @Mock RpglemaDbFieldModelMapper dbFieldMapper; @Mock RpglemaLineageEvidenceMapper lineageMapper;
    @Mock RpglemaCallRelationMapper callMapper; @Mock RpglemaFileAccessRelationMapper accessMapper;
    @Mock RpglemaDbFileRelationMapper dbRelationMapper;
    RpglemaGraphQueryService service;

    @BeforeEach void setUp() {
        service = new RpglemaGraphQueryService();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
        ReflectionTestUtils.setField(service, "callMapper", callMapper);
        ReflectionTestUtils.setField(service, "accessMapper", accessMapper);
        ReflectionTestUtils.setField(service, "dbRelationMapper", dbRelationMapper);
        ReflectionTestUtils.setField(service, "lineageMapper", lineageMapper);
        var task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L); when(taskMapper.selectById(7L)).thenReturn(task);
        when(dbRelationMapper.selectListByTaskId(7L)).thenReturn(List.of());
        when(dbFieldMapper.selectListByTaskId(7L)).thenReturn(List.of());
        when(lineageMapper.selectListByTaskId(7L)).thenReturn(List.of());
    }

    @Test void preservesUnresolvedTargetsAsExplicitBoundedUnknownNodes() {
        var first = program(11L, "ORDERFLOW"); var second = program(12L, "AUDIT");
        var file = new RpglemaDbFileModelDO(); file.setId(21L); file.setProjectId(8L); file.setObjectName("ORDERS"); file.setObjectType("PF");
        when(programMapper.selectListByTaskId(7L)).thenReturn(List.of(first, second));
        when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of(file));
        var call = new RpglemaCallRelationDO(); call.setId(31L); call.setProjectId(8L); call.setCallerProgramId(11L);
        call.setTargetProgramId(12L); call.setCallName("AUDIT"); call.setResolutionStatus("RESOLVED");
        var unknown = new RpglemaCallRelationDO(); unknown.setId(32L); unknown.setProjectId(8L); unknown.setCallerProgramId(11L);
        unknown.setCallName("DYNAMIC"); unknown.setResolutionStatus("UNRESOLVED");
        when(callMapper.selectListByTaskId(7L)).thenReturn(List.of(call, unknown));
        var access = new RpglemaFileAccessRelationDO(); access.setId(41L); access.setProjectId(8L);
        access.setCallerProgramId(12L); access.setTargetDbFileId(21L); access.setOperation("UPDATE"); access.setResolutionStatus("RESOLVED");
        when(accessMapper.selectListByTaskId(7L)).thenReturn(List.of(access));
        var request = new RpglemaGraphReqVO(); request.setTaskId(7L); request.setRootType("PROGRAM"); request.setRootId(11L);
        request.setDepth(2); request.setNodeLimit(10);

        var result = service.query(8L, request, 9L);
        assertEquals(List.of("PROGRAM:11", "PROGRAM:12", "UNKNOWN:CALL:32", "DB_FILE:21"),
                result.nodes().stream().map(n -> n.key()).toList());
        assertEquals(3, result.edges().size()); assertFalse(result.truncated());
        var unknownNode = result.nodes().stream().filter(node -> node.key().equals("UNKNOWN:CALL:32")).findFirst().orElseThrow();
        assertEquals("UNKNOWN", unknownNode.type()); assertNull(unknownNode.objectId());
        assertEquals("DYNAMIC", unknownNode.name()); assertEquals("UNRESOLVED", unknownNode.subtype());
        var unknownEdge = result.edges().stream().filter(edge -> edge.label().equals("DYNAMIC")).findFirst().orElseThrow();
        assertEquals("PROGRAM:11", unknownEdge.source()); assertEquals("UNKNOWN:CALL:32", unknownEdge.target());
        assertEquals("UNRESOLVED", unknownEdge.resolutionStatus());

        request.setGraphType("CALL"); request.setDirection("REVERSE"); request.setRootId(12L); request.setDepth(1);
        var reverse = service.query(8L, request, 9L);
        assertEquals(List.of("PROGRAM:12", "PROGRAM:11"), reverse.nodes().stream().map(n -> n.key()).toList());
        assertEquals(1, reverse.edges().size()); assertEquals("CALL", reverse.edges().get(0).type());
    }

    private static RpglemaProgramModelDO program(Long id, String name) {
        var item = new RpglemaProgramModelDO(); item.setId(id); item.setProjectId(8L); item.setProgramName(name); item.setProgramType("RPGLE"); return item;
    }
}
