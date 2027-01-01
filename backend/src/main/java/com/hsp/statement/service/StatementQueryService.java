package com.hsp.statement.service;

import com.hsp.common.error.NotFoundException;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.statement.dto.BankAccountRef;
import com.hsp.statement.dto.ReadyToRecord;
import com.hsp.statement.dto.Statement;
import com.hsp.statement.dto.StatementCounts;
import com.hsp.statement.entity.BankAccount;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.repository.BankAccountRepository;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementLineRepository.StateSum;
import com.hsp.statement.service.ReadyPayments.Planned;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the committee sees of the statements (US-6, US-10). Nothing is counted in advance: every figure comes from the lines as they are now. */
@Service
@Transactional(readOnly = true)
public class StatementQueryService {

    private final BankStatementRepository statements;
    private final BankAccountRepository accounts;
    private final StatementLineRepository lines;
    private final ReadyPayments ready;
    private final ResidentAccessService people;

    public StatementQueryService(BankStatementRepository statements, BankAccountRepository accounts, StatementLineRepository lines, ReadyPayments ready, ResidentAccessService people) {
        this.statements = statements;
        this.accounts = accounts;
        this.lines = lines;
        this.ready = ready;
        this.people = people;
    }

    public Statement get(UUID id) {
        return views(List.of(statements.findById(id).orElseThrow(() -> new NotFoundException("Statement not found")))).getFirst();
    }

    /** In the same order. */
    private List<Statement> views(List<BankStatement> of) {
        if (of.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = of.stream().map(BankStatement::getId).toList();
        Map<UUID, List<StateSum>> sums = lines.sums(ids).stream().collect(Collectors.groupingBy(StateSum::statementId));
        ReadyPayments.Found found = ready.of(ids);
        Map<UUID, List<Planned>> payments = found.payments().stream().collect(Collectors.groupingBy(Planned::statementId));
        Map<UUID, BankAccountRef> refs = accounts.findAllById(of.stream().map(BankStatement::getBankAccountId).distinct().toList()).stream()
                .collect(Collectors.toMap(BankAccount::getId, a -> new BankAccountRef(a.getId(), a.getName(), a.getLast4())));
        Map<UUID, MemberSummary> names = people.summaries(of.stream().map(BankStatement::getUploadedByMemberId).distinct().toList(), false);
        return of.stream().map(s -> {
            Map<LineState, StateSum> by = sums.getOrDefault(s.getId(), List.of()).stream().collect(Collectors.toMap(StateSum::state, Function.identity()));
            MemberSummary uploader = names.get(s.getUploadedByMemberId());
            return new Statement(s.getId(), refs.get(s.getBankAccountId()), s.getPeriodFrom(), s.getPeriodTo(), s.getFileName(), uploader == null ? null : uploader.name(), s.getUploadedAt(),
                    by.values().stream().mapToLong(StateSum::lines).sum(), by.values().stream().map(StateSum::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add), s.getKnownLines(), counts(by),
                    ready(payments.getOrDefault(s.getId(), List.of()), found.needReference().getOrDefault(s.getId(), 0)), s.getVersion());
        }).toList();
    }

    private static ReadyToRecord ready(List<Planned> payments, int needReference) {
        return new ReadyToRecord(payments.size(), payments.stream().map(Planned::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add), (int) payments.stream().map(Planned::flatId).distinct().count(),
                needReference);
    }

    private static StatementCounts counts(Map<LineState, StateSum> by) {
        Function<LineState, Long> n = state -> by.containsKey(state) ? by.get(state).lines() : 0L;
        long noMatch = n.apply(LineState.NO_MATCH) + n.apply(LineState.DATE_NOT_ALLOWED);
        long recorded = n.apply(LineState.RECORDED);
        long already = n.apply(LineState.ALREADY_RECORDED);
        long matched = n.apply(LineState.MATCHED);
        long check = n.apply(LineState.CHECK);
        return new StatementCounts(matched, check, noMatch, recorded + already, n.apply(LineState.SET_ASIDE), recorded, already, matched + check + noMatch);
    }
}
