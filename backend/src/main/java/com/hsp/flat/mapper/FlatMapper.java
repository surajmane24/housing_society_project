package com.hsp.flat.mapper;

import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.FlatListItem;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.dto.WingRef;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.service.LinkQueryService;
import com.hsp.society.entity.AreaBasis;

/** Flat entity to the answers of the API. */
public final class FlatMapper {

    private FlatMapper() {
    }

    public static FlatListItem toListItem(Flat f, LinkQueryService.RowFacts facts) {
        return new FlatListItem(f.getId(), f.getLabel(), f.getWing().getId(), f.getFloor(), f.getType(), f.getUse(), f.getArea(), facts.occupancy(),
                facts.primaryOwnerName(), facts.tenantName(), facts.agreementExpired(), f.getVersion());
    }

    public static FlatDetails toDetails(Flat f, AreaBasis areaBasis, LinkQueryService.Households households, boolean hasHistory) {
        return new FlatDetails(f.getId(), f.getLabel(), new WingRef(f.getWing().getId(), f.getWing().getCode(), f.getWing().getName()),
                f.getNumber(), f.getFloor(), f.getType(), f.getUse(), f.getArea(), areaBasis, f.getShareCertificateNo(), f.isOwnerLivesHere(),
                households.occupancy(), hasHistory, f.getVersion(), households.owner(), households.tenant());
    }
}
