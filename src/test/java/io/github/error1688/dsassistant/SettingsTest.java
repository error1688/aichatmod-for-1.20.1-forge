package io.github.error1688.dsassistant;

import io.github.error1688.dsassistant.config.*;
import io.github.error1688.dsassistant.chat.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SettingsTest {
    @TempDir Path dir;
    @Test void migratesOnceAndPreservesCustomEndpoint() throws Exception {
        Files.writeString(dir.resolve("dsassistant-client.toml"), """
                [general]
                enabled=false
                autoReplyEnabled=false
                listIsWhitelist=true
                playerList=[]
                personality="CUSTOM"
                customPrompt="自定义 1"
                model="my-old-model"
                mode="CLICKABLE_REPLY"
                """);
        Files.writeString(dir.resolve("dsassistant_credentials.json"),
            "{\"apiUrl\":\"https://example.test/v1/chat/completions\",\"apiKey\":\"local-test\"}");
        SettingsStore store = new SettingsStore(dir);
        ClientConfig c = store.load();
        assertFalse(c.enabled);
        assertFalse(c.global.autoReplyEnabled);
        assertEquals(ReplyMode.CLICKABLE_REPLY, c.global.mode);
        assertEquals("自定义 1", c.prompt(c.global, "Alex"));
        assertTrue(c.global.allowed("Alex"));
        assertEquals("my-old-model", c.global.model);
        assertEquals("local-test", c.service(c.global).apiKey);
        c.override("server:abc").model="custom";
        store.save(c);
        ClientConfig restored = store.load();
        assertEquals("custom", restored.rules("server:abc").model);
        assertEquals("my-old-model", restored.rules("server:xyz").model);
        assertFalse(Files.readString(dir.resolve("dsassistant-client.toml")).contains("local-test"));
        assertTrue(Files.exists(dir.resolve("dsassistant-client.toml.v2.bak")));
    }
    @Test void personaExchangeOnlyIncludesSelectedPrompt() throws Exception {
        ClientConfig settings = new ClientConfig();
        settings.personas.put("A", "中文\n提示");
        settings.service(settings.global).apiKey = "example-secret";
        var exchange = new PersonaFile(dir);
        exchange.exportPersona(settings,"A");
        assertFalse(Files.readString(exchange.path()).contains("example-secret"));
        assertThrows(IllegalArgumentException.class, () -> exchange.importPersona(settings));
        settings.personas.remove("A");
        assertEquals("A", exchange.importPersona(settings));
        assertEquals("中文\n提示", settings.personas.get("A"));
    }
    @Test void emptyWhitelistAndTemplateAreExplicit() throws Exception {
        var c = new SettingsStore(dir).load();
        assertEquals(ReplyMode.PREVIEW, c.global.mode);
        c.global.listIsWhitelist = true;
        assertFalse(c.global.allowed("Alex"));
        c.global.playerList.add("alex");
        assertTrue(c.global.allowed("Alex"));
        c.global.trigger = ClientConfig.Trigger.MENTION;
        assertFalse(c.global.matches("Sam", "Hi Samantha"));
        assertTrue(c.global.matches("Sam", "@sam 来吗"));
        assertEquals("hi", ReplyPolicy.parse("[VIP] Alex: hi", "[VIP] {player}: {message}").text());
        assertNull(ReplyPolicy.parse("[VIP] Bob: hello", "[VIP] {player} > {message}"));
        assertNull(ReplyPolicy.parse("<Alex> hi", ""));
    }
    @Test void modelsKeepConfiguredAuthorityAndRawPath() {
        var service = new ApiCredentialsStore.Credentials();
        service.apiUrl = "https://example.org:8443//gateway/v1/chat/completions";
        assertEquals("https://example.org:8443//gateway/v1/models", service.modelsEndpoint().toString());
        service.apiUrl = "https://example.org/v1/chat/completions/";
        assertEquals("https://example.org/v1/models", service.modelsEndpoint().toString());
    }
    @Test void damagedFilesSurviveAndDoNotTriggerAutomaticReplies() throws Exception {
        Path config = dir.resolve("dsassistant_credentials.json");
        Files.writeString(config,"{bad");
        assertThrows(Exception.class, () -> new SettingsStore(dir).load());
        assertEquals("{bad", Files.readString(config));
    }
}
