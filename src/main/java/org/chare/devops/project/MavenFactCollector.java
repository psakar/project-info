package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.AllArgsConstructor;

public class MavenFactCollector implements FactCollector {
    public enum DependencyScope {
        COMPILE("dependencies"),
        TEST("testDependencies");

        private final String key;

        DependencyScope(String key) {
            this.key = key;
        }

        public String getKey() {
            return key;
        }
    }
    static String findDependency(Map<String, Object> collectedFacts, String jarName) {
        return findDependency(collectedFacts, jarName, DependencyScope.COMPILE);
    }

    static String findTestDependency(Map<String, Object> collectedFacts, String jarName) {
        return findDependency(collectedFacts, jarName, DependencyScope.TEST);
    }

    private static String findDependency(Map<String, Object> collectedFacts, String jarName, DependencyScope scope) {
        return Stream.of("maven", GradleFactCollector.ID)
                .map(id -> (Map<String, Object>) collectedFacts.get(id))
                .filter(facts -> facts != null && facts.containsKey(scope.getKey()))
                .flatMap(facts -> ((List<String>) facts.get(scope.getKey())).stream())
                .filter(k -> k.startsWith(jarName))
                .findFirst()
                .orElse(null);
    }

    static String readVersion(String k) {
        if (k == null) {
            return null;
        }
        String[] parts = k.split(":");
        return parts.length >= 4 ? parts[3] : null;
    }

    @Override
    public String getId() {
        return "maven";
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Path pomFilePath = projectFolder.resolve("pom.xml");
        if (!Files.exists(pomFilePath)) {
            return Map.of();
        }
        String javaHome = configuration.getValue("JAVA_HOME", null);
        String mavenHome = configuration.getValue("MVN_HOME", null);
        String mavenExecutableDefault = mavenHome == null || mavenHome.isBlank() ? "mvn" : mavenHome + "/bin/mvn";
        String mavenExecutable = readConfigValue(configuration, "path", mavenExecutableDefault);
        String mavenOptions = readConfigValue(configuration, "options", null);
        String mavenSettings = readConfigValue(configuration, "settings", null);
        Map<String, String> mavenEnv = new HashMap<>();
        if (mavenOptions != null && !mavenOptions.isBlank()) {
            mavenEnv.put("MAVEN_OPTS", mavenOptions);
        }
        if (javaHome != null && !javaHome.isBlank()) {
            mavenEnv.put("JAVA_HOME", javaHome);
        }
        Map<String, Object> facts = new HashMap<>();
        try {
            facts.putAll(processListModulesResult(executeMavenTaskWithStdout("mvn.modules", ".txt", mavenExecutable, mavenEnv, mavenSettings, pomFilePath, MavenFactCollector::createListModulesCommand), projectFolder));
            facts.putAll(executeMavenTask("mvn.dependency-tree", ".txt", mavenExecutable, mavenEnv, mavenSettings, pomFilePath, outputFile2 -> createDependencyTreeTaskCommand(outputFile2, "compile"), (taskResult, outputFile) -> processDependencyResult(taskResult, outputFile, DependencyScope.COMPILE)));
            facts.putAll(executeMavenTask("mvn.test-dependency-tree", ".txt", mavenExecutable, mavenEnv, mavenSettings, pomFilePath, outputFile1 -> createDependencyTreeTaskCommand(outputFile1, "test"), (taskResult, outputFile) -> processDependencyResult(taskResult, outputFile, DependencyScope.TEST)));
            facts.putAll(executeMavenTask("mvn.properties", ".txt", mavenExecutable, mavenEnv, mavenSettings, pomFilePath, MavenFactCollector::createPropertiesTaskCommand, this::processPropertiesTaskResult));
        } catch (IOException | InterruptedException e) {
            // Silently ignore execution errors
        }
        return createResult(getId(), facts);
    }

    private String readConfigValue(Configuration configuration, String key, String defaultValue) {
        return configuration.getValue(getId() + "." + key, defaultValue);
    }

    private Map<String, Object> executeMavenTask(String outputFilePrefix, String outputFileSuffix, String mavenExecutable, Map<String, String> mavenEnv, String mavenSettings, Path pomFilePath, Function<Path, List<String>> createCommandFunc, BiFunction<Integer, Path, Map<String, Object>> processCommandResultFunc) throws IOException, InterruptedException {
        ExecuteMavenTaskResult taskResult = executeMavenTask(outputFilePrefix, outputFileSuffix, mavenExecutable, mavenEnv, mavenSettings, pomFilePath, createCommandFunc);
        return processCommandResultFunc.apply(taskResult.result, taskResult.outputFile);
    }

    private ExecuteMavenTaskResult executeMavenTask(String outputFilePrefix, String outputFileSuffix, String mavenExecutable, Map<String, String> mavenEnv, String mavenSettings, Path pomFilePath, Function<Path, List<String>> createCommandFunc) throws IOException, InterruptedException {
        Path outputFile = Files.createTempFile(outputFilePrefix, outputFileSuffix);
        outputFile.toFile().deleteOnExit();
        List<String> command = createCommandFunc.apply(outputFile);
        int result = executeMaven(mavenExecutable, mavenEnv, mavenSettings, pomFilePath, command);
        return new ExecuteMavenTaskResult(result, outputFile);
    }

    private ExecuteMavenTaskResult executeMavenTaskWithStdout(String outputFilePrefix, String outputFileSuffix, String mavenExecutable, Map<String, String> mavenEnv, String mavenSettings, Path pomFilePath, Function<Path, List<String>> createCommandFunc) throws IOException, InterruptedException {
        Path outputFile = Files.createTempFile(outputFilePrefix, outputFileSuffix);
        outputFile.toFile().deleteOnExit();
        List<String> command = createCommandFunc.apply(outputFile);
        int result = executeMaven(mavenExecutable, mavenEnv, mavenSettings, pomFilePath, command, outputFile);
        return new ExecuteMavenTaskResult(result, outputFile);
    }

    @AllArgsConstructor
    static class ExecuteMavenTaskResult {
        final int result;
        final Path outputFile;
    }

    private static List<String> createDependencyTreeTaskCommand(Path outputFile, String scope) {
        List<String> command = new ArrayList<>();
        command.add("dependency:tree");
        command.add("-DoutputFile=" + outputFile);
        command.add("-Dscope=" + scope);
        command.add("-DoutputType=dot");
        return command;
    }

    private Map<String, Object> processDependencyResult(int taskResult, Path outputFile, DependencyScope scope) {
        Map<String, Object> facts = new HashMap<>();
        if (taskResult != 0) {
            return facts;
        }
        List<String> dependencies = readDependencies(outputFile);
        if (dependencies != null && !dependencies.isEmpty()) {
            facts.put(scope.getKey(), dependencies);
        }
        return facts;
    }

    private static List<String> createPropertiesTaskCommand(Path outputFile) {
        List<String> command = new ArrayList<>();
        command.add("-q");
        command.add("-DforceStdout");
        command.add("help:evaluate");
        command.add("-Dexpression=project.properties");
        command.add("-Doutput=" + outputFile);
        return command;
    }
    private static List<String> createListModulesCommand(Path outputFile) {
        List<String> command = new ArrayList<>();
        command.add("-q");
        command.add("--also-make");
        command.add("exec:exec");
        command.add("-Dexec.executable=pwd");
        return command;
    }

    private Map<String, Object> processPropertiesTaskResult(int taskResult, Path outputFile) {
        Map<String, Object> facts = new HashMap<>();
        if (taskResult != 0) {
            return facts;
        }
        Map<String, String> properties = readProperties(outputFile);
        if (properties != null && !properties.isEmpty()) {
            facts.put("properties", properties);
        }
        return facts;
    }

    private Map<String, Object> processListModulesResult(ExecuteMavenTaskResult taskResult, Path projectFolder) {
        Map<String, Object> facts = new HashMap<>();
        if (taskResult.result != 0) {
            return facts;
        }
        String absolutePath = projectFolder.toAbsolutePath().toString();
        List<String> modules = readTextFile(taskResult.outputFile);
        if (modules != null && !modules.isEmpty()) {
            int length = absolutePath.length();
            facts.put("modules", modules.stream()
                    .map(s -> s.startsWith(absolutePath) ? s.substring(length) : s)
                    .map(s -> s.startsWith("/") ? s.substring(1) : s)
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toList())
            );
        }
        return facts;
    }

    private int executeMaven(String mavenExecutable, Map<String, String> env, String mavenSettings, Path pomFilePath, List<String> commands) throws IOException, InterruptedException {
        Path stdOutFile = Files.createTempFile("mvn.out", ".txt");
        stdOutFile.toFile().deleteOnExit();
        return executeMaven(mavenExecutable, env, mavenSettings, pomFilePath, commands, stdOutFile);
    }

    private int executeMaven(String mavenExecutable, Map<String, String> env, String mavenSettings, Path pomFilePath, List<String> commands, Path stdOutFile) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(mavenExecutable);
        if (mavenSettings != null && !mavenSettings.isBlank()) {
            command.add("-s");
            command.add(mavenSettings);
        }
        command.add("-f");
        command.add(pomFilePath.toString());
        command.addAll(commands);

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(pomFilePath.getParent().toFile());
        processBuilder.environment().putAll(env);

        Path errorFile = Files.createTempFile("mvn.err", ".txt");
        errorFile.toFile().deleteOnExit();

        processBuilder.redirectOutput(stdOutFile.toFile());
        processBuilder.redirectError(errorFile.toFile());

        Process process = processBuilder.start();
        process.waitFor();

        return process.exitValue();
    }

    private static List<String> readDependencies(Path file) {
        List<String> lines = readTextFile(file);
        if (!(lines.isEmpty() || lines.size() == 1)) {
            lines = lines.subList(1, lines.size() - 1);
        }
        lines = lines.stream()
                .map(MavenFactCollector::parseDependencyLine)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return lines;
    }

    private static Map<String, String> readProperties(Path file) {
        List<String> lines = readTextFile(file);
        if (!(lines.isEmpty() || lines.size() == 1)) {
            lines = lines.subList(1, lines.size() - 1);
        }
        BinaryOperator<String> mergeFunction = (existing, replacement) -> replacement;
        return lines.stream()
                .sorted()
                .map(MavenFactCollector::parsePropertyLine)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(KeyValue::getKey, KeyValue::getValue, mergeFunction, LinkedHashMap::new));
    }

    static List<String> readTextFile(Path file) {
        List<String> lines = null;
        try {
            lines = Files.readAllLines(file);
        } catch (IOException e) {
            throw new RuntimeException("Read text file " + file + " error " + e.getMessage(), e);
        }
        return lines;
    }

    private static String parseDependencyLine(String line) {
        line = line.trim();
        int startIndex = line.indexOf("->");
        if (startIndex > 0) {
            line = line.substring(startIndex + 2).trim();
        }
        if (line.endsWith(";")) {
            line = line.substring(0, line.length() - 1).trim();
        }
        line = line.trim();
        if (line.startsWith("\"") && line.endsWith("\"")) {
            line = line.substring(1, line.length() - 1).trim();
        }
        if (line.endsWith(":compile")) {
            line = line.substring(0, line.length() - ":compile".length()).trim();
        }
        return line.trim();
    }
    private static KeyValue parsePropertyLine(String line) {
        line = line.trim();
        int index = line.indexOf("<");
        if (index < 0) {
            return null;
        }
        String key = null;
        int startIndex = line.indexOf(">");
        if (startIndex < 0) {
            return null;
        }
        key = line.substring(index + 1, startIndex).trim();
        line = line.substring(startIndex + 1).trim();
        int endIndex = line.indexOf("<");
        if (endIndex > 0) {
            line = line.substring(0, endIndex).trim();
        }
        String value =  line.trim();
        return new KeyValue(key, value);
    }

    static class KeyValue {
        final String key;
        final String value;

        KeyValue(String key, String value) {
            this.key = key;
            this.value = value;
        }

        String getKey() {
            return key;
        }

        String getValue() {
            return value;
        }
    }
}
