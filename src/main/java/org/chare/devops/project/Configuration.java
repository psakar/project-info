package org.chare.devops.project;

public interface Configuration {
    String getValue(String name, String defaultValue);
}
