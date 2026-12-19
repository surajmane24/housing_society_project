package com.hsp.society.dto;

/** The society's name and address as printed on a bill (F-004 D-17). Only what a bill shows; no tax numbers. */
public record Letterhead(String name, String registrationNo, String addressLine1, String addressLine2, String locality, String city,
        String stateCode, String pinCode) {}
