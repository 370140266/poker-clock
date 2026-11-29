package com.pokerclock.model.dto;

import lombok.Data;

@Data
public class EntryCreateRequest {

    private Long playerId;

    private String name;

    private String phone;

    private Boolean paid = Boolean.TRUE;

    private String note;
}
