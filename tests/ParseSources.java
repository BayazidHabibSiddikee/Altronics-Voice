import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;
public final class ParseSources {
 public static void main(String[] files) throws Exception {
  JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
  var diagnostics=new DiagnosticCollector<JavaFileObject>();
  try(var fm=compiler.getStandardFileManager(diagnostics,Locale.ROOT,java.nio.charset.StandardCharsets.UTF_8)){
   JavacTask task=(JavacTask)compiler.getTask(null,fm,diagnostics,List.of("-proc:none","-source","17"),null,fm.getJavaFileObjectsFromStrings(Arrays.asList(files)));
   task.parse();
   for(var d:diagnostics.getDiagnostics()){
    if(d.getKind()==Diagnostic.Kind.ERROR){System.err.println(d);System.exit(1);}
   }
   System.out.println("Java syntax parsed successfully: "+files.length+" sources (not Android SDK type checking)");
  }
 }
}
