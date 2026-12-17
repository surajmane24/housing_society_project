package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** The current owners of a flat and their family (the owner household). */
public record OwnerHousehold(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LinkView> members) {}
