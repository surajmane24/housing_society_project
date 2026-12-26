package com.hsp.billing.controller;

import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesPage;
import com.hsp.billing.dto.DuesView;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.billing.service.DuesExportService;
import com.hsp.billing.service.DuesListService;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.FileAnswer;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortParameter;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The pending dues of all flats (F-005 E9). */
@RestController
@Validated
@RequestMapping("/api/v1/dues")
public class DuesController {

    private final DuesListService service;
    private final DuesExportService exports;

    public DuesController(DuesListService service, DuesExportService exports) {
        this.service = service;
        this.exports = exports;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @PagingParameters
    public DuesPage list(@RequestParam(required = false) DuesView view, @RequestParam(required = false) UUID wingId, @RequestParam(required = false, defaultValue = "false") boolean overdueOnly,
            @RequestParam(required = false) OverdueBand band, @RequestParam(required = false) @Size(max = 30, message = "{validation.size}") String search,
            @Parameter(hidden = true) @SortableFields({"totalDues", "flatLabel", "overdueAmount", "daysOverdue", "advance"}) PageQuery page) {
        return service.list(new DuesFilter(view, wingId, overdueOnly, band, search), page);
    }

    /** F-012 E8: every flat of the list with these filters in this order, as a file. */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @SortParameter
    @FileAnswer
    public ResponseEntity<byte[]> exportDues(@RequestParam(required = false) DuesView view, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false, defaultValue = "false") boolean overdueOnly, @RequestParam(required = false) OverdueBand band,
            @RequestParam(required = false) @Size(max = 30, message = "{validation.size}") String search,
            @Parameter(required = true, schema = @Schema(allowableValues = {"xlsx", "pdf"})) @RequestParam(required = false) String format,
            @Parameter(hidden = true) @SortableFields({"totalDues", "flatLabel", "overdueAmount", "daysOverdue", "advance"}) PageQuery order) {
        ExportFormat f = ExportFormat.parse(format, ExportFormat.XLSX, ExportFormat.PDF);
        return exports.export(CurrentUser.require(), new DuesFilter(view, wingId, overdueOnly, band, search), order.sort(), f).response();
    }
}
