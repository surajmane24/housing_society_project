package com.hsp.complaint.service.badexamples;

import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import java.util.List;

/** F-009 (trap 5): the answer of the raiser built from the whole timeline with a filter, with the reason of a removal, the number of the handler steps and a rule of its own. */
public class ResidentBadViews {

    public List<String> texts(ComplaintEntryRepository entries, Complaint c) {
        return c.getFlatId() == null ? List.of() : entries.fullTimeline(c.getId()).stream().map(ComplaintEntry::getReason).toList();
    }

    /** On its own, so that this getter alone must be found. */
    public static final class ResidentBadVersion {

        public long version(Complaint c) {
            return c.getStateVersion();
        }
    }
}
