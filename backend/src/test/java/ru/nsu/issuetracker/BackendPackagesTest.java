package ru.nsu.issuetracker;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

class BackendPackagesTest {
    private static final Map<String, Set<String>> DESIGN = Map.ofEntries(
            entry("auth", Set.of("security", "user", "web")),
            entry("history", Set.of("security", "user")),
            entry("invitation", Set.of("history", "notification", "project", "projectaccess", "security", "user")),
            entry("notification", Set.of()),
            entry("project", Set.of("history", "security", "web")),
            entry("projectaccess", Set.of("history", "project", "security")),
            entry("security", Set.of("web")),
            entry("task", Set.of("history", "project", "security", "taskmanagement")),
            entry("taskboard", Set.of("project", "taskmanagement", "workflow")),
            entry("taskmanagement", Set.of("history", "project", "projectaccess", "security", "user", "web", "workflow")),
            entry("user", Set.of()),
            entry("web", Set.of()),
            entry("workflow", Set.of("history", "project")));

    @Test
    void dependenciesMatchBackendPackages() throws Exception {
        var classes = Path.of(IssueTrackerApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var output = new StringWriter();
        var writer = new PrintWriter(output);
        var jdeps = ToolProvider.findFirst("jdeps").orElseThrow();
        int result = jdeps.run(writer, writer, "-verbose:package", "-filter:none", classes.toString());
        assertThat(result).withFailMessage(output::toString).isZero();

        var root = Pattern.quote(IssueTrackerApplication.class.getPackageName() + ".");
        var name = root + "(\\w+)\\S*";
        var dependency = Pattern.compile(name + "\\s+->\\s+" + name).matcher(output.toString());
        var actual = new HashMap<String, Set<String>>();
        while (dependency.find()) {
            String from = dependency.group(1);
            String to = dependency.group(2);
            var targets = actual.computeIfAbsent(from, key -> new HashSet<>());
            actual.computeIfAbsent(to, key -> new HashSet<>());
            if (!from.equals(to)) {
                targets.add(to);
            }
        }
        assertThat(actual).containsExactlyInAnyOrderEntriesOf(DESIGN);
    }
}
