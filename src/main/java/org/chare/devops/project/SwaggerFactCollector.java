package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;
import static org.chare.devops.project.MavenFactCollector.findDependency;
import static org.chare.devops.project.MavenFactCollector.readVersion;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class SwaggerFactCollector implements FactCollector {
    @Override
    public String getId() {
        return "swagger";
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String version = findSwaggerVersion(collectedFacts);
        if (version != null) {
            facts.put("version", version);
        }
        return createResult(getId(), facts);
    }

    private String findSwaggerVersion(Map<String, Object> collectedFacts) {
        // Try common Swagger/OpenAPI dependencies
        String[] swaggerDependencies = {
            "io.swagger.core.v3:swagger-core:jar",
            "io.swagger.core.v3:swagger-annotations:jar",
            "io.swagger:swagger-core:jar",
            "io.swagger:swagger-annotations:jar",
            "io.springfox:springfox-swagger2:jar",
            "io.springfox:springfox-swagger-ui:jar",
            "org.springdoc:springdoc-openapi-ui:jar",
            "org.springdoc:springdoc-openapi-starter-webmvc-ui:jar"
        };
        
        for (String jarName : swaggerDependencies) {
            String dependency = findDependency(collectedFacts, jarName);
            String version = readVersion(dependency);
            if (version != null) {
                return version;
            }
        }
        
        return null;
    }
}

