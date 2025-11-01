package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;
import static org.chare.devops.project.MavenFactCollector.findTestDependency;
import static org.chare.devops.project.MavenFactCollector.readVersion;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class TestContainersFactCollector implements FactCollector {
    @Override
    public String getId() {
        return "testcontainers";
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String version = findTestContainersVersion(collectedFacts);
        if (version != null) {
            facts.put("version", version);
        }
        return createResult(getId(), facts);
    }

    private String findTestContainersVersion(Map<String, Object> collectedFacts) {
        String dependency = findTestDependency(collectedFacts, "org.testcontainers:testcontainers:jar");
        return readVersion(dependency);
    }
}

