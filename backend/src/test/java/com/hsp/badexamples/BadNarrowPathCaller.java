package com.hsp.badexamples;

import com.hsp.common.contact.MobileNumber;
import com.hsp.people.store.AccessDirectory;
import com.hsp.society.store.SocietyStore;

/** F-024 G-F24-2: calls narrow cross-society paths that belong to other classes. */
public class BadNarrowPathCaller {
    private AccessDirectory directory;
    private SocietyStore societies;

    boolean ask(MobileNumber mobile) {
        return directory.mobileInUse(mobile) || societies.anyExists();
    }
}
