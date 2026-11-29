package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.RegistrationDecisionRequest;
import com.pokerclock.model.vo.RegistrationRequestVO;
import com.pokerclock.service.SelfRegistrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/tournaments/{id}/registrations")
public class RegistrationAdminController {

    private final SelfRegistrationService selfRegistrationService;

    public RegistrationAdminController(SelfRegistrationService selfRegistrationService) {
        this.selfRegistrationService = selfRegistrationService;
    }

    @GetMapping
    public R<List<RegistrationRequestVO>> list(@PathVariable Long id,
                                                @RequestParam(value = "status", required = false) String status) {
        return R.ok(selfRegistrationService.list(id, status));
    }

    @PostMapping("/{requestId}/approve")
    public R<RegistrationRequestVO> approve(@PathVariable Long id, @PathVariable Long requestId,
                                            @Valid @RequestBody(required = false) RegistrationDecisionRequest request) {
        return R.ok(selfRegistrationService.approve(id, requestId, request));
    }

    @PostMapping("/{requestId}/reject")
    public R<RegistrationRequestVO> reject(@PathVariable Long id, @PathVariable Long requestId,
                                           @Valid @RequestBody(required = false) RegistrationDecisionRequest request) {
        return R.ok(selfRegistrationService.reject(id, requestId, request));
    }
}
