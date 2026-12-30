package com.hsp.flat.service;

import com.hsp.common.contact.MobileSearch;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.FlatListItem;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.mapper.FlatMapper;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.society.service.SocietyService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads of the flats of the caller's society (F-003 US-4). A flat of another society, or one that does not exist, is "not found".
 * The list is filtered by wing, type and use and searched by label; owners, tenants and occupancy come with the links (T-23).
 */
@Service
public class FlatQueryService {

    static final int MAX_SEARCH = 100;
    /** The API sort names and the entity paths behind them; the label sorts in natural order (B-043). */
    static final Map<String, List<String>> SORT_PATHS = Map.of("label", FlatLabelOrder.OF_A_FLAT, "floor", List.of("floor"),
            "area", List.of("area"), "type", List.of("type"));
    private static final UUID NO_WING = new UUID(0L, 0L);

    private final FlatRepository flats;
    private final SocietyService societies;
    private final FlatUsage usage;
    private final LinkQueryService households;

    public FlatQueryService(FlatRepository flats, SocietyService societies, FlatUsage usage, LinkQueryService households) {
        this.flats = flats;
        this.societies = societies;
        this.usage = usage;
        this.households = households;
    }

    /** The validated filters of the list and of the export (the same rules, so the export has the rows of the screen). */
    private record Filters(UUID wingId, String type, String use, String occupancy, String text, String mobilePattern) {}

    @Transactional(readOnly = true)
    public PageResponse<FlatListItem> list(CurrentUser caller, String search, UUID wingId, String type, String use, String occupancy, PageQuery page) {
        Filters f = filters(caller, search, wingId, type, use, occupancy);
        Page<Flat> found = flats.search(f.wingId(), NO_WING, f.type(), f.use(), f.occupancy(), f.text(), likePattern(f.text()), f.mobilePattern(),
                page.toPageableByPaths(SORT_PATHS, Sort.by("label"), "id"));
        Map<UUID, LinkQueryService.RowFacts> facts = households.rowFacts(found.getContent());
        return PageResponse.of(found, fl -> FlatMapper.toListItem(fl, facts.get(fl.getId())));
    }

    /** AC-12.1: every flat that matches the filters of the list, in the order of the list (wing code, number); no paging. */
    @Transactional(readOnly = true)
    public List<Flat> all(CurrentUser caller, String search, UUID wingId, String type, String use, String occupancy) {
        Filters f = filters(caller, search, wingId, type, use, occupancy);
        return flats.search(f.wingId(), NO_WING, f.type(), f.use(), f.occupancy(), f.text(), likePattern(f.text()), f.mobilePattern(),
                org.springframework.data.domain.Pageable.unpaged(Sort.by(FlatLabelOrder.OF_A_FLAT.toArray(String[]::new)).and(Sort.by("id")))).getContent();
    }

    private Filters filters(CurrentUser caller, String search, UUID wingId, String type, String use, String occupancy) {
        List<FieldViolation> errors = new ArrayList<>();
        String text = search == null ? "" : search.strip();
        if (text.length() > MAX_SEARCH) {
            errors.add(FieldViolation.size("search", 0, MAX_SEARCH));
        }
        String typeName = blank(type);
        if (!typeName.isEmpty() && !isType(typeName)) {
            errors.add(new FieldViolation("type", "validation.invalid"));
        }
        String useName = blank(use);
        if (!useName.isEmpty() && !isUse(useName)) {
            errors.add(new FieldViolation("use", "validation.invalid"));
        }
        String occupancyName = blank(occupancy);
        if (!occupancyName.isEmpty() && !isOccupancy(occupancyName)) {
            errors.add(new FieldViolation("occupancy", "validation.invalid"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException("invalid flat list filters", errors);
        }
        // O-F3-4, SEC-26: the number search follows the same rule as the people list
        return new Filters(wingId == null ? NO_WING : wingId, typeName, useName, occupancyName, text, MobileSearch.pattern(text, caller.can(Permission.PEOPLE_VIEW_MOBILE)));
    }

    @Transactional(readOnly = true)
    public FlatDetails get(CurrentUser caller, UUID id) {
        Flat flat = flats.findById(id).orElseThrow(() -> new NotFoundException("Flat not found"));
        return details(caller, flat);
    }

    /** The details of a flat for an answer, with both households. Full numbers only for a caller with the right (AC-8.3 of F-002). */
    FlatDetails details(CurrentUser caller, Flat flat) {
        return FlatMapper.toDetails(flat, societies.areaBasisOf(caller.societyId()),
                households.households(flat, caller.can(Permission.PEOPLE_VIEW_MOBILE)), usage.hasHistory(flat.getId()));
    }

    /** {@code %text%}, lower case, with the characters of LIKE escaped. Empty text gives an unused pattern. */
    static String likePattern(String text) {
        if (text.isEmpty()) {
            return "%";
        }
        return "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? "" : s.strip();
    }

    private static boolean isType(String name) {
        try {
            FlatType.valueOf(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isOccupancy(String name) {
        try {
            Occupancy.valueOf(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The history of a flat: ended links, newest move-out first (AC-8.1). 404 for a flat of another society. */
    @Transactional(readOnly = true)
    public PageResponse<com.hsp.flat.dto.LinkView> history(CurrentUser caller, UUID flatId, PageQuery page) {
        flats.findById(flatId).orElseThrow(() -> new NotFoundException("Flat not found"));
        return households.history(flatId, page, caller.can(Permission.PEOPLE_VIEW_MOBILE));
    }

    private static boolean isUse(String name) {
        try {
            FlatUse.valueOf(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
