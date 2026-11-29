package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class PublicRegistrationInfoVO {

    private Long id;
    private String name;
    private String status;
    private Long buyInCents;
    private Long feeCents;
    private Long bountyCents;
    private Integer startingStack;
    private String currencySymbol;
    private Integer lateEntryUntilLevel;
    private Integer entriesTotal;
    private Boolean registrationOpen;
    private String closedReason;
}
