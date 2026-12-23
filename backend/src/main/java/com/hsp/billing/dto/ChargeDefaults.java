package com.hsp.billing.dto;

import com.hsp.society.entity.AreaBasis;
import java.time.LocalDate;

/** What a new one-time charge starts with (F-006 E1): today in India as the charge date, the proposed and the latest due date, the basis of area. */
public record ChargeDefaults(LocalDate chargeDate, LocalDate dueDate, LocalDate maxDueDate, AreaBasis areaBasis) {}
