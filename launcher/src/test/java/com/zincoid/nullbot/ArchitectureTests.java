package com.zincoid.nullbot;

import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import com.zincoid.nullbot.api.Plugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathNodes;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 从 Maven 模块声明检查源码、模板和插件入口，覆盖未启用的适配器。
 * <p>Checks sources, templates and providers across the Maven reactor, including inactive adapters.</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArchitectureTests {

    private static final String GROUP = "com.zincoid.nullbot";
    private static final String ROOT = GROUP + ".";
    private static final Pattern PROJECT_NAME = Pattern.compile(
            "\\b" + Pattern.quote(ROOT) + "[\\w$]+(?:\\.[\\w$]+)*");

    private final XPath xpath = XPathFactory.newDefaultInstance().newXPath();
    private final Map<String, MavenModule> modules = new TreeMap<>();
    private final Set<String> businessTypes = new TreeSet<>();
    private Map<String, Set<String>> references;

    @BeforeAll
    void discoverModulesAndSources() throws Exception {
        Path repo = Files.isRegularFile(Path.of("launcher/pom.xml")) ? Path.of(".") : Path.of("..");
        readModule(repo.toAbsolutePath().normalize(), null);
        assertThat(modules).containsKeys(
                "spi", "api", "core", "console", "adapters", "launcher", "plugins");
        references = productionReferences();
    }

    // ════ Maven ═══════════════════

    @Test
    void projectDependenciesMatchModuleRoles() throws Exception {
        Set<String> adapters = new TreeSet<>();
        modules.keySet().stream().filter(id -> id.startsWith("adapter-")).forEach(adapters::add);
        assertThat(adapters).isNotEmpty();
        for (MavenModule module : modules.values()) {
            String source = module.id();
            Set<String> expected = switch (source) {
                case "api" -> Set.of("spi", "com.fasterxml.jackson.core:jackson-annotations",
                        "com.fasterxml.jackson.core:jackson-databind");
                case "core" -> Set.of("api", "spi");
                case "console" -> Set.of("core");
                case "adapters" -> Set.of("spi");
                case "launcher" -> Set.of("core", "console");
                case "plugins" -> Set.of("api", "org.slf4j:slf4j-api", "org.projectlombok:lombok");
                default -> Set.of();
            };
            List<String> direct = new ArrayList<>();
            List<String> profiles = new ArrayList<>();
            String dependencies = "/project/dependencies/dependency"
                    + " | /project/profiles/profile/dependencies/dependency";
            for (Node dependency : xpath.evaluateExpression(dependencies, module.pom(), XPathNodes.class)) {
                String scope = xpath.evaluate("scope", dependency).strip();
                if (scope.equals("test")) continue;
                String group = xpath.evaluate("groupId", dependency).strip();
                String target = xpath.evaluate("artifactId", dependency).strip();
                String edge = source + " -> " + target;
                assertThat(source).as("SPI must be self-contained: %s", edge).isNotEqualTo("spi");
                if (!group.equals(GROUP) && !group.equals("${project.groupId}")) {
                    if (source.startsWith("plugin-") && Set.of("com.fasterxml.jackson.core", "gg.jte",
                            "org.slf4j", "org.xerial", "org.projectlombok").contains(group)) {
                        assertThat(scope).as(edge).isEqualTo("provided");
                    }
                    if (!source.equals("api") && !source.equals("plugins")) continue;
                    target = group + ":" + target;
                }

                String profile = xpath.evaluate("ancestor::profile/id", dependency).strip();
                if (profile.isEmpty()) {
                    direct.add(target);
                } else {
                    assertThat(profile).as(edge).isEqualTo(target);
                    profiles.add(target);
                }
                if (source.equals("plugins")) {
                    assertThat(scope).as(edge).isEqualTo("provided");
                } else {
                    assertThat(scope).as(edge).isIn("", "compile");
                }
            }
            assertThat(direct).as("%s dependencies", source).containsExactlyInAnyOrderElementsOf(expected);
            assertThat(profiles).as("%s profiles", source)
                    .containsExactlyInAnyOrderElementsOf(source.equals("launcher") ? adapters : Set.of());
        }
    }

    @Test
    void consoleOwnsWebDependenciesAndStaticAssets() throws Exception {
        for (String id : List.of("core", "console")) {
            MavenModule module = modules.get(id);
            boolean console = id.equals("console");
            for (String dependency : List.of("spring-boot-starter-webmvc", "spring-boot-starter-validation",
                    "springdoc-openapi-starter-webmvc-ui")) {
                String path = "/project/dependencies/dependency[artifactId='" + dependency + "']";
                assertThat(xpath.evaluateExpression(path, module.pom(), Boolean.class))
                        .as("%s -> %s", id, dependency).isEqualTo(console);
            }
            Path assets = module.dir().resolve("src/main/resources/static/console/ui");
            for (String page : List.of("index.html", "login.html")) {
                Path file = assets.resolve(page);
                assertThat(Files.isRegularFile(file)).as(file.toString()).isEqualTo(console);
            }
        }
    }

    @Test
    void eachPluginDeclaresOneLocalProvider() throws IOException {
        List<MavenModule> plugins = modules.values().stream()
                .filter(module -> module.id().startsWith("plugin-"))
                .toList();
        assertThat(plugins).isNotEmpty();
        for (MavenModule plugin : plugins) {
            Path services = plugin.dir().resolve("src/main/resources/META-INF/services");
            Path descriptor = services.resolve(Plugin.class.getName());
            try (var files = Files.list(services)) {
                assertThat(files.filter(path -> path.getFileName().toString().startsWith(ROOT)))
                        .as(plugin.id()).containsExactly(descriptor);
            }
            List<String> providers = Files.readAllLines(descriptor).stream()
                    .map(line -> line.split("#", 2)[0].strip())
                    .filter(line -> !line.isEmpty())
                    .toList();
            assertThat(providers).as(descriptor.toString()).hasSize(1);
            String provider = providers.getFirst();
            assertThat(provider).startsWith(ROOT + plugin.namespace() + ".");
            assertThat(plugin.dir().resolve("src/main/java/" + provider.replace('.', '/') + ".java"))
                    .isRegularFile();
        }
    }

    // ════ Dependencies ════════════

    @Test
    void templatesRespectModuleBoundaries() throws Exception {
        Set<String> configured = new TreeSet<>();
        Set<String> discovered = new TreeSet<>();
        for (MavenModule module : modules.values()) {
            String jte = "/project/build/plugins/plugin[artifactId='jte-maven-plugin']";
            if (xpath.evaluateExpression(jte, module.pom(), Boolean.class)) {
                configured.add(module.id());
                String runtime = "/project/dependencies/dependency[groupId='gg.jte' and artifactId='jte-runtime']";
                assertThat(xpath.evaluateExpression(runtime, module.pom(), Boolean.class))
                        .as("%s must declare jte-runtime", module.id()).isTrue();
                String scope = xpath.evaluate(runtime + "/scope", module.pom()).strip();
                if (module.id().startsWith("plugin-")) {
                    assertThat(scope).as(module.id()).isEqualTo("provided");
                } else {
                    assertThat(scope).as(module.id()).isIn("", "compile");
                }
            }
            Path templates = module.dir().resolve("src/main/resources/templates");
            if (!Files.isDirectory(templates)) continue;
            try (var files = Files.walk(templates)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".jte")).toList()) {
                    discovered.add(module.id());
                    Matcher names = PROJECT_NAME.matcher(Files.readString(file));
                    while (names.find()) {
                        String target = names.group().substring(ROOT.length());
                        assertThat(allowed(module.namespace(), target)).as("%s -> %s", file, target).isTrue();
                    }
                }
            }
        }
        assertThat(discovered).as("Modules with JTE sources").isNotEmpty().isEqualTo(configured);
    }

    @Test
    void corePackagesFollowBusinessAndTechnicalBoundaries() {
        assertThat(references).doesNotContainKeys("core", "core.module", "core.platform");
        assertThat(childPackages("core")).containsExactlyInAnyOrder("bot", "module", "platform");
        assertThat(childPackages("core.module"))
                .containsExactlyInAnyOrder("ai", "config", "content", "identity", "i18n", "rule", "usage");
        assertThat(childPackages("core.platform"))
                .containsExactlyInAnyOrder("http", "persistence", "render", "runtime", "storage");
        assertThat(childPackages("core.bot"))
                .containsExactlyInAnyOrder("account", "aichat", "command", "input", "middleware", "plugin");
        assertThat(childPackages("core.bot.command")).containsExactlyInAnyOrder("builtin", "handler");
        assertThat(childPackages("core.module.content")).isEmpty();
        assertThat(childPackages("core.module.ai.memory")).isEmpty();
    }

    @Test
    void businessServicesAreConcreteAndDoNotExposeGenericCrud() throws ClassNotFoundException {
        assertThat(businessTypes).isNotEmpty();
        for (String name : businessTypes) {
            Class<?> type = Class.forName(name, false, getClass().getClassLoader());
            assertThat(IRepository.class.isAssignableFrom(type)).as("%s exposes MyBatis CRUD", name).isFalse();
            assertThat(name).doesNotEndWith("ServiceImpl");
            if (name.endsWith("Service")) {
                assertThat(Modifier.isAbstract(type.getModifiers())).as("%s must be concrete", name).isFalse();
            }
        }
    }

    @Test
    void productionDependenciesRespectModuleBoundariesAndHaveNoPackageCycles() {
        Map<String, Set<String>> graph = new TreeMap<>();
        List<String> violations = new ArrayList<>();
        references.forEach((source, targets) -> {
            Set<String> dependencies = new TreeSet<>();
            graph.put(source, dependencies);
            for (String target : targets) {
                if (!allowed(source, target)) {
                    violations.add(source + " -> " + target);
                }
                String owner = target;
                while (owner.contains(".") && !references.containsKey(owner)) {
                    owner = owner.substring(0, owner.lastIndexOf('.'));
                }
                if (references.containsKey(owner) && !owner.equals(source)) {
                    dependencies.add(owner);
                }
            }
        });
        Map<String, Set<String>> domains = new TreeMap<>();
        graph.forEach((source, targets) -> {
            if (!within(source, "core.module")) return;
            String domain = domainOf(source);
            Set<String> dependencies = domains.computeIfAbsent(domain, _ -> new TreeSet<>());
            targets.stream()
                    .filter(target -> within(target, "core.module"))
                    .map(ArchitectureTests::domainOf)
                    .filter(target -> !target.equals(domain))
                    .forEach(dependencies::add);
        });
        for (var dependencies : List.of(graph, domains)) {
            Set<String> visited = new HashSet<>();
            for (String name : dependencies.keySet()) {
                checkCycles(name, dependencies, visited, new LinkedHashSet<>(), violations);
            }
        }
        assertThat(violations).as("Unexpected dependencies and package cycles").isEmpty();
    }

    private void readModule(Path dir, String parent) throws Exception {
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document pom = factory.newDocumentBuilder().parse(dir.resolve("pom.xml").toFile());
        String id = xpath.evaluate("/project/artifactId", pom).strip();
        if (parent != null) {
            assertThat(xpath.evaluate("/project/parent/artifactId", pom).strip()).as("%s parent", id)
                    .isEqualTo(parent);
        }
        assertThat(modules).as(dir.toString()).doesNotContainKey(id);
        boolean aggregator = "pom".equals(xpath.evaluate("/project/packaging", pom).strip());
        modules.put(id, new MavenModule(id, dir, pom, aggregator));
        if (!aggregator) return;
        Set<Path> declared = new TreeSet<>();
        for (Node child : xpath.evaluateExpression("/project/modules/module", pom, XPathNodes.class)) {
            Path path = dir.resolve(child.getTextContent().strip()).normalize();
            declared.add(path);
            readModule(path, id);
        }
        try (var children = Files.list(dir)) {
            List<Path> found = children
                    .filter(child -> !Set.of("target", "workspace").contains(child.getFileName().toString()))
                    .filter(child -> Files.isRegularFile(child.resolve("pom.xml")))
                    .toList();
            assertThat(declared).as("%s modules", id).containsExactlyInAnyOrderElementsOf(found);
        }
    }

    private Map<String, Set<String>> productionReferences() throws IOException {
        Map<Path, String> sources = new TreeMap<>();
        for (MavenModule module : modules.values()) {
            Path root = module.dir().resolve("src/main/java");
            if (!Files.isDirectory(root) && module.aggregator()) continue;
            try (var files = Files.walk(root)) {
                List<Path> java = files.filter(path -> path.toString().endsWith(".java")).toList();
                assertThat(java).as("%s sources", module.id()).isNotEmpty();
                for (Path file : java) {
                    sources.put(file, module.namespace());
                }
            }
        }

        var qualifiedNames = new QualifiedNames();
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        Map<String, Set<String>> references = new TreeMap<>();
        try (var files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, files, diagnostics, List.of("-proc:none"),
                    null, files.getJavaFileObjectsFromPaths(sources.keySet()));
            for (CompilationUnitTree unit : task.parse()) {
                Path file = Path.of(unit.getSourceFile().toUri());
                assertThat(unit.getPackageName()).as("%s requires a named package", file).isNotNull();
                String pkg = unit.getPackageName().toString();
                assertThat(within(pkg, GROUP)).as("%s package: %s", file, pkg).isTrue();
                String source = pkg.equals(GROUP) ? "launcher" : pkg.substring(ROOT.length());
                assertThat(file.getParent().endsWith(pkg.replace('.', '/'))).as("%s package path", file).isTrue();
                if (within(source, "core.module")) {
                    for (var declaration : unit.getTypeDecls()) {
                        if (declaration instanceof ClassTree type) {
                            businessTypes.add(pkg + "." + type.getSimpleName());
                        }
                    }
                }
                String namespace = sources.get(file);
                assertThat(within(source, namespace)).as("%s should belong to %s", file, namespace).isTrue();
                Set<String> targets = references.computeIfAbsent(source, _ -> new TreeSet<>());
                for (ImportTree item : unit.getImports()) {
                    String name = item.getQualifiedIdentifier().toString();
                    if (name.startsWith(ROOT)) {
                        targets.add(name.substring(ROOT.length()));
                    } else if (namespace.equals("spi")) {
                        assertThat(name).as(file.toString()).startsWith("java.");
                    }
                }
                qualifiedNames.scan(unit.getPackageAnnotations(), targets);
                qualifiedNames.scan(unit.getTypeDecls(), targets);
            }
        }
        assertThat(diagnostics.getDiagnostics()).filteredOn(d -> d.getKind() == Diagnostic.Kind.ERROR).isEmpty();
        return references;
    }

    private Set<String> childPackages(String parent) {
        Set<String> names = new TreeSet<>();
        for (String pkg : references.keySet()) {
            if (!pkg.startsWith(parent + ".")) continue;
            String child = pkg.substring(parent.length() + 1);
            names.add(child.split("\\.", 2)[0]);
        }
        return names;
    }

    private static String domainOf(String pkg) {
        int end = pkg.indexOf('.', "core.module.".length());
        return end == -1 ? pkg : pkg.substring(0, end);
    }

    private static boolean allowed(String source, String target) {
        if (within(source, "api")) return within(target, "api") || within(target, "spi");
        if (within(target, "api")) {
            return within(source, "core") || within(source, "console") || source.startsWith("plugin.");
        }
        if (within(target, "core.platform.persistence.mapper") || within(target, "core.platform.persistence.row")) {
            return within(source, "core.module") || within(source, "core.platform.persistence");
        }
        if (within(source, "core.platform")) return within(target, "core.platform");
        if (within(target, "spi")) return true;
        if (within(source, "spi")) return false;
        if (within(source, "core.module")) {
            return within(target, "core.module") || within(target, "core.platform");
        }
        if (within(source, "core")) return within(target, "core");
        if (within(source, "console") || within(source, "launcher")) {
            return within(target, "core") || within(target, "console");
        }
        if (source.startsWith("adapter.") || source.startsWith("plugin.")) {
            String[] parts = source.split("\\.", 3);
            return within(target, parts[0] + "." + parts[1]);
        }
        return false;
    }

    private static boolean within(String name, String root) {
        return name.equals(root) || name.startsWith(root + ".");
    }

    private static void checkCycles(String name, Map<String, Set<String>> graph, Set<String> visited,
                                    Set<String> path, List<String> violations) {
        if (path.contains(name)) {
            violations.add(String.join(" -> ", path) + " -> " + name);
            return;
        }
        if (!visited.add(name)) return;
        path.add(name);
        for (String dependency : graph.get(name)) {
            checkCycles(dependency, graph, visited, path, violations);
        }
        path.remove(name);
    }

    // ════ Source model ════════════

    private record MavenModule(String id, Path dir, Document pom, boolean aggregator) {
        String namespace() {
            return id.replace('-', '.');
        }
    }

    // 只检查语法树中的限定名，忽略字符串和注释里的示例。
    private static class QualifiedNames extends TreeScanner<Void, Set<String>> {
        @Override
        public Void visitMemberSelect(MemberSelectTree tree, Set<String> targets) {
            String name = tree.toString();
            if (name.startsWith(ROOT) && PROJECT_NAME.matcher(name).matches()) {
                targets.add(name.substring(ROOT.length()));
                return null;
            }
            return super.visitMemberSelect(tree, targets);
        }
    }
}
