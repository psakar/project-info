package org.chare.devops.project;

import static java.nio.file.Files.newBufferedReader;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;

public class ProjectInfo implements Configuration, FactCollector {
    Collection<FactCollector> factCollectors = List.of(
            new GitFactCollector(),
            new MavenFactCollector(),
            new GradleFactCollector(),
            new LombokFactCollector(),
            new JavaFactCollector(),
            new SwaggerFactCollector(),
            new LiquibaseFactCollector(),
            new TestContainersFactCollector(),
            new RuntimeFactCollector(),
            new DatabaseFactCollector(),
            new JdbiFactCollector()
    );
    public void run() {
        Collection<String> projects = findProjectList();
        List<String> excludedFacts = convertToList(getValue("EXCLUDED_FACTS", "path"));
        String outputFormat = getValue("OUTPUT_FORMAT", "json");
        String outputFile = getValue("OUTPUT_FILE", "result.json");
        Path outputPath = outputFile == null || outputFile.isEmpty() ? null : Paths.get(outputFile);
        List<Object> result = new ArrayList<>();
        projects.forEach(projectFolder -> {
                System.out.println("Collecting facts for project in folder " + projectFolder);
                Map<String, Object> projectInfo = collectFacts(this, Paths.get(projectFolder), Map.of());
                excludedFacts.forEach(projectInfo::remove);
                result.add(projectInfo);
            }
        );
        String json = new GsonBuilder().setPrettyPrinting().create().toJson(result);
        if (outputPath != null) {
            writeToFile(outputPath, json);
            System.out.println("Writing output to file " + outputPath.toAbsolutePath());
        } else {
            System.out.println(json);
        }
    }

    private static void writeToFile(Path outputPath, String json) {
        try {
            Files.writeString(outputPath, json);
        } catch (IOException e) {
            throw new RuntimeException("Error while writing output to file " + outputPath + " - " + e.getMessage(), e);
        }
    }

    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> initialFacts) {
        String cacheFolder = configuration.getValue("CACHE_FOLDER", getTempFolder());
        Map<String, Object> facts = new LinkedHashMap<>(initialFacts);
        String folder = projectFolder.getFileName().toString();
        facts.put("folder", folder);
        facts.put("path", projectFolder.toString());
        for (FactCollector collector : factCollectors) {
            String collectorId = collector.getId();
            System.out.println("  Collecting " + collectorId + " facts");
            Map<String, Object> cachedFacts = null;
            boolean cacheEnabled = Boolean.parseBoolean(configuration.getValue(collectorId + ".cache.enabled", "false"));
            if (cacheEnabled) {
                Path cacheFile = cacheFilePath(cacheFolder, collectorId, folder);
                if (cacheFile.toFile().exists()) {
                    cachedFacts = readFromCache(cacheFile);
                    System.out.println("    Facts for " + collectorId + " read from cache " + cacheFile);
                }
            }
            Map<String, Object> collectedFacts = cachedFacts != null ? cachedFacts : collector.collectFacts(configuration, projectFolder, facts);
            facts.putAll(collectedFacts);
            if (cacheEnabled && cachedFacts == null) {
                Path cacheFile = cacheFilePath(cacheFolder, collectorId, folder);
                writeToCache(collectedFacts, cacheFile);
                System.out.println("    Facts for " + collectorId + " written to cache " + cacheFile);
            }
        }
        return facts;
    }

    private static Path cacheFilePath(String cacheFolder, String collectorId, String folder) {
        return Paths.get(cacheFolder, collectorId + "." + folder + ".json").toAbsolutePath();
    }

    private Map<String, Object> readFromCache(Path file) {
        try (Reader reader = newBufferedReader(file, Charset.forName("UTF-8"))) {
            return new GsonBuilder().create().fromJson(reader, Map.class);
        } catch (IOException e) {
            throw new RuntimeException("Read from cache " + file + " error - " + e.getMessage(), e);
        }
    }

    private static void writeToCache(Map<String, Object> collectedFacts, Path cacheFile) {
        try {
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(collectedFacts);
            Files.writeString(cacheFile, json);
        } catch (IOException e) {
            throw new RuntimeException("Error while writing cache file " + cacheFile + " - " + e.getMessage(), e);
        }
    }

    private String getTempFolder() {
        return System.getProperty("java.io.tmpdir");
    }

    private Collection<String> findProjectList() {
        String repositoriesFolder = getValue("REPOSITORIES_FOLDER", ".");
        String projectList = getValue("PROJECT_LIST", "");
        String excludedProjectList = getValue("EXCLUDED_PROJECTS", ".idea");
        Collection<String> excludedProjecs = convertToList(excludedProjectList);
        Collection<String> projects = convertToList(projectList);
        if (projects.isEmpty()) {
            projects = findProjects(repositoriesFolder, excludedProjecs);
        }
        projects.removeAll(excludedProjecs);
        return projects;
    }

    private Collection<String> findProjects(String repositoriesFolder, Collection<String> excludedProjecs) {
        Path rootPath = Paths.get(repositoriesFolder).normalize().toAbsolutePath();
        try (Stream<Path> paths = Files.list(rootPath)) {
            return paths
                    .filter(Files::isDirectory)
                    .filter(p -> !p.toAbsolutePath().equals(rootPath))
                    .filter(p -> !excludedProjecs.contains(p.getFileName().toString()))
                    .map(Path::toAbsolutePath)
                    .map(Path::toString)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Error while reading subfolders of " + repositoriesFolder + " - " + e.getMessage(), e);
        }
    }

    private static List<String> convertToList(String projectList) {
        if (projectList == null || projectList.isBlank()) {
            return emptyList();
        }
        return asList(projectList.split(","));
    }

    public String getValue(String name, String defaultValue) {
        // environment variable first, system property (-Dname=value) second
        String value = System.getenv(name);
        return value == null ? System.getProperty(name, defaultValue) : value;
    }

    @Override
    public String getId() {
        return "project";
    }
}
