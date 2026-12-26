package com.hsp.complaint.service;

import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import java.util.UUID;

/**
 * The cleaned values of the form of a complaint. {@code unknown...}: something was sent that is not in the list.
 *
 * @param place null when nothing was typed
 */
record ComplaintContent(ComplaintCategory category, boolean unknownCategory, ComplaintAbout about, boolean unknownAbout, UUID flatId, String place, String title, String description) {

    /** No text of a person may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintContent";
    }
}
