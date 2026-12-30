package com.hsp.flat.service;

import com.hsp.common.error.HspException;
import com.hsp.flat.dto.MyFamilyResult;

/**
 * What became of a resident's try to add a family member: added, or refused because of the number or the address. The refusal is a result and not an
 * exception, because the try is counted (F-025 AC-12.8) and an exception would undo that.
 */
public record FamilyTry(MyFamilyResult added, HspException refusal) {

    /** For the controller, after the transaction: the result, or the refusal as an error answer. */
    public MyFamilyResult orThrow() {
        if (refusal != null) {
            throw refusal;
        }
        return added;
    }
}
