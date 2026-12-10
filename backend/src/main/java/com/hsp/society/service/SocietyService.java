package com.hsp.society.service;

import com.hsp.society.entity.Society;
import com.hsp.society.repository.SocietyRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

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
}
