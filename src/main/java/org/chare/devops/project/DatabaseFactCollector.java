package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class DatabaseFactCollector implements FactCollector {

    public static final String ID = "database";

    @Override
    public String getId() {
        return ID;
    }


    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String schema = findSchema(collectedFacts);
        if (schema != null) {
            facts.put("schema", schema);
        }
        return createResult(getId(), facts);
    }

    @SuppressWarnings("unchecked")
    static String findSchema(Map<String, Object> collectedFacts) {
        Map<String, Object> runtimeFacts = (Map<String, Object>) collectedFacts.get(RuntimeFactCollector.ID);
        if (runtimeFacts == null) {
            return null;
        }

        Map<String, Object> envVars = (Map<String, Object>) runtimeFacts.get("environmentVariables");
        if (envVars == null) {
            return null;
        }

        return (String) envVars.get("MYSQL_DB");
    }
}

