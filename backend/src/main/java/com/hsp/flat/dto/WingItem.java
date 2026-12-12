package com.hsp.flat.dto;

import java.util.UUID;

/** A wing with the number of its flats and of the flats that have people living in them (F-003 design 3.2). */
public record WingItem(UUID id, String code, String name, long flatCount, long occupiedFlatCount, long version) {}
