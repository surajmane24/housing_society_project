package com.hsp.badexamples;

import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;

/** ADR-014, F-005 AC-13.4: a PDF that calls an address when it is opened. */
public class BadPdfLink {

    public PDActionURI go(String address) {
        PDActionURI action = new PDActionURI();
        action.setURI(address);
        return action;
    }
}
