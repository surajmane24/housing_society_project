package com.hsp.statement.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.statement.dto.RememberedPayerItem;
import com.hsp.statement.service.RememberedPayers;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Who paid for which flat before (F-012.1 design 4.5, US-8). */
@RestController
@RequestMapping("/api/v1/remembered-payers")
public class RememberedPayerController {

    private final RememberedPayers payers;

    public RememberedPayerController(RememberedPayers payers) {
        this.payers = payers;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @PagingParameters
    public PageResponse<RememberedPayerItem> list(@RequestParam(required = false) @Size(max = 40, message = "{validation.size}") String search, @RequestParam(required = false) UUID flatId,
            @Parameter(hidden = true) @SortableFields({"payer", "lastUsedOn"}) PageQuery page) {
        return payers.list(search, flatId, page);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        payers.delete(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }
}
