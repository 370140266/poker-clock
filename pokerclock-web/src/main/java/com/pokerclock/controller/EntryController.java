package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.ChargeActionRequest;
import com.pokerclock.model.dto.EliminateRequest;
import com.pokerclock.model.dto.EntryCreateRequest;
import com.pokerclock.model.vo.EntryVO;
import com.pokerclock.model.vo.KnockoutVO;
import com.pokerclock.service.EntryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tournaments/{id}")
public class EntryController {

    private final EntryService entryService;

    public EntryController(EntryService entryService) {
        this.entryService = entryService;
    }

    @GetMapping("/entries")
    public R<List<EntryVO>> entries(@PathVariable Long id) {
        return R.ok(entryService.list(id));
    }

    @PostMapping("/entries")
    public R<EntryVO> register(@PathVariable Long id, @RequestBody EntryCreateRequest request) {
        return R.ok(entryService.register(id, request));
    }

    @PostMapping("/entries/{entryId}/rebuy")
    public R<EntryVO> rebuy(@PathVariable Long id, @PathVariable Long entryId,
                            @RequestBody(required = false) ChargeActionRequest request) {
        return R.ok(entryService.rebuy(id, entryId, request));
    }

    @PostMapping("/entries/{entryId}/addon")
    public R<EntryVO> addon(@PathVariable Long id, @PathVariable Long entryId,
                            @RequestBody(required = false) ChargeActionRequest request) {
        return R.ok(entryService.addon(id, entryId, request));
    }

    @PostMapping("/entries/{entryId}/eliminate")
    public R<EntryVO> eliminate(@PathVariable Long id, @PathVariable Long entryId,
                                @RequestBody(required = false) EliminateRequest request) {
        return R.ok(entryService.eliminate(id, entryId, request));
    }

    @PostMapping("/entries/undo-elimination")
    public R<EntryVO> undoElimination(@PathVariable Long id) {
        return R.ok(entryService.undoLastElimination(id));
    }

    @GetMapping("/knockouts")
    public R<List<KnockoutVO>> knockouts(@PathVariable Long id) {
        return R.ok(entryService.knockouts(id));
    }
}
