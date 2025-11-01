package org.chare.devops.project;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class JavaFactCollector implements FactCollector {
    @Override
    public String getId() {
        return "java";
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> result = new LinkedHashMap<>();
        String javaVersion = findJavaVersion(collectedFacts);
        if (javaVersion != null) {
            result.put("javaVersion", javaVersion);
        }
        return result;
    }

    private static String findJavaVersion(Map<String, Object> collectedFacts) {
        if (!collectedFacts.containsKey("maven")) {
            return findGradleJavaVersion(collectedFacts);
        }
        Map<String, Object> mavenFacts = (Map<String, Object>) collectedFacts.get("maven");
        if (!mavenFacts.containsKey("properties")) {
            return null;
        }
        String javaVersion = null;
        Map<String, Object> properties = (Map<String, Object>) mavenFacts.get("properties");
        if (properties.containsKey("project.java.version")) {
            javaVersion = (String) properties.get("java.version");
        }
        if (javaVersion == null) {
            javaVersion = (String) properties.get("maven.compiler.target");
        }
        return javaVersion;
    }

    private static String findGradleJavaVersion(Map<String, Object> collectedFacts) {
        Map<String, Object> gradleFacts = (Map<String, Object>) collectedFacts.get(GradleFactCollector.ID);
        if (gradleFacts == null || !gradleFacts.containsKey("properties")) {
            return null;
        }
        return (String) ((Map<String, Object>) gradleFacts.get("properties")).get("java.targetVersion");
    }
}
