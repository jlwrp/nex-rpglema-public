package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in local proof. Only shape/count diagnostics leave this process; real source text is never printed. */
class RpglemaNativeStructureProofTest {
    @Test void localSourcesProduceBoundedStructureWithoutChangingInputs() throws Exception {
        String input=System.getProperty("rpglema.nativeSourceRoot");
        Assumptions.assumeTrue(input!=null,"Native source proof requires an explicit local root");
        Path root=Path.of(input).toAbsolutePath().normalize();
        var parser=new RpglemaLightSourceParser();List<Map<String,Object>> results=new ArrayList<>();
        String[] files={"CISDDSSRC/CIFD11D.DSPF","CISPGMSRC/CIFD01D.DSPF",
                "CISDDSSRC/CI1010O01.PRTF","CISDDSSRC/CIAPIO2.PRTF","CISDDSSRC/CIP001.PRTF",
                "CISDDSSRC/CIP001P.PRTF","CISDDSSRC/CIP002.PRTF","CISDDSSRC/CIP002P.PRTF",
                "CISDDSSRC/CIP003.PRTF","CISDDSSRC/CIP004.PRTF","CISMODSRC/CISRV01B.BND",
                "DPSMODSRC/DPKNL002.RPGLE"};
        for(int ordinal=0;ordinal<files.length;ordinal++) {
            Path path=root.resolve(files[ordinal]).normalize();assertTrue(path.startsWith(root),"Native source escaped configured root");
            byte[] raw=Files.readAllBytes(path);String text;
            try { text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString(); }
            catch(CharacterCodingException ex) { text=Charset.forName("GB18030").newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString(); }
            String ext=files[ordinal].substring(files[ordinal].lastIndexOf('.')+1);
            String type=ext.equals("DSPF")?"DDS_DSPF":ext.equals("PRTF")?"DDS_PRTF":ext.equals("BND")?"BND":"RPGLE";
            var parsed=parser.parse(type,path.getFileName().toString(),text,20000);
            Map<String,Long> codes=new TreeMap<>();
            parsed.getDiagnostics().forEach(d->codes.merge(d.getCode(),1L,Long::sum));
            if(!"RPGLE".equals(type)) {
                assertNotNull(parsed.getStructureFacts(),"Missing native structure");
                assertTrue(parsed.getFields().isEmpty(),"Device source became database fields");
                assertFalse(parsed.isProgramModelEligible(),"Device or binder became an executable");
            } else {
                assertTrue(parsed.getDiagnostics().stream().noneMatch(d->"SUBROUTINE_END_MISSING".equals(d.getCode())),"Tagged ENDSR still missed");
            }
            var facts=parsed.getStructureFacts();
            results.add(Map.of("ordinal",ordinal+1,"type",type,"diagnostics",codes,
                    "records",facts==null?0:facts.getRecords().size(),"fields",facts==null?0:facts.getFields().size(),
                    "bindings",facts==null?0:facts.getBindings().size()));
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(raw),
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)),"Input source was changed");
        }
        Path output=Path.of(System.getProperty("rpglema.nativeProofOutput",".tmp/native-structure-summary.json")).toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.writeString(output,JsonUtils.getObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(results),StandardCharsets.UTF_8);
    }
}
