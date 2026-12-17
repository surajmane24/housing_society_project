package com.hsp.flat.badexamples;

import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.repository.FlatLinkRepository;

/** G-F3-3: a flat service that saves a link without the role sync and the audit row of the link command service. */
public class BadLinkWriter {
    private FlatLinkRepository links;

    public void save(FlatLink link) {
        links.save(link);
    }
}
