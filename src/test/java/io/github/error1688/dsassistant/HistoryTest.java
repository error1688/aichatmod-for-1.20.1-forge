package io.github.error1688.dsassistant;

import io.github.error1688.dsassistant.ai.ConversationHistory;
import io.github.error1688.dsassistant.ai.ChatMessage;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HistoryTest {
    @Test void evictsPairsAndSavesEditedText() {
        ConversationHistory history = new ConversationHistory(3);
        history.append("first", "one");
        history.append("second", "edited");
        assertEquals(List.of(ChatMessage.user("second"), ChatMessage.assistant("edited")), history.snapshot());
        history.replace(0, "new answer");
        assertEquals("new answer", history.snapshot().get(1).content());
        history.clear();
        assertTrue(history.snapshot().isEmpty());
    }
}
