package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.SettingsUpdateRequest;
import com.pokerclock.service.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public R<Map<String, String>> get() {
        return R.ok(settingsService.getAll());
    }

    @PutMapping
    public R<Map<String, String>> update(@RequestBody SettingsUpdateRequest request) {
        return R.ok(settingsService.update(request.getSettings()));
    }
}
