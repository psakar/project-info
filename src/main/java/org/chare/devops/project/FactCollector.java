package org.chare.devops.project;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public interface FactCollector {
    Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts);
    String getId();

    static Map<String, Object> createResult(String id, Map<String, Object> facts) {
        Map<String, Object> result = new HashMap<>();
        if (!facts.isEmpty()) {
            result.put(id, facts);
        }
        return result;
    }
}
