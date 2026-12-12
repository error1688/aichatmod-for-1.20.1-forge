package io.github.error1688.dsassistant.config;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PersonaFile {
    private record Persona(String name, String prompt) {}
    private final Path file;

    public PersonaFile(Path dir) { file = dir.resolve("dsassistant_persona.json"); }
    public Path path() { return file; }

    public void exportPersona(ClientConfig config, String name) throws IOException {
        var persona = new Persona(name, config.personas.get(name));
        SettingsStore.atomicWrite(file, new Gson().toJson(persona));
    }

    public String importPersona(ClientConfig config) throws IOException {
        if (Files.size(file) > 131072) throw new IllegalArgumentException("人格文件过大");
        Persona p = new Gson().fromJson(Files.readString(file), Persona.class);
        if (p == null || p.name == null || p.name.isBlank() || p.name.length() > 48
                || p.prompt == null || p.prompt.isBlank() || p.prompt.length() > 8192) {
            throw new IllegalArgumentException("请检查人格名称和提示词");
        }
        if (config.personas.putIfAbsent(p.name, p.prompt) != null) throw new IllegalArgumentException("人格名称重复");
        return p.name;
    }
}
