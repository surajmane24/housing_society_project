package com.hsp.flat.dto;

import java.util.UUID;

/** The wing of a flat, as shown on the flat. */
public record WingRef(UUID id, String code, String name) {}
