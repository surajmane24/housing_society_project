package com.hsp.notification;

import com.hsp.notification.api.NotificationSourceGate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** TEST ONLY: a gate that answers per person, for a Source kind which no feature uses, with the questions it was asked. */
@Component
public class TestPersonGate implements NotificationSourceGate {

    public static final String KIND = "TEST_PRIVATE";

    private final Set<UUID> closedPeople = ConcurrentHashMap.newKeySet();
    private final Set<String> closedKeys = ConcurrentHashMap.newKeySet();
    private final List<Set<Waiting>> questions = new CopyOnWriteArrayList<>();
    private volatile boolean broken;

    @Override
    public Set<String> sourceKinds() {
        return Set.of(KIND);
    }

    @Override
    public Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds) {
        throw new AssertionError("a gate that answers per person is not asked about the Source alone");
    }

    @Override
    public Set<Waiting> closedFor(String sourceKind, Collection<Waiting> waiting) {
        questions.add(Set.copyOf(waiting));
        if (broken) {
            throw new IllegalStateException("the gate is broken");
        }
        return waiting.stream().filter(w -> closedPeople.contains(w.memberId()) || closedKeys.contains(w.requestKey())).collect(Collectors.toSet());
    }

    public void closePerson(UUID member) {
        closedPeople.add(member);
    }

    public void closeKey(String requestKey) {
        closedKeys.add(requestKey);
    }

    public void broken(boolean value) {
        broken = value;
    }

    public List<Set<Waiting>> questions() {
        return List.copyOf(questions);
    }

    public void reset() {
        closedPeople.clear();
        closedKeys.clear();
        questions.clear();
        broken = false;
    }
}
