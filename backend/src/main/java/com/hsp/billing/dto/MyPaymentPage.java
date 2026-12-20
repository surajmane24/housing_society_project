package com.hsp.billing.dto;

import java.util.List;

/** My payments, newest receipt first; {@code flats} are the flats of the caller for the filter. */
public record MyPaymentPage(List<PaymentListItem> items, int page, int size, long totalItems, List<MyBillFlat> flats) {}
