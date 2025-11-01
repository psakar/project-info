package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.Gson;

/**
 * Gradle variant of {@link MavenFactCollector}. Produces the same facts in the same format.
 */
public class GradleFactCollector implements FactCollector {
    public static final String ID = "gradle";

    private static final List<String> BUILD_FILES = List.of("settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts");
    private static final String INIT_SCRIPT = "/gradle-facts.init.gradle";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        if (BUILD_FILES.stream().noneMatch(file -> Files.exists(projectFolder.resolve(file)))) {
            return Map.of();
        }
        Map<String, Object> facts = new LinkedHashMap<>();
        try {
            Path workFolder = Files.createTempDirectory("gradle.facts");
            try {
                int exitCode = executeGradle(configuration, projectFolder.toAbsolutePath(), workFolder);
                if (exitCode != 0) {
                    System.out.println("    Gradle failed with exit code " + exitCode + ", facts may be incomplete");
                }
                facts.putAll(mergeProjectFacts(readProjectFacts(workFolder)));
            } finally {
                delete(workFolder);
            }
        } catch (IOException e) {
            System.out.println("    Unable to collect gradle facts - " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return createResult(getId(), facts);
    }

    private int executeGradle(Configuration configuration, Path projectFolder, Path workFolder) throws IOException, InterruptedException {
        Path initScript = workFolder.resolve("facts.init.gradle");
        try (InputStream input = GradleFactCollector.class.getResourceAsStream(INIT_SCRIPT)) {
            if (input == null) {
                throw new IOException("Missing resource " + INIT_SCRIPT);
            }
            Files.copy(input, initScript, StandardCopyOption.REPLACE_EXISTING);
        }

        List<String> command = List.of(
                findExecutable(configuration, projectFolder),
                "-q",
                "--continue",
                "-Dorg.gradle.configuration-cache=false",
                "-Dorg.gradle.unsafe.configuration-cache=false",
                "-DprojectInfo.outputDir=" + workFolder,
                "-I", initScript.toString(),
                "projectInfoFacts");

        ProcessBuilder processBuilder = new ProcessBuilder(command)
                .directory(projectFolder.toFile())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        String javaHome = configuration.getValue("JAVA_HOME", null);
        if (javaHome != null && !javaHome.isBlank()) {
            processBuilder.environment().put("JAVA_HOME", javaHome);
        }
        String options = configuration.getValue(ID + ".options", null);
        if (options != null && !options.isBlank()) {
            processBuilder.environment().put("GRADLE_OPTS", options);
        }
        return processBuilder.start().waitFor();
    }

    /** gradle.path, then GRADLE_HOME, then the project wrapper, then gradle on PATH. */
    private String findExecutable(Configuration configuration, Path projectFolder) {
        String path = configuration.getValue(ID + ".path", null);
        if (path != null && !path.isBlank()) {
            return path;
        }
        String gradleHome = configuration.getValue("GRADLE_HOME", null);
        if (gradleHome != null && !gradleHome.isBlank()) {
            // absolute, because gradle is started in the project folder
            return Path.of(gradleHome, "bin", "gradle").toAbsolutePath().toString();
        }
        Path wrapper = projectFolder.resolve("gradlew");
        return Files.isExecutable(wrapper) ? wrapper.toString() : "gradle";
    }

    private static List<ProjectFacts> readProjectFacts(Path workFolder) throws IOException {
        List<Path> files;
        try (Stream<Path> paths = Files.list(workFolder)) {
            files = paths.filter(p -> p.toString().endsWith(".json")).collect(Collectors.toList());
        }
        List<ProjectFacts> result = new ArrayList<>();
        for (Path file : files) {
            try (Reader reader = Files.newBufferedReader(file)) {
                result.add(new Gson().fromJson(reader, ProjectFacts.class));
            }
        }
        result.sort(Comparator.comparing(p -> p.path));
        return result;
    }

    private static Map<String, Object> mergeProjectFacts(List<ProjectFacts> projects) {
        List<String> modules = new ArrayList<>();
        TreeSet<String> dependencies = new TreeSet<>();
        TreeSet<String> testDependencies = new TreeSet<>();
        Map<String, String> properties = new LinkedHashMap<>();
        // projects are sorted by path, so the root project is first and its properties win
        for (ProjectFacts project : projects) {
            if (!project.directory.isBlank()) {
                modules.add(project.directory);
            }
            dependencies.addAll(project.dependencies);
            testDependencies.addAll(project.testDependencies);
            project.properties.forEach(properties::putIfAbsent);
        }
        Map<String, Object> facts = new LinkedHashMap<>();
        if (!modules.isEmpty()) {
            facts.put("modules", modules);
        }
        if (!dependencies.isEmpty()) {
            facts.put(MavenFactCollector.DependencyScope.COMPILE.getKey(), new ArrayList<>(dependencies));
        }
        if (!testDependencies.isEmpty()) {
            facts.put(MavenFactCollector.DependencyScope.TEST.getKey(), new ArrayList<>(testDependencies));
        }
        if (!properties.isEmpty()) {
            facts.put("properties", properties);
        }
        return facts;
    }

    private static void delete(Path folder) throws IOException {
        try (Stream<Path> paths = Files.walk(folder)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    private static class ProjectFacts {
        String path;
        String directory;
        List<String> dependencies;
        List<String> testDependencies;
        Map<String, String> properties;
    }
}
