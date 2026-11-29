package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.SelfRegistrationRequest;
import com.pokerclock.model.vo.PublicRegistrationInfoVO;
import com.pokerclock.model.vo.PublicRegistrationResultVO;
import com.pokerclock.service.SelfRegistrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

@RestController
@RequestMapping("/api/public")
public class PublicRegistrationController {

    private final SelfRegistrationService selfRegistrationService;

    public PublicRegistrationController(SelfRegistrationService selfRegistrationService) {
        this.selfRegistrationService = selfRegistrationService;
    }

    @GetMapping("/tournaments/{id}/registration-info")
    public R<PublicRegistrationInfoVO> info(@PathVariable Long id) {
        return R.ok(selfRegistrationService.info(id));
    }

    @PostMapping("/tournaments/{id}/registrations")
    public R<PublicRegistrationResultVO> submit(@PathVariable Long id,
                                                @Valid @RequestBody SelfRegistrationRequest request,
                                                HttpServletRequest servletRequest) {
        return R.ok(selfRegistrationService.submit(id, request, clientKey(servletRequest)));
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
