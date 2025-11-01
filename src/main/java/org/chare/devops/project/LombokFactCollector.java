package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;
import static org.chare.devops.project.MavenFactCollector.findDependency;
import static org.chare.devops.project.MavenFactCollector.readVersion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LombokFactCollector implements FactCollector {
    private static final Pattern LOMBOK_VERSION_PATTERN = Pattern.compile(
            "<dependency>\\s*" +
            "<groupId>org\\.projectlombok</groupId>\\s*" +
            "<artifactId>lombok</artifactId>\\s*" +
            "<version>([^<]+)</version>",
            Pattern.DOTALL
    );

    private static final Pattern PROPERTY_REFERENCE_PATTERN = Pattern.compile("\\$\\{([^}]+)\\}");
    public static final String VERSION = "version";

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new HashMap<>();
        String version = findVersionInDependencies(collectedFacts);
        if (version == null) {
            version = findVersionInPomFile(projectFolder);
        }
        if (version != null) {
            facts.put(VERSION, version);
        }
        Boolean wrongScope = isWrongScopeInDependencies(collectedFacts);
        if (wrongScope != null) {
            facts.put("wrongScope", wrongScope);
        }
        return createResult(getId(), facts);
    }

    private String findVersionInDependencies(Map<String, Object> collectedFacts) {
        String jarName = "org.projectlombok:lombok:jar";
        String dependency = findDependency(collectedFacts, jarName);
        return readVersion(dependency);
    }
    private Boolean isWrongScopeInDependencies(Map<String, Object> collectedFacts) {
        String jarName = "org.projectlombok:lombok:jar";
        String dependency = findDependency(collectedFacts, jarName);
        if (dependency == null) {
            return null;
        }
        return !dependency.contains("provided");
    }

    private String findVersionInPomFile(Path projectFolder) {
        Path pomFile = projectFolder.resolve("pom.xml");
        try {
            if (Files.exists(pomFile)) {
                String pomContent = Files.readString(pomFile);
                String lombokVersion = extractLombokVersion(pomContent);
                if (lombokVersion != null) {
                    return resolveProperties(lombokVersion, pomContent);
                }
            }
        } catch (IOException e) {
            // Silently ignore if we can't read the pom file
        }
        return null;
    }

    @Override
    public String getId() {
        return "lombok";
    }

    private String extractLombokVersion(String pomContent) {
        Matcher matcher = LOMBOK_VERSION_PATTERN.matcher(pomContent);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private String resolveProperties(String value, String pomContent) {
        Matcher matcher = PROPERTY_REFERENCE_PATTERN.matcher(value);
        if (matcher.find()) {
            String propertyName = matcher.group(1);
            String propertyValue = extractProperty(propertyName, pomContent);
            if (propertyValue != null) {
                return value.replace("${" + propertyName + "}", propertyValue);
            }
        }
        return value;
    }

    private String extractProperty(String propertyName, String pomContent) {
        int propertiesStart = pomContent.indexOf("<properties>");
        int propertiesEnd = pomContent.indexOf("</properties>");

        if (propertiesStart == -1 || propertiesEnd == -1) {
            return null;
        }

        String propertiesSection = pomContent.substring(propertiesStart, propertiesEnd);
        Pattern specificPropertyPattern = Pattern.compile(
                "<" + Pattern.quote(propertyName) + ">([^<]+)</" + Pattern.quote(propertyName) + ">"
        );

        Matcher matcher = specificPropertyPattern.matcher(propertiesSection);
        if (matcher.find()) {
            return matcher.group(1);
        }

        return null;
    }
}

