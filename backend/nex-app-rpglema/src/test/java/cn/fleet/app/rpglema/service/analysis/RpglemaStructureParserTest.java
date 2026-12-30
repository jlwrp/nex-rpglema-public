package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaStructureParserTest {
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();
    private static String record(String name, String keywords) {
        return String.format("%-16sR %-10s%16s%s", "     A", name, "", keywords);
    }
    private static String field(String name, String length, String type, String scale, String usage, String keywords) {
        char[] line = " ".repeat(120).toCharArray(); line[5] = 'A';
        put(line, 18, 10, name); put(line, 29, 5, length); put(line, 34, 1, type);
        put(line, 35, 2, scale); put(line, 37, 1, usage); put(line, 44, keywords.length(), keywords);
        return new String(line);
    }
    private static void put(char[] line, int start, int width, String text) {
        for (int i=0; i<width; i++) line[start+i] = i<text.length()?text.charAt(i):' ';
    }
    @Test void deviceTypesHaveDedicatedStructureAndNoDatabaseFacts() {
        for (String type : new String[]{"DDS_DSPF", "DDS_PRTF"}) {
            var result = parser.parse(type, "SAMPLE", record("SCREEN", "TEXT('示例格式')") + "\n"
                    + field("AMOUNT", "9", "S", "2", "B", "TEXT('金额')"), 100);
            assertEquals("STRUCTURE_ONLY", result.getAnalysisScope());
            assertEquals("OTHER", result.getModelRole());
            assertFalse(result.isProgramModelEligible());
            assertTrue(result.getFields().isEmpty());
            assertTrue(result.getRecordFormats().isEmpty());
            assertEquals(1, result.getStructureFacts().getRecords().size());
            var f = result.getStructureFacts().getFields().getFirst();
            assertEquals("SCREEN", f.getRecordFormat()); assertEquals("AMOUNT", f.getName());
            assertEquals(9, f.getLength()); assertEquals(2, f.getScale()); assertEquals("B", f.getUsage());
            assertEquals("金额", f.getDescription()); assertEquals(0, result.getDiagnosticCount());
        }
    }
    @Test void referencedFieldsDoNotInventLengthsOrTypes() {
        var result = parser.parse("DDS_DSPF", "SAMPLE", record("SCREEN", "")+"\n"
                +field("CODE", "", "", "", "I", "REFFLD(CODE SAMPLE/PF)"),100);
        var f = result.getStructureFacts().getFields().getFirst();
        assertNull(f.getLength()); assertNull(f.getDataType()); assertEquals("I", f.getUsage());
        assertEquals("CODE SAMPLE/PF",f.getReference());
    }
    @Test void deviceCommentsDoNotCreateRecordsAndSameFieldInDifferentRecordsIsValid() {
        var result=parser.parse("DDS_PRTF","SAMPLE","     A*         R PHANTOM\n"+record("FIRST","")+"\n"
                +field("CODE","5","A","","O","")+"\n"+record("SECOND","")+"\n"+field("CODE","5","A","","O",""),100);
        assertEquals(2,result.getStructureFacts().getRecords().size());
        assertEquals(2,result.getStructureFacts().getFields().size());
        assertEquals(0,result.getDiagnosticCount());
    }
    @Test void duplicateNamesAndUnknownFormsRemainDiagnostics() {
        var result=parser.parse("DDS_DSPF","SAMPLE",record("SAMPLE","")+"\n"+field("CODE","5","A","","I","")+"\n"
                +field("CODE","5","A","","I","")+"\nUNKNOWN",100);
        assertTrue(result.getDiagnostics().stream().anyMatch(d->d.getCode().equals("DEVICE_FIELD_DUPLICATE")));
        assertTrue(result.getDiagnostics().stream().anyMatch(d->d.getCode().equals("DEVICE_SOURCE_FORM_UNSUPPORTED")));
    }
    @Test void binderPreservesCaseAndDistinguishesCurrentAndPrevious() {
        var result=parser.parse("BND","BINDER","STRPGMEXP PGMLVL(*CURRENT) SIGNATURE('v1')\n"
                +"EXPORT SYMBOL('MixedCase')\nENDPGMEXP\n"
                +"STRPGMEXP PGMLVL(*PRV) SIGNATURE('v0')\nEXPORT SYMBOL('OldName')\nENDPGMEXP",100);
        assertEquals(0,result.getDiagnosticCount());
        assertEquals("STRUCTURE_ONLY",result.getAnalysisScope()); assertFalse(result.isProgramModelEligible());
        assertTrue(result.getProcedures().isEmpty()); assertTrue(result.getCalls().isEmpty());
        var exports=result.getStructureFacts().getBindings().stream().filter(b->"EXPORT".equals(b.getKind())).toList();
        assertEquals("MixedCase",exports.getFirst().getValue()); assertEquals("*PRV",exports.get(1).getLevel());
    }
    @Test void binderCommentsAndContinuationAreBoundedAndNotExecuted() {
        var result=parser.parse("BND","BINDER","/* EXPORT SYMBOL('NotReal') */\nSTRPGMEXP +\n"
                +"PGMLVL(*CURRENT)\nEXPORT SYMBOL('Real') /* comment */\nENDPGMEXP",100);
        assertEquals(0,result.getDiagnosticCount());
        assertEquals(1,result.getStructureFacts().getBindings().stream().filter(b->"EXPORT".equals(b.getKind())).count());
    }
    @Test void incompleteBinderAndUnknownCommandsCannotLookComplete() {
        var r=parser.parse("BND","BINDER","STRPGMEXP\nSOME_COMMAND\nEXPORT SYMBOL('A')",100);
        assertTrue(r.getDiagnostics().stream().anyMatch(d->d.getCode().equals("BINDER_UNTERMINATED")));
        assertTrue(r.getDiagnostics().stream().anyMatch(d->d.getCode().equals("BINDER_COMMAND_UNSUPPORTED")));
        assertTrue(parser.parse("BND","EMPTY","/* empty */",100).getDiagnosticCount()>0);
    }
    @Test void factLimitStillAppliesToStructures() {
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class,
                ()->parser.parse("BND","BINDER","STRPGMEXP\nEXPORT SYMBOL('A')\nENDPGMEXP",1));
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class,
                ()->parser.parse("DDS_DSPF","SCREEN",record("SAMPLE","")+"\n"+field("CODE","5","A","","I",""),1));
    }
    @Test void labeledEndsrClosesOnlyOpcodeColumnAndCommentsDoNotClose() {
        var r=parser.parse("RPGLE","PROGRAM","     C                   EXSR      WORK\n"
                +"     C                   RETURN\n"
                +"     C     WORK          BEGSR\n"
                +"     C*    BAD           ENDSR\n"
                +"     C     TAG1          ENDSR",100);
        assertEquals(1,r.getSubroutines().size());
        assertEquals(5,r.getSubroutines().getFirst().getEndLine());
        assertFalse(r.getDiagnostics().stream().anyMatch(d->d.getCode().startsWith("SUBROUTINE_")));
        var bad=parser.parse("RPGLE","PROGRAM","     C                   RETURN\n     C     WORK          BEGSR",100);
        assertTrue(bad.getDiagnostics().stream().anyMatch(d->d.getCode().equals("SUBROUTINE_END_MISSING")));
    }
    @Test void binderParametersInsideQuotedSignatureAreNotInterpretedAsParameters() {
        var r=parser.parse("BND","BINDER","STRPGMEXP SIGNATURE('PGMLVL(*PRV)')\nEXPORT SYMBOL('MixedCase')\nENDPGMEXP",100);
        assertEquals(0,r.getDiagnosticCount());
        assertNull(r.getStructureFacts().getBindings().getFirst().getLevel());
        var malformed=parser.parse("BND","BINDER","STRPGMEXP\nEXPORT SYMBOL('A') EXTRA('B')\nENDPGMEXP",100);
        assertTrue(malformed.getDiagnostics().stream().anyMatch(d->"BINDER_ARGUMENT_UNSUPPORTED".equals(d.getCode())));
    }

}
