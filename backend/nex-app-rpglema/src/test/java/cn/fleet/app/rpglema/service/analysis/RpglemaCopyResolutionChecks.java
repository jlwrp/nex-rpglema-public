package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.framework.common.util.json.JsonUtils;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;

/** Standalone local checks: no agents, external models, database or network clients. */
public class RpglemaCopyResolutionChecks {
    private static final RpglemaLightSourceParser PARSER = new RpglemaLightSourceParser();
    private static RpglemaCopyContext.Source input(long id, String name, String path, String text) {
        var file = new RpglemaSourceFileDO(); file.setId(id); file.setProjectId(9L); file.setUploadBatchId(10L);
        file.setMemberName(name); file.setFileName(name + ".RPGLE"); file.setRelativePath(path);
        file.setChecksum(RpglemaCopyContext.hash(text.getBytes(StandardCharsets.UTF_8)));
        var parsed = PARSER.parse("RPGLE", name, text, 20000); parsed.setSourceRelativePath(path);
        return new RpglemaCopyContext.Source(file,text,parsed);
    }
    private static RpglemaLightParseResult enhance(RpglemaCopyContext.Source root, List<RpglemaCopyContext.Source> sources) {
        var context = new RpglemaCopyContext(sources.stream().map(RpglemaCopyContext.Source::file).toList(),
            f -> sources.stream().filter(s -> s.file().getId().equals(f.getId())).findFirst().orElse(null), PARSER,20000,32L*1024*1024);
        var parsed = PARSER.parse("RPGLE",root.parsed().getObjectName(),root.content(),20000);
        parsed.setSourceRelativePath(root.file().getRelativePath()); context.enhance(root.file(),parsed,root.content()); return parsed;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static RpglemaSourceParseResultDO snapshot(RpglemaCopyContext.Source source, RpglemaLightParseResult facts) {
        var row = new RpglemaSourceParseResultDO(); row.setId(source.file().getId()); row.setSourceFileId(source.file().getId());
        row.setProjectId(9L); row.setTaskId(41L); row.setParseStatus("SUCCESS"); row.setParserVersion(facts.getParserVersion());
        row.setObjectName(facts.getObjectName()); row.setObjectType(facts.getObjectType()); row.setSourceChecksum(source.file().getChecksum());
        row.setResultJson(JsonUtils.toJsonString(facts)); row.setResultDigest(RpglemaParserSnapshots.digest(row.getResultJson())); return row;
    }
    public static void runChecks() {
        var root = input(1,"MAIN","MODSRC/MAIN.RPGLE","     D/COPY ARG\n");
        var module = input(2,"ARG","MODSRC/ARG.RPGLE","     DVALUE            S             10A\n");
        var copy = input(3,"ARG","QRPGLESRC/ARG.RPGLE",module.content());
        var ref = root.parsed().getCopyReferences().getFirst();
        check(RpglemaCopyResolver.select(ref,List.of(module,copy),RpglemaCopyContext.Source::parsed,"LIGHT-11").equals(List.of(copy)),"default COPY must prefer QRPGLESRC");
        check(RpglemaCopyResolver.select(ref,List.of(module,copy),RpglemaCopyContext.Source::parsed,"LIGHT-10").size()==2,"historical ambiguity must remain");
        var qualified = new RpglemaLightParseResult.Reference("ARG","MODSRC/ARG",1); qualified.setIncludeSpec("D");
        check(RpglemaCopyResolver.select(qualified,List.of(module,copy),RpglemaCopyContext.Source::parsed,"LIGHT-11").equals(List.of(module)),"explicit source must win");
        var duplicate = input(4,"ARG","LIB2/QRPGLESRC/ARG.RPGLE",module.content());
        check(RpglemaCopyResolver.select(ref,List.of(copy,duplicate),RpglemaCopyContext.Source::parsed,"LIGHT-11").size()==2,"multiple preferred sources must remain ambiguous");
        var code = input(4,"ARG","QRPGLESRC/ARG.RPGLE","     C                   RETURN\n");
        check(RpglemaCopyResolver.select(ref,List.of(code),RpglemaCopyContext.Source::parsed,"LIGHT-11").isEmpty(),"D COPY must not accept executable code");
        var result = enhance(root,List.of(root,module,copy));
        check(result.getDiagnosticCount()==0 && result.getCopyClosure()!=null,"preferred closure must complete");
        var row = snapshot(root,result); var moduleRow=snapshot(module,module.parsed());var copyRow=snapshot(copy,copy.parsed());
        check(new RpglemaCopyContext.ProofValidator(List.of(row,moduleRow,copyRow)).valid(row),"proof validator must use the same preference");
        result.getCopyClosure().getMembers().getFirst().setSourceId(module.file().getId());
        result.getCopyClosure().getMembers().getFirst().setSourcePath(module.file().getRelativePath());
        row=snapshot(root,result);
        check(!new RpglemaCopyContext.ProofValidator(List.of(row,moduleRow,copyRow)).valid(row),"nonpreferred target must not validate");
        var later = input(1,"LATER","MODSRC/LATER.RPGLE","     D/COPY ARG\n\n\n     D/COPY MISSING\n");
        var failed = enhance(later,List.of(later,copy));
        check(failed.getDiagnostics().getFirst().getLine()==4,"failure must identify the actual COPY line");
        check(failed.getDiagnostics().getFirst().getMessage().contains("MISSING"),"failure must name the unresolved member");
        var nested = input(1,"NESTED","MODSRC/NESTED.RPGLE","     D/COPY WRAP\n");
        var wrap = input(2,"WRAP","QRPGLESRC/WRAP.RPGLE","\n\n     D/COPY MISSING\n");
        var nestedFailure = enhance(nested,List.of(nested,wrap));
        check(nestedFailure.getDiagnostics().getFirst().getLine()==3 && nestedFailure.getDiagnostics().getFirst().getMessage().contains("QRPGLESRC/WRAP.RPGLE:3"),"nested failure must preserve its real path and line");
        var empty = input(1,"EMPTY","MODSRC/EMPTY.RPGLE","     D/COPY ARG\n/IF DEFINED(FLAG)\n/ENDIF\n");
        check(enhance(empty,List.of(empty,copy)).getDiagnosticCount()==0,"empty conditional must not block COPY closure");
        var nonempty = input(1,"CONDITIONAL","MODSRC/CONDITIONAL.RPGLE","     D/COPY ARG\n\n/IF DEFINED(FLAG)\nRETURN;\n/ENDIF\n");
        var guarded = enhance(nonempty,List.of(nonempty,copy));
        check(guarded.getDiagnostics().getFirst().getCode().equals("COPY_CONDITIONAL_UNKNOWN")
                && guarded.getDiagnostics().getFirst().getLine()==3
                && guarded.getDiagnostics().getFirst().getMessage().contains("MODSRC/CONDITIONAL.RPGLE:3"),"nonempty unknown conditional must retain its real location");
        System.out.println("synthetic_copy_checks=13 PASS");
    }
    private static void nativeOverlay(Path cis,Path full,Path manifest) throws Exception {
        Map<String,Path> paths = new TreeMap<>();
        try(var stream=Files.walk(cis)) { stream.filter(Files::isRegularFile).filter(p->p.toString().toUpperCase(Locale.ROOT).endsWith(".RPGLE"))
            .forEach(p->paths.put(cis.relativize(p).toString().replace('\\','/'),p)); }
        var tree=JsonUtils.getObjectMapper().readTree(Files.readString(manifest));
        for(var entry:tree.path("files")) {
            String rel=entry.path("relativePath").asText().replace('\\','/');
            Path path=full.resolve(rel).normalize();check(path.startsWith(full),"overlay escaped source root");
            check(RpglemaCopyContext.hash(Files.readAllBytes(path)).equals(entry.path("sha256").asText()),"overlay input changed");
            paths.putIfAbsent(rel,path);
        }
        var sources=new ArrayList<RpglemaCopyContext.Source>();long id=1;
        for(var entry:paths.entrySet()) {
            byte[] raw=Files.readAllBytes(entry.getValue()); String text;
            try{text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();}
            catch(CharacterCodingException e){text=Charset.forName("GB18030").newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();}
            String name=Path.of(entry.getKey()).getFileName().toString().replaceFirst("(?i)\\.RPGLE$","").toUpperCase(Locale.ROOT);
            sources.add(input(id++,name,"cis/"+entry.getKey(),text));
        }
        for(String rel:List.of("CISMODSRC/CIADM209.RPGLE","CISMODSRC/CIQRY408.RPGLE","DPSMODSRC/DPKNL002.RPGLE","LNSMODSRC/LNKNL001.RPGLE")) {
            var source=sources.stream().filter(s->s.file().getRelativePath().equalsIgnoreCase("cis/"+rel)).findFirst().orElseThrow();
            var parsed=enhance(source,sources);
            System.out.println("native_overlay "+rel+" diagnostics="+parsed.getDiagnosticCount()+" codes="+parsed.getDiagnostics().stream().map(RpglemaLightParseResult.Diagnostic::getCode).toList());
            check(parsed.getDiagnosticCount()==0 && parsed.getCopyClosure()!=null,"native COPY closure remains incomplete: "+rel);
        }
    }
    public static void main(String[] args) throws Exception {
        runChecks();
        if(args.length==3) nativeOverlay(Path.of(args[0]).toAbsolutePath().normalize(),Path.of(args[1]).toAbsolutePath().normalize(),Path.of(args[2]));
    }
}
