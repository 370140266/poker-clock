package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.LedgerCreateRequest;
import com.pokerclock.model.dto.LedgerUpdateRequest;
import com.pokerclock.model.entity.LedgerEntry;
import com.pokerclock.model.vo.LedgerVO;
import com.pokerclock.service.LedgerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@RestController
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping("/api/tournaments/{id}/ledger")
    public R<LedgerVO> ledger(@PathVariable Long id) {
        return R.ok(ledgerService.ledger(id));
    }

    @PostMapping("/api/tournaments/{id}/ledger")
    public R<LedgerEntry> create(@PathVariable Long id, @Valid @RequestBody LedgerCreateRequest request) {
        return R.ok(ledgerService.manualCreate(id, request));
    }

    @PutMapping("/api/ledger/{ledgerId}")
    public R<LedgerEntry> update(@PathVariable Long ledgerId,
                                 @RequestBody LedgerUpdateRequest request) {
        return R.ok(ledgerService.update(ledgerId, request));
    }

    @PostMapping("/api/ledger/{ledgerId}/cancel")
    public R<LedgerEntry> cancel(@PathVariable Long ledgerId) {
        return R.ok(ledgerService.cancel(ledgerId));
    }
}
