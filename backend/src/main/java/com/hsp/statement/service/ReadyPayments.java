package com.hsp.statement.service;

import com.hsp.common.entity.ValuesPerCall;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.LineReadiness;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementLineRepository.MatchedLine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The payments that pressing "Record" would make (AC-7.1, AC-7.2): the open parts of the ticked lines. The figures of the list, the summary and a run all come from here. */
@Component
class ReadyPayments {

    /** @param partId null for a line that HSP matched: it gets its one part when it is recorded */
    record Planned(UUID statementId, UUID lineId, UUID partId, UUID flatId, BigDecimal amount) {}

    /** @param needReference lines by statement that are ready but for a reference */
    record Found(List<Planned> payments, Map<UUID, Integer> needReference) {}

    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;

    ReadyPayments(StatementLineRepository lines, StatementLinePartRepository parts) {
        this.lines = lines;
        this.parts = parts;
    }

    /** In the order of the lines. */
    Found of(Collection<UUID> statements) {
        if (statements.isEmpty()) {
            return new Found(List.of(), Map.of());
        }
        List<MatchedLine> ticked = new ArrayList<>();
        Map<UUID, Integer> needReference = new HashMap<>();
        for (MatchedLine l : lines.findMatched(statements)) {
            if (isTicked(l, l.reference())) {
                ticked.add(l);
            } else if (l.reference() == null && isTicked(l, "-")) {
                needReference.merge(l.statementId(), 1, Integer::sum);
            }
        }
        Map<UUID, List<StatementLinePart>> planned = new HashMap<>();
        for (int i = 0; i < ticked.size(); i += ValuesPerCall.MOST) {
            parts.findOfLines(ticked.subList(i, Math.min(ticked.size(), i + ValuesPerCall.MOST)).stream().map(MatchedLine::id).toList()).stream().filter(p -> p.getStatus() == PartStatus.PLANNED)
                    .forEach(p -> planned.computeIfAbsent(p.getLineId(), k -> new ArrayList<>()).add(p));
        }
        List<Planned> out = new ArrayList<>();
        for (MatchedLine l : ticked) {
            List<StatementLinePart> own = planned.get(l.id());
            if (own == null) {
                out.add(new Planned(l.statementId(), l.id(), null, l.flatId(), l.open()));
            } else {
                own.forEach(p -> out.add(new Planned(l.statementId(), l.id(), p.getId(), p.getFlatId(), p.getAmount())));
            }
        }
        return new Found(out, needReference);
    }

    /** AC-7.1. */
    static boolean isTicked(StatementLine l) {
        return LineReadiness.isTicked(l.getState(), l.getKind(), l.usedReference(), l.getReceivedFrom(), l.openAmount(), l.isHold());
    }

    private static boolean isTicked(MatchedLine l, String reference) {
        return LineReadiness.isTicked(LineState.MATCHED, l.kind(), reference, l.receivedFrom(), l.open(), l.hold());
    }
}
