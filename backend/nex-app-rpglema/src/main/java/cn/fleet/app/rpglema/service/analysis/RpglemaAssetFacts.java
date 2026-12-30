package cn.fleet.app.rpglema.service.analysis;

import java.util.*;
import java.util.regex.*;

/** Bounded identity and DDS access-path extraction, never C behaviour analysis. */
final class RpglemaAssetFacts {
    private RpglemaAssetFacts() {}
    private static final Pattern PROTOTYPE=Pattern.compile("(?i)^\\s*(?:dcl-pr\\s+([\\w#$@]+)|([\\w#$@]+)\\s+PR\\b)");
    private static final Pattern BINDING=Pattern.compile("(?i)\\bEXT(PROC|PGM)\\s*\\(([^)]*)\\)");
    private static final Pattern QUOTED=Pattern.compile("'((?:[^']|'')*)'");
    private static final Pattern INVOCATION=Pattern.compile("(?<![\\w#$@%])([\\w#$@]+)\\s*\\(");

    static String stripComments(String text, boolean maskStrings) {
        StringBuilder out=new StringBuilder(); boolean block=false, line=false; char quote=0;
        for(int i=0;i<text.length();i++) {
            char c=text.charAt(i), n=i+1<text.length()?text.charAt(i+1):0;
            if(c=='\n') { out.append(c); line=false; continue; }
            if(line) { out.append(' '); continue; }
            if(block) { if(c=='*'&&n=='/') { out.append("  ");i++;block=false; } else out.append(' '); continue; }
            if(quote!=0) {
                out.append(maskStrings?' ':c);
                if(c=='\\'&&n!=0) { out.append(maskStrings?' ':n);i++; }
                else if(c==quote) { if(n==quote) { out.append(maskStrings?' ':n);i++; } else quote=0; }
            } else if(c=='/'&&n=='*') { out.append("  ");i++;block=true; }
            else if(c=='/'&&n=='/') { out.append("  ");i++;line=true; }
            else if(c=='\''||c=='"') { quote=c;out.append(maskStrings?' ':c); }
            else out.append(c);
        }
        return out.toString();
    }

    static void identifyC(String content, RpglemaLightParseResult r) {
        r.setModelRole("MODULE"); r.setModelEvidence("C_SOURCE_COMPILED_OBJECT_UNCONFIRMED");
        r.setAnalysisScope("IDENTIFICATION_ONLY");
        String code=stripComments(content,true);
        Matcher m=Pattern.compile("(?m)^\\s*((?:[\\w]+\\s+|\\*\\s*)+)([A-Za-z_]\\w*)\\s*\\([^;{}]*\\)\\s*\\{").matcher(code);
        while(m.find()) {
            if(m.group(1).contains("#") || Set.of("if","for","while","switch","catch","sizeof","return").contains(m.group(2))) continue;
            int start=code.substring(0,m.start(2)).split("\n",-1).length;
            int depth=1, end=m.end();
            while(end<code.length()&&depth>0) { char c=code.charAt(end++); if(c=='{')depth++;else if(c=='}')depth--; }
            if(depth!=0) { r.diagnostic("C_SYMBOL_UNCLOSED",start);continue; }
            var p=new RpglemaLightParseResult.Procedure(m.group(2),start,code.substring(0,end).split("\n",-1).length);
            p.setExported(!Pattern.compile("\\bstatic\\b").matcher(m.group(1)).find()); r.getProcedures().add(p);
        }
    }

    static void prototypes(String content, RpglemaLightParseResult r) {
        String[] lines=stripComments(content,false).split("\n",-1);
        for(int i=0;i<lines.length;i++) {
            String body=RpglemaSourceText.body(lines[i],false); Matcher p=PROTOTYPE.matcher(body);
            if(!p.find())continue;
            String alias=p.group(1)!=null?p.group(1):p.group(2), declaration=body;
            // Fixed D keyword continuations and free PR declarations can span lines.
            for(int j=i+1;j<Math.min(lines.length,i+16)&&!declaration.contains(";")&&!BINDING.matcher(declaration).find();j++) {
                String next=RpglemaSourceText.body(lines[j],false);
                if(PROTOTYPE.matcher(next).find()||next.trim().toLowerCase(Locale.ROOT).startsWith("end-pr")) break;
                if(!next.isBlank())declaration+=" "+next;
            }
            Matcher ext=BINDING.matcher(declaration); String target=alias.toUpperCase(Locale.ROOT), binding="DEFAULT_PROC";
            if(ext.find()) {
                binding="PGM".equalsIgnoreCase(ext.group(1))?"EXTPGM":"EXTPROC";
                String argument=ext.group(2).trim(); Matcher literal=QUOTED.matcher(argument);
                if(argument.toUpperCase(Locale.ROOT).startsWith("*JAVA")) { binding="JAVA";target=argument; }
                else if(literal.find())target=literal.group(1).replace("''","'");
                else if(argument.equalsIgnoreCase("*DCLCASE"))target=alias;
                else { binding="DYNAMIC";target=argument; }
            }
            r.getPrototypes().add(new RpglemaLightParseResult.Prototype(alias,binding,target,i+1,null));
        }
    }

    static void bindCalls(String content,RpglemaLightParseResult r) {
        Map<String,List<RpglemaLightParseResult.Prototype>> byName=new HashMap<>();
        r.getPrototypes().forEach(p->byName.computeIfAbsent(p.getName().toUpperCase(Locale.ROOT),k->new ArrayList<>()).add(p));
        Set<String> names=new HashSet<>(byName.keySet()); r.getProcedures().forEach(p->names.add(p.getName().toUpperCase(Locale.ROOT)));
        String[] lines=stripComments(content,false).split("\n",-1);
        for(int i=0;i<lines.length;i++) {
            String raw=lines[i],body=RpglemaSourceText.body(raw,false), up=body.trim().toUpperCase(Locale.ROOT);
            if(up.startsWith("DCL-")||PROTOTYPE.matcher(body).find()||RpglemaSourceText.fixedPrefix(raw)&&Character.toUpperCase(raw.charAt(5))=='D') continue;
            Matcher m=INVOCATION.matcher(RpglemaSourceText.maskLiterals(body));
            while(m.find()) {
                String name=m.group(1).toUpperCase(Locale.ROOT); int line=i+1;
                if(names.contains(name)&&r.getCalls().stream().noneMatch(c->c.getLine()==line&&c.getName().equalsIgnoreCase(name)))
                    r.getCalls().add(new RpglemaLightParseResult.Call(name,"CALLP",line));
            }
        }
        for(var call:r.getCalls()) if("CALLP".equals(call.getCallType()) || "DYNAMIC".equals(call.getExternalBinding())) {
            var ps=byName.getOrDefault(call.getName().toUpperCase(Locale.ROOT),List.of());
            var distinct=ps.stream().map(p->p.getBinding()+"\n"+p.getExternalName()).distinct().toList();
            if(distinct.size()>1) { call.setExternalBinding("AMBIGUOUS");continue; }
            if(ps.isEmpty())continue;
            var p=ps.getFirst();call.setName(p.getName());call.setExternalName(p.getExternalName());call.setExternalBinding(p.getBinding());
            call.setPrototypeLine(p.getLine());call.setPrototypeSourcePath(p.getSourcePath());
            if("DYNAMIC".equals(p.getBinding()))call.setCallType("DYNAMIC");
        }
        r.getCalls().sort(Comparator.comparingInt(RpglemaLightParseResult.Call::getLine));
    }

    static void lf(String[] lines,RpglemaLightParseResult r) {
        r.getFields().clear();r.getBasedOnFiles().clear(); var path=new RpglemaLightParseResult.LfAccessPath();r.setLfAccessPath(path);
        String format=null,lastAction=null; int keyOrdinal=0;
        for(int i=0;i<lines.length;i++) {
            String body=RpglemaSourceText.body(lines[i],false), mask=RpglemaSourceText.maskLiterals(body);
            Matcher record=Pattern.compile("(?i)^\\s*R\\s+([\\w#$@]+)").matcher(mask);
            if(record.find()) { format=record.group(1).toUpperCase(Locale.ROOT);lastAction=null;keyOrdinal=0;path.getFormats().add(new RpglemaLightParseResult.Reference(format,format,i+1)); }
            if(Pattern.compile("(?i)\\bUNIQUE\\b").matcher(mask).find()) {
                path.setUniqueState(mask.toUpperCase(Locale.ROOT).contains("UNIQUE(")?"UNKNOWN":"DECLARED");path.getUniqueSourceLines().add(i+1);
            }
            if(Pattern.compile("(?i)\\bDYNSLT\\b").matcher(mask).find())path.setDynamicSelection(true);
            if(mask.trim().equalsIgnoreCase("DESCEND")&&!r.getFields().isEmpty())r.getFields().getLast().setKeyDirection("DESC");
            Matcher key=Pattern.compile("(?i)^\\s*K\\s+([\\w#$@]+)").matcher(mask);
            if(key.find()) {
                var f=new RpglemaLightParseResult.DdsField(key.group(1).toUpperCase(Locale.ROOT),null,null,true,i+1);
                f.setKeyOrdinal(++keyOrdinal);f.setRecordFormat(format);f.setKeyDirection(Pattern.compile("(?i)\\bDESCEND\\b").matcher(mask).find()?"DESC":"ASC");
                r.getFields().add(f);lastAction=null;continue;
            }
            Matcher action=Pattern.compile("(?i)^\\s*([SO])(?=\\s|$)(?:\\s+([\\w#$@]+))?(.*)$").matcher(body);
            String role=null,field=null,condition=null,combination=null;
            if(action.matches()) {
                role="S".equalsIgnoreCase(action.group(1))?"SELECT":"OMIT";lastAction=role;combination="OR";
                field=action.group(2);condition=action.group(3).trim();
            } else if(lastAction!=null&&Pattern.compile("(?i)\\b(?:COMP|RANGE|VALUES)\\s*\\(").matcher(mask).find()) {
                // Blank DDS position 17 joins comparisons by AND.
                Matcher continuation=Pattern.compile("^\\s*([\\w#$@]+)\\s+(.*)$").matcher(body);
                if(continuation.matches()) { role=lastAction;field=continuation.group(1);condition=continuation.group(2);combination="AND"; }
            }
            if(role==null && !body.isBlank() && !path.getFilters().isEmpty() && !record.find(0)
                    && !Pattern.compile("(?i)\\b(?:PFILE|JFILE|UNIQUE|DYNSLT)\\b").matcher(mask).find()) {
                var previous=path.getFilters().getLast();
                if ("PENDING".equals(previous.getInterpretation()) && previous.getExpression().contains("(")) {
                    previous.setExpression(previous.getExpression()+" "+body.trim());previous.setRaw(previous.getRaw()+"\n"+body.trim());
                    if(Pattern.compile("(?i)^(?:COMP|VALUES|RANGE)\\s*\\([^)]*\\)\\s*$").matcher(previous.getExpression()).matches())previous.setInterpretation("DECLARED");
                }
            }
            if(role!=null) {
                path.setFilteringState("PRESENT");
                if(field!=null&&field.equalsIgnoreCase("ALL")) { condition="ALL";field=null; }
                boolean interpreted="ALL".equalsIgnoreCase(condition)||Pattern.compile("(?i)^(?:COMP|VALUES|RANGE)\\s*\\([^)]*\\)\\s*$").matcher(condition).matches();
                path.getFilters().add(new RpglemaLightParseResult.LfFilter(format,role,field==null?null:field.toUpperCase(Locale.ROOT),combination,condition,interpreted?"DECLARED":"PENDING",i+1,body.trim()));
            }
            Matcher join=Pattern.compile("(?i)\\b(?:PFILE|JFILE)\\s*\\(([^)]*)\\)").matcher(mask);
            if(join.find()) for(String name:join.group(1).trim().split("\\s+")) if(!name.isBlank())
                r.getBasedOnFiles().add(new RpglemaLightParseResult.Reference(name.substring(name.lastIndexOf('/')+1).toUpperCase(Locale.ROOT),name.toUpperCase(Locale.ROOT),i+1));
        }
        path.getBaseFiles().addAll(r.getBasedOnFiles());
    }
}
