package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaCopyContextTest {
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();
    private RpglemaCopyContext.Source input(long id,String name,String path,String content) {
        var file=new RpglemaSourceFileDO();file.setId(id);file.setProjectId(9L);file.setUploadBatchId(10L);
        file.setMemberName(name);file.setFileName(name+".RPGLE");file.setRelativePath(path);
        file.setChecksum(RpglemaCopyContext.hash(content.getBytes(StandardCharsets.UTF_8)));
        var parsed=parser.parse("RPGLE",name,content,1000);parsed.setSourceRelativePath(path);
        return new RpglemaCopyContext.Source(file,content,parsed);
    }
    private RpglemaLightParseResult enhance(RpglemaCopyContext.Source root,List<RpglemaCopyContext.Source> sources,long bytes) {
        var context=new RpglemaCopyContext(sources.stream().map(RpglemaCopyContext.Source::file).toList(),
                file->sources.stream().filter(s->s.file().getId().equals(file.getId())).findFirst().orElse(null),parser,1000,bytes);
        var parsed=parser.parse("RPGLE",root.parsed().getObjectName(),root.content(),1000);
        parsed.setSourceRelativePath(root.file().getRelativePath());context.enhance(root.file(),parsed,root.content());return parsed;
    }
    @Test void typedCopySeparatesDeclarationsAndCodeAndCompletesOnlyRootProgram() {
        var root=input(1,"MAIN","PGMSRC/MAIN.RPGLE","     D/COPY ARG\n     C                   EXSR      @EXIT\n     C/COPY EXIT");
        var declarations=input(2,"ARG","QRPGLESRC/ARG.RPGLE","     DVALUE            S             10A");
        var other=input(3,"ARG","MODSRC/ARG.RPGLE","     C                   RETURN");
        var exit=input(4,"EXIT","QRPGLESRC/EXIT.RPGLE","     C     @EXIT         BEGSR\n     C                   RETURN\n     C                   ENDSR");
        var result=enhance(root,List.of(root,declarations,other,exit),10000);
        assertTrue(result.isProgramModelEligible());assertEquals("COPY_CLOSURE_RETURN_COMPLETION",result.getModelEvidence());
        assertEquals(3,result.getLineCount());assertEquals(2,result.getCopyReferences().size());
        assertEquals(2L,result.getCopyClosure().getMembers().getFirst().getSourceId());
        assertEquals(declarations.file().getChecksum(),result.getCopyClosure().getMembers().getFirst().getSourceChecksum());
        assertEquals(5,result.getCopyClosure().getExpandedLineCount());
        assertEquals(2,result.getCopyClosure().getSegments().get(1).getSourceStartLine());
        assertFalse(exit.parsed().isProgramModelEligible());
    }
    @Test void equalDeclarationCandidatesAndMissingMembersDoNotUpgrade() {
        var root=input(1,"MAIN","MAIN.RPGLE","     D/COPY ARG\n     C                   EXSR      EXIT");
        var one=input(2,"ARG","ONE/ARG.RPGLE","     DVALUE            S             10A");
        var two=input(3,"ARG","TWO/ARG.RPGLE","     DVALUE            S             10A");
        var ambiguous=enhance(root,List.of(root,one,two),10000);
        assertFalse(ambiguous.isProgramModelEligible());assertEquals("COPY_TARGET_AMBIGUOUS",ambiguous.getDiagnostics().getFirst().getCode());
        var missing=enhance(root,List.of(root),10000);
        assertEquals("COPY_TARGET_MISSING",missing.getDiagnostics().getFirst().getCode());assertNull(missing.getCopyClosure());
    }
    @Test void declarationOnlyCopyWrapperRetainsItsContextAndVerifiesNestedMembers() {
        var root=input(1,"MAIN","MAIN.RPGLE","     D/COPY WRAPPER\nEXSR EXIT");
        var wrapper=input(2,"WRAPPER","QRPGLESRC/WRAPPER.RPGLE","     D/COPY ARG");
        var leaf=input(3,"ARG","QRPGLESRC/ARG.RPGLE","LCXM D VALUE                      1A");
        var result=enhance(root,List.of(root,wrapper,leaf),10000);
        assertNotNull(result.getCopyClosure());assertEquals(2,result.getCopyClosure().getMembers().size());
        assertFalse(result.isProgramModelEligible());
        assertEquals("COPY_TARGET_MISSING",enhance(root,List.of(root,wrapper),10000).getDiagnostics().getFirst().getCode());
    }
    @Test void cyclesAndExpansionLimitsRemainExplicit() {
        var root=input(1,"MAIN","MAIN.RPGLE","/COPY OTHER\nEXSR EXIT");
        var other=input(2,"OTHER","OTHER.RPGLE","/COPY MAIN");
        assertEquals("COPY_CYCLE",enhance(root,List.of(root,other),10000).getDiagnostics().getFirst().getCode());
        var leaf=input(2,"OTHER","OTHER.RPGLE","     C     EXIT          BEGSR\n     C                   RETURN\n     C                   ENDSR");
        assertEquals("COPY_CLOSURE_LIMIT",enhance(root,List.of(root,leaf),5).getDiagnostics().getFirst().getCode());
    }
    @Test void conditionalCopiesAndForeignProjectInputsCannotSupplyCompleteness() {
        var root=input(1,"MAIN","MAIN.RPGLE","/COPY ONE/EXIT\nEXSR EXIT");
        var exit=input(2,"EXIT","ONE/EXIT.RPGLE","/IF DEFINED(FLAG)\nRETURN\n/ENDIF");
        assertEquals("COPY_CONDITIONAL_UNKNOWN",enhance(root,List.of(root,exit),10000).getDiagnostics().getFirst().getCode());
        exit.file().setProjectId(8L);
        assertEquals("COPY_TARGET_MISSING",enhance(root,List.of(root,exit),10000).getDiagnostics().getFirst().getCode());
    }
    @Test void qualifiedNamesDoNotFallBackToSameMemberInDifferentSourceFile() {
        var root=input(1,"MAIN","MAIN.RPGLE","     D/COPY ONE,ARG\nEXSR EXIT");
        var wrong=input(2,"ARG","TWO/ARG.RPGLE","     DVALUE            S             10A");
        assertEquals("COPY_TARGET_MISSING",enhance(root,List.of(root,wrong),10000).getDiagnostics().getFirst().getCode());
        var right=input(3,"ARG","ONE/ARG.RPGLE",wrong.content());
        assertNotNull(enhance(root,List.of(root,wrong,right),10000).getCopyClosure());
    }
    @Test void declarationRootDoesNotBecomeProgramThroughSubroutineCopy() {
        var root=input(1,"DATA","DATA.RPGLE","     DVALUE            S             10A\n     C/COPY EXIT");
        var exit=input(2,"EXIT","EXIT.RPGLE","     C     EXIT          BEGSR\n     C                   RETURN\n     C                   ENDSR");
        assertFalse(enhance(root,List.of(root,exit),10000).isProgramModelEligible());
    }
    @Test void closureProofRejectsChangedMemberHashAndForeignTask() {
        var root=input(1,"MAIN","MAIN.RPGLE","     C                   EXSR      EXIT\n     C/COPY EXIT");
        var exit=input(2,"EXIT","EXIT.RPGLE","     C     EXIT          BEGSR\n     C                   RETURN\n     C                   ENDSR");
        var result=enhance(root,List.of(root,exit),10000);
        var row=snapshot(root,result);var dependency=snapshot(exit,exit.parsed());
        assertTrue(new RpglemaCopyContext.ProofValidator(List.of(row,dependency)).valid(row));
        dependency.setSourceChecksum("a".repeat(64));
        assertFalse(new RpglemaCopyContext.ProofValidator(List.of(row,dependency)).valid(row));
        dependency.setSourceChecksum(exit.file().getChecksum());dependency.setTaskId(42L);
        assertFalse(new RpglemaCopyContext.ProofValidator(List.of(row,dependency)).valid(row));
    }
    @Test void copiedPrototypeBindsExpressionUsingOriginalMemberLineAndPath() {
        var root=input(1,"MAIN","MAIN.RPGLE","**free\n/copy ARG\np = CopyBuffer(p:q:len);\nreturn;");
        var declaration=input(2,"ARG","ARG.RPGLE","**free\ndcl-pr CopyBuffer pointer extproc('memcpy');\nend-pr;");
        var result=enhance(root,List.of(root,declaration),10000);
        assertEquals(1,result.getCalls().size());assertEquals("memcpy",result.getCalls().getFirst().getExternalName());
        assertEquals("ARG.RPGLE",result.getCalls().getFirst().getPrototypeSourcePath());
        assertEquals(2,result.getCalls().getFirst().getPrototypeLine());assertEquals(3,result.getCalls().getFirst().getLine());
    }
    private RpglemaSourceParseResultDO snapshot(RpglemaCopyContext.Source source,RpglemaLightParseResult parsed) {
        var row=new RpglemaSourceParseResultDO();row.setId(source.file().getId());row.setSourceFileId(source.file().getId());
        row.setProjectId(9L);row.setTaskId(41L);row.setParseStatus("SUCCESS");row.setParserVersion(parsed.getParserVersion());
        row.setObjectName(parsed.getObjectName());row.setObjectType(parsed.getObjectType());row.setSourceChecksum(source.file().getChecksum());
        row.setResultJson(JsonUtils.toJsonString(parsed));row.setResultDigest(RpglemaParserSnapshots.digest(row.getResultJson()));return row;
    }
}
