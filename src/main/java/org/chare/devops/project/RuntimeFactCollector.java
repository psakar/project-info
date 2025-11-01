package org.chare.devops.project;

import static org.chare.devops.project.FactCollector.createResult;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RuntimeFactCollector implements FactCollector {

    public static final String ID = "runtime";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public Map<String, Object> collectFacts(Configuration configuration, Path projectFolder, Map<String, Object> collectedFacts) {
        Map<String, Object> facts = new LinkedHashMap<>();

        String containerParentImage = findContainerParentImage(projectFolder);
        if (containerParentImage != null) {
            facts.put("containerParentImage", containerParentImage);
        }
        Map<String, Object> environmentVariables = findRuntimeEnvironmentVariables(projectFolder);
        if (environmentVariables != null) {
            facts.put("environmentVariables", environmentVariables);
        }
        return createResult(getId(), facts);
    }

    private String findContainerParentImage(Path projectFolder) {
        /*
        Path pomPath = projectFolder.resolve("pom.xml");
        if (!Files.exists(pomPath)) {
            return null;
        }

        try {
            DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
            DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
            Document doc = dBuilder.parse(pomPath.toFile());
            doc.getDocumentElement().normalize();

            NodeList pluginList = doc.getElementsByTagName("plugin");
            for (int i = 0; i < pluginList.getLength(); i++) {
                Node pluginNode = pluginList.item(i);
                if (pluginNode.getNodeType() == Node.ELEMENT_NODE) {
                    Element pluginElement = (Element) pluginNode;
                    NodeList artifactIdList = pluginElement.getElementsByTagName("artifactId");
                    if (artifactIdList.getLength() > 0 && "docker-maven-plugin".equals(artifactIdList.item(0).getTextContent())) {
                        NodeList fromList = pluginElement.getElementsByTagName("from");
                        if (fromList.getLength() > 0) {
                            return fromList.item(0).getTextContent();
                        }
                    }
                }
            }
        } catch (Exception e) {
            // Silently ignore parsing errors
        }
*/
        return null;
    }

    static Map<String, Object> findRuntimeEnvironmentVariables(Path projectFolder) {
        /*
        Path taskDefinitionPath = projectFolder.resolve("task-definition.json");
        if (!Files.exists(taskDefinitionPath)) {
            return Map.of();
        }

        try {
            String content = Files.readString(taskDefinitionPath);
            Map<String, Object> taskDefinition = new Gson().fromJson(content, Map.class);
            List<Map<String, Object>> containerDefinitions = requireNonNullElse((List<Map<String, Object>>) taskDefinition.get("containerDefinitions"), emptyList());
            Optional<Map<String, Object>> container = containerDefinitions.stream()
                    .filter(cd -> cd.containsKey("name") && !cd.get("name").equals("datadog-agent"))
                    .findFirst();
            if (container.isPresent()) {
                Object environment = container.get().get("environment");
                if (environment != null && environment instanceof List) {
                    var variables = (List<Map<String, String>>) environment;
                    return toMap(variables);
                }
            }
        } catch (IOException e) {
            // Silently ignore read errors
        }*/
        return Map.of();
    }

    static Map<String, Object> toMap(List<Map<String, String>> variables) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map<String, String> variable : variables) {
            String name = variable.get("name");
            String value = variable.get("value");
            if (name != null) {
                map.put(name, value);
            }
        }
        return map;
    }
}
