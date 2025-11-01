package org.chare.devops.project;

import java.nio.file.Path;
import java.util.Map;

public class GitFactCollector implements FactCollector {
    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        return Map.of();
    }

    @Override
    public String getId() {
        return "git";
    }
}
