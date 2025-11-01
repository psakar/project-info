package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;
import static org.chare.devops.project.MavenFactCollector.findDependency;
import static org.chare.devops.project.MavenFactCollector.readVersion;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class LiquibaseFactCollector implements FactCollector {
    @Override
    public String getId() {
        return "liquibase";
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String version = findLiquibaseVersion(collectedFacts);
        if (version != null) {
            facts.put("version", version);
        }
        return createResult(getId(), facts);
    }

    private String findLiquibaseVersion(Map<String, Object> collectedFacts) {
        String dependency = findDependency(collectedFacts, "org.liquibase:liquibase-core:jar");
        return readVersion(dependency);
    }
}

