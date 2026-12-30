package cn.fleet.app.rpglema.service.lineage;
import cn.fleet.app.rpglema.controller.admin.lineage.vo.RpglemaLineagePageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.framework.common.pojo.PageParam;
import cn.fleet.framework.common.pojo.PageResult;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RpglemaLineageEvidenceMapperTest {
    @Test void literalNameSearchIsGroupedAndPageDoesNotSelectSourceText() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "lineage-test"),
                RpglemaLineageEvidenceDO.class);
        RpglemaLineageEvidenceMapper mapper = mock(RpglemaLineageEvidenceMapper.class, CALLS_REAL_METHODS);
        doAnswer(invocation -> {
            LambdaQueryWrapper<RpglemaLineageEvidenceDO> query = invocation.getArgument(1);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("project_id =")); assertTrue(sql.contains("task_id ="));
            assertTrue(sql.contains("(source_name LIKE")); assertTrue(sql.contains("OR target_name LIKE"));
            assertTrue(query.getParamNameValuePairs().containsValue("%\\%\\_%"));
            assertFalse(query.getSqlSelect().contains("statement_text"));
            assertFalse(query.getSqlSelect().contains("expression_text"));
            assertTrue(sql.contains("ORDER BY semantic_snapshot_id ASC,fact_ordinal ASC,id ASC"));
            return PageResult.empty();
        }).when(mapper).selectPage(any(PageParam.class), any(Wrapper.class));
        var request = new RpglemaLineagePageReqVO(); request.setTaskId(41L); request.setName("%_");
        mapper.selectEvidencePage(9L, request);
    }
}
