package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.util.List;

@Data
public class BlindStructureSaveRequest {

    @NotBlank(message = "模板名称不能为空")
    private String name;

    private String description;

    @Valid
    @NotEmpty(message = "至少需要一个盲注级别")
    private List<BlindLevelItem> levels;
}
