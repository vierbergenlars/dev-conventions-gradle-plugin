package be.vbgn.gradle.devconventions.integration;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.URISyntaxException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.io.FileUtils;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.internal.DefaultGradleRunner;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameter;
import org.junit.runners.Parameterized.Parameters;

@RunWith(Parameterized.class)
public abstract class AbstractIntegrationTest {

    private static final Pattern DESTFILE_PATTERN = Pattern.compile("(destfile=)([^,]+)");

    protected final Path integrationTests;

    {
        try {
            integrationTests = Paths.get(AbstractIntegrationTest.class.getResource("x").toURI()).getParent();
        } catch (URISyntaxException e) {
            throw new RuntimeException(e);
        }
    }

    @Parameters(name = "Gradle v{0}")
    public static Collection<Object[]> testData() {
        String[] gradleVersions = new String[]{
                "8.14.9",
                "9.9.4",
        };

        List<Object[]> parameters = new ArrayList<>();

        for (String gradleVersion : gradleVersions) {
            parameters.add(new Object[]{gradleVersion});
        }

        // Shuffle versions so not all parallel tests are in contention for a daemon of the same version
        Collections.shuffle(parameters);
        return parameters;
    }

    @Parameter(0)
    public String gradleVersion;

    @Rule
    public final TemporaryFolder testProjectDir = new TemporaryFolder();

    protected GradleRunner createGradleRunner(Path projectFolder) throws IOException {
        FileUtils.copyDirectory(projectFolder.toFile(), testProjectDir.getRoot());

        Map<String, String> env = new HashMap<>(System.getenv());
        env.keySet().removeIf(key ->
                key.equals("CI")
                        || key.startsWith("GITHUB_")
                        || key.startsWith("GITLAB_")
                        || key.startsWith("TF_")
                        || key.startsWith("JENKINS_")
                        || key.startsWith("BUILDKITE"));

        GradleRunner gradleRunner = GradleRunner.create()
                .withPluginClasspath()
                .withEnvironment(env)
                .withProjectDir(testProjectDir.getRoot())
                .withGradleVersion(gradleVersion)
                .forwardOutput();

        String projectRoot = Path.of(System.getProperty("user.dir"))
                .toAbsolutePath()
                .normalize()
                .toString()
                .replace('\\', '/');

        List<String> agentOpts = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(arg -> arg.startsWith("-javaagent:"))
                .map(arg -> resolveAgentArg(arg, projectRoot))
                .collect(Collectors.toList());

        if (!agentOpts.isEmpty()) {
            ((DefaultGradleRunner) gradleRunner).withJvmArguments(agentOpts);
        }

        List<File> pluginClasspath = new ArrayList<>(gradleRunner.getPluginClasspath());
        String additionalClassPaths = System
                .getProperty("be.vbgn.gradle.devconventions.integration.additionalPluginClasspath");
        if (additionalClassPaths != null && !additionalClassPaths.isEmpty()) {
            String[] additionalClassPathsSplit = additionalClassPaths.split(
                    java.util.regex.Pattern.quote(File.pathSeparator));
            pluginClasspath.addAll(Arrays.stream(additionalClassPathsSplit)
                    .map(File::new)
                    .collect(Collectors.toSet()));
        }
        gradleRunner.withPluginClasspath(pluginClasspath);

        return gradleRunner;
    }

    private String resolveAgentArg(String arg, String projectRoot) {
        Matcher matcher = DESTFILE_PATTERN.matcher(arg);
        if (!matcher.find()) {
            return arg;
        }

        String destfile = matcher.group(2).trim();
        Path destPath;
        try {
            destPath = Path.of(destfile);
        } catch (InvalidPathException e) {
            return arg;
        }

        if (destPath.isAbsolute()) {
            return arg;
        }

        String resolved = Path.of(projectRoot)
                .resolve(destPath)
                .normalize()
                .toString()
                .replace('\\', '/');

        return matcher.replaceFirst(Matcher.quoteReplacement(matcher.group(1) + resolved));
    }
}
