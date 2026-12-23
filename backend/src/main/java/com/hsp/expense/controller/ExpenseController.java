package com.hsp.expense.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.expense.dto.ExpenseCancelRequest;
import com.hsp.expense.dto.ExpenseChange;
import com.hsp.expense.dto.ExpenseDetails;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.expense.service.ExpenseCommandService;
import com.hsp.expense.service.ExpenseCommandService.Entered;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expenses for Admin and Treasurer (F-007 design 3). There is no DELETE: an expense is cancelled with a reason (BR-5). */
@RestController
@Validated
@RequestMapping("/api/v1/expenses")
public class ExpenseController {

    private final ExpenseCommandService commands;

    public ExpenseController(ExpenseCommandService commands) {
        this.commands = commands;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ResponseEntity<ExpenseDetails> create(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody ExpenseForm form) {
        Entered r = commands.create(CurrentUser.require(), idempotencyKey, form);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.expense());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ExpenseDetails change(@PathVariable UUID id, @Valid @RequestBody ExpenseChange request) {
        return commands.change(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    public ExpenseDetails cancel(@PathVariable UUID id, @Valid @RequestBody ExpenseCancelRequest request) {
        return commands.cancel(CurrentUser.require(), id, request.version(), request.reason());
    }
}
