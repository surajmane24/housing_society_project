package com.hsp.society.service;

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

    public SocietyService(SocietyRepository societies) {
        this.societies = societies;
    }

    public String nameOf(UUID societyId) {
        return societies.findById(societyId).map(Society::getName).orElse("");
    }

    /** What the area of a flat means in this society (Q2); shown next to every area. */
    public com.hsp.society.entity.AreaBasis areaBasisOf(UUID societyId) {
        return societies.findById(societyId).map(Society::getAreaBasis).orElse(com.hsp.society.entity.AreaBasis.CARPET);
    }

    /**
     * Locks the society row until the end of the transaction. Every change of people takes this lock first (design 5.5),
     * so two admins cannot change the same society at the same moment.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(UUID societyId) {
        societies.findWithLockById(societyId);
    }
}
