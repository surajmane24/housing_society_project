package com.hsp.billing.dto;

import java.util.List;

public record MyBillPage(List<MyBillItem> items, int page, int size, long totalItems, List<MyBillFlat> flats) {}
