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
import java.util.Set;
import java.util.TreeSet;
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

    private static final Set<String> ALLOWED_ENV_VARS;

    static {
        Set<String> allowed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        allowed.addAll(Arrays.asList(
                // Core Java & Gradle (keep GRADLE_USER_HOME so CI caches still hit)
                "PATH",
                "JAVA_HOME",
                "GRADLE_USER_HOME",
                "GRADLE_RO_DEP_CACHE",

                // Unix / macOS basics & UTF-8 locale
                "HOME",
                "USER",
                "LOGNAME",
                "TMPDIR",
                "LANG",
                "LC_ALL",

                // Windows essentials (required for Winsock, process spawning, and temp dirs)
                "SystemRoot",
                "WINDIR",
                "COMSPEC",
                "PATHEXT",
                "USERPROFILE",
                "APPDATA",
                "LOCALAPPDATA",
                "PROGRAMDATA",
                "TEMP",
                "TMP",
                "NUMBER_OF_PROCESSORS",
                "PROCESSOR_ARCHITECTURE"
        ));
        ALLOWED_ENV_VARS = Collections.unmodifiableSet(allowed);
    }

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
        env.keySet().removeIf(key -> !isAllowedEnvironmentVariable(key));

        GradleRunner gradleRunner = GradleRunner.create()
                .withPluginClasspath()
                .withEnvironment(env)
                .withProjectDir(testProjectDir.getRoot())
                .withGradleVersion(gradleVersion)
                .forwardOutput();

        List<String> agentOpts = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(arg -> arg.startsWith("-javaagent:"))
                .map(this::resolveAgentArg)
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

    protected boolean isAllowedEnvironmentVariable(String key) {
        return ALLOWED_ENV_VARS.contains(key);
    }

    private String resolveAgentArg(String arg) {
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

        String resolved = Path.of(System.getProperty("user.dir"))
                .toAbsolutePath()
                .normalize()
                .resolve(destPath)
                .normalize()
                .toString()
                .replace('\\', '/');

        return matcher.replaceFirst(Matcher.quoteReplacement(matcher.group(1) + resolved));
    }
}