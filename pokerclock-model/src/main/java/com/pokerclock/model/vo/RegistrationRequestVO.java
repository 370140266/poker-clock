package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class RegistrationRequestVO {

    private Long id;
    private Long tournamentId;
    private String name;
    private String phone;
    private String note;
    private String status;
    private Long entryId;
    private String decisionNote;
    private Long createdAt;
    private Long decidedAt;
}
