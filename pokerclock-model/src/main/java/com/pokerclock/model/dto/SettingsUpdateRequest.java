package com.pokerclock.model.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class SettingsUpdateRequest {

    private Map<String, String> settings = new LinkedHashMap<String, String>();
}
