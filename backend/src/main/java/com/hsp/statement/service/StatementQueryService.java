package com.hsp.statement.service;

import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.text.SearchText;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.statement.dto.BankAccountRef;
import com.hsp.statement.dto.LineTab;
import com.hsp.statement.dto.OpenLines;
import com.hsp.statement.dto.PaymentOrigin;
import com.hsp.statement.dto.ReadyToRecord;
import com.hsp.statement.dto.Statement;
import com.hsp.statement.dto.StatementCounts;
import com.hsp.statement.dto.StatementLineItem;
import com.hsp.statement.dto.StatementPage;
import com.hsp.statement.entity.BankAccount;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.repository.BankAccountRepository;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementLineRepository.StateSum;
import com.hsp.statement.service.ReadyPayments.Planned;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the committee sees of the statements (US-6, US-10). Nothing is counted in advance: every figure comes from the lines as they are now. */
@Service
@Transactional(readOnly = true)
public class StatementQueryService {

    /** Nobody has dealt with them yet; "Already recorded" needs nobody. */
    private static final Set<LineState> OPEN = Set.of(LineState.MATCHED, LineState.CHECK, LineState.NO_MATCH, LineState.DATE_NOT_ALLOWED);

    private final BankStatementRepository statements;
    private final BankAccountRepository accounts;
    private final StatementLineRepository lines;
    private final ReadyPayments ready;
    private final ResidentAccessService people;
    private final StatementLineViews views;
    private final StatementLinePartRepository parts;
    private final FlatBillingFacts flats;

    public StatementQueryService(BankStatementRepository statements, BankAccountRepository accounts, StatementLineRepository lines, ReadyPayments ready, ResidentAccessService people,
            StatementLineViews views, StatementLinePartRepository parts, FlatBillingFacts flats) {
        this.statements = statements;
        this.accounts = accounts;
        this.lines = lines;
        this.ready = ready;
        this.people = people;
        this.views = views;
        this.parts = parts;
        this.flats = flats;
    }

    public Statement get(UUID id) {
        return views(List.of(statements.findById(id).orElseThrow(() -> new NotFoundException("Statement not found")))).getFirst();
    }

    /** E8: newest first, with the gaps of every statement the filter finds (AC-10.1, AC-10.2). */
    public StatementPage list(UUID bankAccountId, PageQuery page) {
        Pageable p = PageRequest.of(page.page(), page.size(), Sort.by(Sort.Order.desc("uploadedAt"), Sort.Order.asc("id")));
        Page<BankStatement> found = bankAccountId == null ? statements.findAll(p) : statements.findByBankAccountId(bankAccountId, p);
        List<StatementGaps.Period> periods = statements.findPeriods().stream().filter(c -> bankAccountId == null || c.bankAccountId().equals(bankAccountId))
                .map(c -> new StatementGaps.Period(c.bankAccountId(), c.from(), c.to())).toList();
        return new StatementPage(views(found.getContent()), StatementGaps.of(periods), page.page(), page.size(), found.getTotalElements());
    }

    /** E12. The search looks at payer, bank text, both references and the labels of the flats of the line (AC-6.1). */
    public PageResponse<StatementLineItem> lines(UUID statementId, LineTab tab, String search, PageQuery page) {
        if (!statements.existsById(statementId)) {
            throw new NotFoundException("Statement not found");
        }
        Specification<StatementLine> spec = (root, query, cb) -> cb.and(cb.equal(root.get("statementId"), statementId), root.get("state").in(tab.states()));
        if (search != null && !search.isBlank()) {
            String pattern = SearchText.contains(search);
            String label = search.strip().toLowerCase(Locale.ROOT);
            List<UUID> named = flats.allRefs().stream().filter(f -> f.label().toLowerCase(Locale.ROOT).contains(label)).map(FlatBillingFacts.FlatRef::flatId).toList();
            spec = spec.and((root, query, cb) -> {
                List<Predicate> any = new ArrayList<>();
                for (String field : List.of("payerName", "bankText", "reference", "referenceTyped")) {
                    any.add(cb.like(cb.lower(root.get(field)), pattern, SearchText.ESCAPE));
                }
                if (!named.isEmpty()) {
                    Subquery<UUID> split = query.subquery(UUID.class);
                    Root<StatementLinePart> part = split.from(StatementLinePart.class);
                    split.select(part.get("lineId")).where(cb.equal(part.get("lineId"), root.get("id")), part.get("flatId").in(named));
                    any.add(root.get("flatId").in(named));
                    any.add(cb.exists(split));
                }
                return cb.or(any.toArray(Predicate[]::new));
            });
        }
        Page<StatementLine> found = lines.findAll(spec, page.toPageableByPaths(Map.of("date", List.of("txnDate", "rowNo")), Sort.by("txnDate", "rowNo"), "id"));
        return new PageResponse<>(views.of(found.getContent()), page.page(), page.size(), found.getTotalElements());
    }

    /** E13: the number in the menu (AC-10.4). */
    public OpenLines openLines() {
        return new OpenLines(lines.countByStateIn(OPEN));
    }

    /** E19 (AC-7.7): 404 when a person typed the payment. */
    public PaymentOrigin origin(UUID paymentId) {
        StatementLine line = parts.findByPaymentId(paymentId).flatMap(p -> lines.findById(p.getLineId())).orElseThrow(() -> new NotFoundException("The payment came from no statement line"));
        BankAccount account = accounts.findById(line.getBankAccountId()).orElseThrow(() -> new NotFoundException("Bank account not found"));
        return new PaymentOrigin(line.getStatementId(), line.getId(), account.getName(), account.getLast4(), line.getTxnDate());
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
