package com.hsp.billing.dto;

import java.util.List;

/** My dues, one entry for each of my flats (an Owner link wins over a Tenant link on the same flat). */
public record MyDues(List<MyFlatDues> flats) {}
