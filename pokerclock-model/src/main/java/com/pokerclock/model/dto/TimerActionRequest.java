package com.pokerclock.model.dto;

import lombok.Data;

@Data
public class TimerActionRequest {

    private Integer expectedVersion;

    /** 加时/减时的秒数 */
    private Integer seconds = 60;

    /** 自动进入下一关开关 */
    private Boolean enabled;
}
