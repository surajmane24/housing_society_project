package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** All bank accounts of the society: active ones first, then by name; at most 20, so there are no pages (E1). */
public record BankAccountList(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<BankAccountItem> items) {}
