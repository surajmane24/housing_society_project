package com.hsp.society.service;

import com.hsp.common.limit.SocietyWaits;
import com.hsp.society.entity.Society;
import com.hsp.society.repository.SocietyRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reads of the society for other features (the profile shows its name). F-003 adds the rest. */
@Service
public class SocietyService {

    private final SocietyRepository societies;
    private final SocietyWaits waits;

    public SocietyService(SocietyRepository societies, SocietyWaits waits) {
        this.societies = societies;
        this.waits = waits;
    }

    public String nameOf(UUID societyId) {
        return societies.findById(societyId).map(Society::getName).orElse("");
    }

    /** What the area of a flat means in this society (Q2); shown next to every area. */
    public com.hsp.society.entity.AreaBasis areaBasisOf(UUID societyId) {
        return societies.findById(societyId).map(Society::getAreaBasis).orElse(com.hsp.society.entity.AreaBasis.CARPET);
    }

    /** The name and address of the society for a bill (F-004 D-17), read live. */
    public com.hsp.society.dto.Letterhead letterhead(UUID societyId) {
        return societies.findById(societyId).map(s -> new com.hsp.society.dto.Letterhead(s.getName(), s.getRegistrationNo(), s.getAddressLine1(),
                s.getAddressLine2(), s.getLocality(), s.getCity(), s.getStateCode(), s.getPinCode())).orElseThrow();
    }

    /**
     * Locks the society row until the end of the transaction. Every change of people takes this lock first (design 5.5),
     * so two admins cannot change the same society at the same moment. Only a few requests wait for it ({@link SocietyWaits}).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(UUID societyId) {
        waits.lock(societyId, () -> societies.findWithLockIfFree(societyId).isPresent(), () -> societies.findWithLockById(societyId));
    }
}
