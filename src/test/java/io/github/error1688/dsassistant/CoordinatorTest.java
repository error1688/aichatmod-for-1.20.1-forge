package io.github.error1688.dsassistant;

import io.github.error1688.dsassistant.ai.*;
import io.github.error1688.dsassistant.chat.ReplyCoordinator;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.*;
import io.github.error1688.dsassistant.chat.ReplyPolicy;
import io.github.error1688.dsassistant.chat.MessageActions;
import io.github.error1688.dsassistant.config.ClientConfig;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class CoordinatorTest implements ReplyCoordinator.Output {
    private final ClientConfig config = new ClientConfig();
    private final BlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private final List<String> sent = new ArrayList<>();
    private final List<String> local = new ArrayList<>();
    private final List<Draft> drafts = new ArrayList<>();
    private final List<AiChatService.Request> calls = new CopyOnWriteArrayList<>();
    private final AtomicLong now = new AtomicLong(1000);
    private final Thread owner = Thread.currentThread();
    private final AtomicBoolean offThread = new AtomicBoolean();
    private final ReplyCoordinator queue = new ReplyCoordinator(req -> {
        offThread.set(Thread.currentThread() != owner);
        calls.add(req);
        return AiResult.ok("hello");
    }, main::add, now::get, this);
    private final Target alex = new Target("id1", "Alex");
    private final Target lin = new Target("id2", "Lin");

    public boolean valid(Target target, Kind kind) { return config.enabled; }
    public boolean send(String text) { sent.add(text); return true; }
    public void show(Draft d) { drafts.add(d); }
    public void local(String text) { local.add(text); }
    private void drain() throws Exception {
        Runnable r = main.poll(3, TimeUnit.SECONDS);
        assertNotNull(r);
        r.run();
    }
    @BeforeEach void start() { queue.bind(config, "one"); }
    @AfterEach void finish() { queue.close(); }

    @Test void previewSendsOnceWithEditedTextAndIsolatesPlayers() throws Exception {
        queue.submit(alex, "question", Kind.PREVIEW);
        drain();
        assertTrue(offThread.get());
        assertTrue(sent.isEmpty());
        assertTrue(queue.history(alex).isEmpty());
        String id = drafts.get(0).id();
        assertFalse(queue.sendDraft(id, " /op Alex"));
        assertTrue(queue.sendDraft(id, "edited"));
        assertFalse(queue.sendDraft(id, "again"));
        assertEquals(List.of("edited"), sent);
        assertEquals("edited", queue.history(alex).get(1).content());
        queue.submit(lin,"question2",Kind.DIRECT);
        drain();
        assertEquals(1, calls.get(1).messages().size());
        queue.submit(alex,"question3",Kind.PREVIEW);
        drain();
        assertEquals(3, calls.get(2).messages().size());
        queue.discard(drafts.get(1).id());
        assertEquals(2, queue.history(alex).size());
    }
    @Test void mergeCooldownAndCancellation() throws Exception {
        queue.submit(alex,"one",Kind.AUTO);
        queue.submit(alex,"two",Kind.AUTO);
        assertTrue(calls.isEmpty());
        now.addAndGet(2001);
        queue.tick();
        drain();
        assertEquals(1, calls.size());
        assertTrue(calls.get(0).messages().get(0).content().contains("one\ntwo"));
        assertEquals(1, sent.size());
        queue.submit(alex,"cooldown",Kind.AUTO);
        assertEquals(0, queue.pending());
        queue.submit(lin,"other",Kind.DIRECT);
        Runnable stale = main.poll(3, TimeUnit.SECONDS);
        assertNotNull(stale);
        queue.bind(config,"two");
        stale.run();
        assertTrue(queue.history(alex).isEmpty());
        assertEquals(1, sent.size());
    }
    @Test void localNeverSendsAndClearInvalidatesCallbacks() throws Exception {
        queue.submit(Target.SELF,"question",Kind.ASK);
        drain();
        assertEquals(List.of("hello"),local);
        queue.submit(alex,"hello",Kind.DIRECT);
        Runnable old = main.poll(3, TimeUnit.SECONDS);
        assertNotNull(old);
        queue.clear();
        old.run();
        assertTrue(sent.isEmpty());
        assertTrue(queue.history(Target.SELF).isEmpty());
    }
    @Test void samePlayerIsSerialized() throws Exception {
        queue.submit(alex,"one",Kind.DIRECT);
        queue.submit(alex,"two",Kind.DIRECT);
        drain();
        drain();
        assertEquals(3, calls.get(1).messages().size());
        assertEquals(2,sent.size());
    }
    @Test void translationHasNoConversationContextOrPublicOutput() throws Exception {
        queue.submit(alex,"user chat",Kind.DIRECT);
        drain();
        queue.submit(alex,"translate",Kind.TRANSLATE);
        drain();
        assertEquals(1, calls.get(1).messages().size());
        assertEquals(2, queue.history(alex).size());
        assertEquals(1, sent.size());
        assertEquals(1, local.size());
    }
    @Test void boundedQueueAndRegeneration() throws Exception {
        config.parallel = 1;
        config.queueSize = 1;
        assertTrue(queue.submit(alex,"one",Kind.PREVIEW));
        assertTrue(queue.submit(lin,"two",Kind.PREVIEW));
        assertFalse(queue.submit(Target.SELF,"three",Kind.ASK));
        drain();
        drain();
        String id = drafts.get(0).id();
        assertTrue(queue.regenerate(id));
        assertNull(queue.draft(id));
        drain();
        assertEquals("one",drafts.get(2).question());
        assertTrue(sent.isEmpty());
    }
    @Test void clicksAreSingleUseAndExpireOnDisconnect() {
        MessageActions actions = new MessageActions();
        String id = actions.add(alex, "hello");
        assertEquals("hello", actions.take(id,false).text());
        assertNull(actions.take(id,false));
        assertNotNull(actions.take(id,true));
        String other = actions.add(lin, "other");
        actions.clear();
        assertNull(actions.take(other,true));
    }
    @Test void switchingPersonasAndWorldsKeepsSeparateHistory() throws Exception {
        queue.submit(alex, "a", Kind.DIRECT);
        drain();
        String first = config.global.personality;
        config.global.personality = "CATGIRL";
        queue.bind(config,"one");
        assertTrue(queue.history(alex).isEmpty());
        config.global.personality = first;
        queue.bind(config,"two");
        assertTrue(queue.history(alex).isEmpty());
        queue.bind(config,"one");
        assertEquals(2,queue.history(alex).size());
    }
    @Test void messagesAfterMergeDeadlineAreNotAddedToOldJob() throws Exception {
        assertTrue(queue.submit(alex, "first", Kind.AUTO));
        now.addAndGet(2001);
        assertFalse(queue.submit(alex, "late", Kind.AUTO));
        queue.tick();
        drain();
        assertEquals("first",calls.get(0).messages().get(0).content());
    }
    @Test void surrogatePairsNeverSplit() {
        String result = ReplyPolicy.clean("a".repeat(254)+"🙂end",256);
        assertEquals("a".repeat(254)+"…",result);
    }
}
