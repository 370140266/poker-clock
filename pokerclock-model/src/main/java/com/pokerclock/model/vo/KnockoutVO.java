package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class KnockoutVO {

    private Long id;
    private Long tournamentId;
    private Long eliminatedEntryId;
    private String eliminatedName;
    private Long eliminatorEntryId;
    private String eliminatorName;
    private String bountyType;
    private Long immediateCents;
    private Long carriedCents;
    private Long createdAt;
}
