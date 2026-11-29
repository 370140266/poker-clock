package com.pokerclock.model.dto;

import lombok.Data;

@Data
public class LedgerUpdateRequest {

    private Boolean paid;

    private Long amountCents;

    private String note;
}
