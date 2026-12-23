package be.vbgn.gradle.devconventions.integration;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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

        GradleRunner gradleRunner = GradleRunner.create()
                .withPluginClasspath()
                // This clears all environment variables, including ones set by CI
                // (Because we do some things with CI detection)
                .withEnvironment(new HashMap<>())
                .withProjectDir(testProjectDir.getRoot())
                .withGradleVersion(gradleVersion)
                .forwardOutput();

        // Configure java commandline options so integration tests are run with coverage information
        // On Windows, ProcessHandle.current().info().arguments() is empty; fall back to commandLine()
        List<String> rawArgs = ProcessHandle.current().info().arguments()
                .map(Arrays::asList)
                .orElseGet(() -> ProcessHandle.current().info().commandLine()
                        .map(cmd -> Arrays.asList(cmd.split("\\s+")))
                        .orElse(Collections.emptyList()));

        List<String> agentOpts = rawArgs.stream()
                .filter(arg -> arg.startsWith("-javaagent"))
                .map(agent -> agent.replace("build/", System.getProperty("user.dir").replace('\\', '/') + "/build/"))
                .collect(Collectors.toList());
        ((DefaultGradleRunner) gradleRunner).withJvmArguments(agentOpts);

        // Add additional plugins to the classpath
        List<File> pluginClasspath = new ArrayList<>(gradleRunner.getPluginClasspath());
        String additionalClassPaths = System
                .getProperty("be.vbgn.gradle.devconventions.integration.additionalPluginClasspath");
        if (additionalClassPaths != null && !additionalClassPaths.isEmpty()) {
            String[] additionalClassPathsSplit = additionalClassPaths.split(java.util.regex.Pattern.quote(File.pathSeparator));
            pluginClasspath.addAll(Arrays.stream(additionalClassPathsSplit).map(File::new).collect(
                    Collectors.toSet()));
        }
        gradleRunner.withPluginClasspath(pluginClasspath);

        return gradleRunner;
    }
}
