package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;

import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;

/** Ελέγχει imports και πλήρη ονόματα τύπων, αγνοώντας σχόλια και strings. */
class IntegrationIsolationTest {
    @Test
    void onlyIntegrationPackageMayImportTheMockClient() throws IOException {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var violations = new ArrayList<String>();
        try (var files = Files.walk(Path.of("src/main/java"));
             var manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            var sources = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertTrue(!sources.isEmpty());
            var task = (JavacTask) compiler.getTask(null, manager, null, List.of("-proc:none"), null,
                    manager.getJavaFileObjectsFromPaths(sources));
            for (var unit : task.parse()) {
                String pkg = String.valueOf(unit.getPackageName());
                if (pkg.equals("gr.tuc.tuclines.integration") || pkg.startsWith("gr.tuc.tuclines.integration.")) {
                    continue;
                }
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                        if (node.toString().equals("gr.tuc.plh302")) {
                            violations.add(unit.getSourceFile().getName());
                        }
                        return super.visitMemberSelect(node, unused);
                    }
                }.scan(unit, null);
            }
        }
        assertTrue(violations.isEmpty(), () -> "Mock client outside integration: " + violations);
    }
}
