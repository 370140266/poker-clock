package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.PayoutTemplateSaveRequest;
import com.pokerclock.model.vo.PayoutTemplateVO;
import com.pokerclock.service.PayoutTemplateService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/payout-templates")
public class PayoutTemplateController {

    private final PayoutTemplateService payoutTemplateService;

    public PayoutTemplateController(PayoutTemplateService payoutTemplateService) {
        this.payoutTemplateService = payoutTemplateService;
    }

    @GetMapping
    public R<List<PayoutTemplateVO>> list() {
        return R.ok(payoutTemplateService.list());
    }

    @GetMapping("/{id}")
    public R<PayoutTemplateVO> get(@PathVariable Long id) {
        return R.ok(payoutTemplateService.get(id));
    }

    @PostMapping
    public R<PayoutTemplateVO> create(@Valid @RequestBody PayoutTemplateSaveRequest request) {
        return R.ok(payoutTemplateService.create(request));
    }

    @PutMapping("/{id}")
    public R<PayoutTemplateVO> update(@PathVariable Long id,
                                      @Valid @RequestBody PayoutTemplateSaveRequest request) {
        return R.ok(payoutTemplateService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        payoutTemplateService.delete(id);
        return R.ok();
    }

    @PostMapping("/{id}/clone")
    public R<PayoutTemplateVO> clone(@PathVariable Long id) {
        return R.ok(payoutTemplateService.clone(id));
    }
}
