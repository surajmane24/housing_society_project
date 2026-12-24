package com.hsp.notification;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.NotificationSourceGate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** TEST ONLY: the gate of the Source kind {@link #KIND}, which no feature uses, with the questions it was asked. */
@Component
public class TestSourceGate implements NotificationSourceGate {

    public static final String KIND = "TEST_GATED";

    /** One question, and where it was asked. */
    public record Question(String kind, Set<UUID> ids, UUID society, boolean readTransaction) {}

    private final Set<UUID> closed = ConcurrentHashMap.newKeySet();
    private final List<Question> questions = new CopyOnWriteArrayList<>();
    private volatile boolean broken;

    @Override
    public Set<String> sourceKinds() {
        return Set.of(KIND);
    }

    @Override
    public Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds) {
        questions.add(new Question(sourceKind, Set.copyOf(sourceIds), SocietyContext.require(),
                TransactionSynchronizationManager.isActualTransactionActive() && TransactionSynchronizationManager.isCurrentTransactionReadOnly()));
        if (broken) {
            throw new IllegalStateException("the gate is broken");
        }
        return sourceIds.stream().filter(closed::contains).collect(Collectors.toSet());
    }

    public void close(UUID id) {
        closed.add(id);
    }

    public void broken(boolean value) {
        broken = value;
    }

    public List<Question> questions() {
        return List.copyOf(questions);
    }

    public void reset() {
        closed.clear();
        questions.clear();
        broken = false;
    }
}
