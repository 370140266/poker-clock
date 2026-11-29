package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class EventItemVO {

    private String type;
    private String message;
    private Long createdAt;
}
