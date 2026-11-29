package com.pokerclock.model.dto;

import lombok.Data;

@Data
public class EliminateRequest {

    private Long eliminatorEntryId;

    /** STANDARD / PROGRESSIVE */
    private String bountyType = "STANDARD";
}
