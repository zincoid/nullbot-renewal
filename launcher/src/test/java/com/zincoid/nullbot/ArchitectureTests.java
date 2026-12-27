package com.zincoid.nullbot;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.util.JavacTask;
import org.junit.jupiter.api.Test;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用 JDK 解析各模块的源码导入，未选中的适配器和未打包的插件也参加检查。
 * <p>Checks source imports across modules, including inactive adapters and plugins built after the launcher.</p>
 */
class ArchitectureTests {

    private static final String ROOT = "com.zincoid.nullbot.";

    @Test
    void productionImportsRespectModuleBoundariesAndHaveNoPackageCycles() throws IOException {
        Map<String, Set<String>> imports = productionImports();
        assertThat(imports).containsKeys("spi.port", "core.bot", "adapter.qq", "plugin.hello");
        Map<String, Set<String>> graph = new TreeMap<>();
        List<String> violations = new ArrayList<>();
        imports.forEach((source, targets) -> {
            Set<String> dependencies = new TreeSet<>();
            graph.put(source, dependencies);
            for (String target : targets) {
                if (target.startsWith("java.")) continue;
                if (!target.startsWith(ROOT)) {
                    if (source.startsWith("spi.")) violations.add(source + " -> " + target);
                    continue;
                }
                String type = target.substring(ROOT.length());
                if (!allowed(source, type)) violations.add(source + " -> " + type);
                String owner = type;
                while (owner.contains(".") && !imports.containsKey(owner))
                    owner = owner.substring(0, owner.lastIndexOf('.'));
                if (imports.containsKey(owner) && !owner.equals(source)) dependencies.add(owner);
            }
        });
        Set<String> visited = new HashSet<>();
        for (String name : graph.keySet())
            checkCycles(name, graph, visited, new LinkedHashSet<>(), violations);
        assertThat(violations).as("Unexpected dependencies and import cycles").isEmpty();
    }

    private static boolean allowed(String source, String target) {
        if (source.startsWith("spi.")) return target.startsWith("spi.");
        if (source.startsWith("core.platform.")) return target.startsWith("core.platform.");
        if (source.startsWith("core.module.")) {
            return target.startsWith("core.module.") || target.startsWith("core.platform.")
                    || target.startsWith("spi.");
        }
        if ((source.equals("core.bot") || source.startsWith("core.bot.")) && target.startsWith("core.console."))
            return false;
        if (source.startsWith("core.")) return target.startsWith("core.") || target.startsWith("spi.");
        if (source.startsWith("adapter.") || source.startsWith("plugin.")) {
            String module = source.split("\\.", 3)[1];
            if (target.startsWith("spi.")) return true;
            if (source.startsWith("adapter.")) return target.startsWith("adapter." + module + ".");
            if (target.startsWith("plugin." + module + ".")) return true;
            return target.startsWith("core.") && !target.startsWith("core.console.")
                    && !target.startsWith("core.bot.plugin.loader.")
                    && !target.startsWith("core.bot.cmd.dispatch.")
                    && !target.startsWith("core.platform.persistence.mapper.");
        }
        return true;
    }

    private static void checkCycles(String name, Map<String, Set<String>> graph, Set<String> visited,
                                    Set<String> path, List<String> violations) {
        if (path.contains(name)) {
            violations.add(String.join(" -> ", path) + " -> " + name);
            return;
        }
        if (!visited.add(name)) return;
        path.add(name);
        for (String dependency : graph.get(name))
            checkCycles(dependency, graph, visited, path, violations);
        path.remove(name);
    }

    private static Map<String, Set<String>> productionImports() throws IOException {
        Path repo = Files.isDirectory(Path.of("launcher")) ? Path.of(".") : Path.of("..");
        List<Path> modules = new ArrayList<>(List.of(repo.resolve("spi"), repo.resolve("core"),
                repo.resolve("launcher")));
        for (String parent : List.of("plugins", "adapters")) {
            try (var children = Files.list(repo.resolve(parent))) {
                children.filter(Files::isDirectory).forEach(modules::add);
            }
        }
        List<Path> sources = new ArrayList<>();
        for (Path module : modules) {
            Path root = module.resolve("src/main/java");
            if (!Files.isDirectory(root)) continue;
            try (var files = Files.walk(root)) {
                files.filter(file -> file.toString().endsWith(".java")).forEach(sources::add);
            }
        }

        var compiler = ToolProvider.getSystemJavaCompiler();
        Map<String, Set<String>> imports = new HashMap<>();
        try (var files = compiler.getStandardFileManager(null, null, null)) {
            var task = (JavacTask) compiler.getTask(null, files, null, List.of("-proc:none"),
                    null, files.getJavaFileObjectsFromPaths(sources));
            for (CompilationUnitTree unit : task.parse()) {
                String pkg = unit.getPackageName().toString();
                String name = pkg.startsWith(ROOT) ? pkg.substring(ROOT.length()) : pkg;
                Set<String> targets = imports.computeIfAbsent(name, _ -> new TreeSet<>());
                for (ImportTree item : unit.getImports()) targets.add(item.getQualifiedIdentifier().toString());
            }
        }
        return imports;
    }
}
