package com.hsp.common.export;

import java.util.UUID;

/** The two names on every file: the society and the person who made it. Implemented by the module that knows people, so that this package needs no feature. */
public interface ExportNames {

    String society(UUID societyId);

    String person(UUID memberId);
}
