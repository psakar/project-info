package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;
import static org.chare.devops.project.MavenFactCollector.findDependency;
import static org.chare.devops.project.MavenFactCollector.readVersion;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class JdbiFactCollector implements FactCollector {

    public static final String ID = "jdbi";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String version = findJdbiVersion(collectedFacts);
        if (version != null) {
            facts.put("version", version);
        }
        return createResult(getId(), facts);
    }

    private String findJdbiVersion(Map<String, Object> collectedFacts) {
        String dependency = findDependency(collectedFacts, "org.jdbi:jdbi:jar");
        if (dependency == null) {
            dependency = findDependency(collectedFacts, "org.jdbi:jdbi3-core:jar");
        }
        return readVersion(dependency);
    }
}

