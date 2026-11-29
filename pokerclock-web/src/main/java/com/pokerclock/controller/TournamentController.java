package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.BlindLevelItem;
import com.pokerclock.model.dto.FinalizeRequest;
import com.pokerclock.model.dto.TournamentSaveRequest;
import com.pokerclock.model.vo.EventItemVO;
import com.pokerclock.model.vo.LedgerVO;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.TournamentDetailVO;
import com.pokerclock.model.vo.TournamentSummaryVO;
import com.pokerclock.service.EventLogService;
import com.pokerclock.service.LedgerService;
import com.pokerclock.service.PayoutService;
import com.pokerclock.service.TournamentService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/tournaments")
public class TournamentController {

    private final TournamentService tournamentService;
    private final PayoutService payoutService;
    private final LedgerService ledgerService;
    private final EventLogService eventLogService;

    public TournamentController(TournamentService tournamentService, PayoutService payoutService,
                                LedgerService ledgerService, EventLogService eventLogService) {
        this.tournamentService = tournamentService;
        this.payoutService = payoutService;
        this.ledgerService = ledgerService;
        this.eventLogService = eventLogService;
    }

    @GetMapping
    public R<List<TournamentSummaryVO>> list(@RequestParam(value = "keyword", required = false) String keyword,
                                             @RequestParam(value = "status", required = false) String status) {
        return R.ok(tournamentService.list(keyword, status));
    }

    @PostMapping
    public R<TournamentDetailVO> create(@Valid @RequestBody TournamentSaveRequest request) {
        return R.ok(tournamentService.create(request));
    }

    @GetMapping("/{id}")
    public R<TournamentDetailVO> detail(@PathVariable Long id) {
        return R.ok(tournamentService.detail(id));
    }

    @PutMapping("/{id}")
    public R<TournamentDetailVO> update(@PathVariable Long id,
                                        @Valid @RequestBody TournamentSaveRequest request) {
        return R.ok(tournamentService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        tournamentService.delete(id);
        return R.ok();
    }

    @PutMapping("/{id}/levels")
    public R<TournamentDetailVO> updateLevels(@PathVariable Long id,
                                              @Valid @RequestBody List<BlindLevelItem> levels) {
        return R.ok(tournamentService.updateLevels(id, levels));
    }

    @PostMapping("/{id}/close-registration")
    public R<TournamentDetailVO> closeRegistration(@PathVariable Long id) {
        return R.ok(tournamentService.closeRegistration(id));
    }

    @PostMapping("/{id}/finalize")
    public R<TournamentDetailVO> finalize(@PathVariable Long id,
                                          @RequestBody(required = false) FinalizeRequest request) {
        return R.ok(tournamentService.finalize(id, request));
    }

    @GetMapping("/{id}/payouts")
    public R<PayoutProjectionVO> payouts(@PathVariable Long id) {
        return R.ok(payoutService.projection(id));
    }

    @GetMapping("/{id}/settlement")
    public R<LedgerVO> settlement(@PathVariable Long id) {
        return R.ok(ledgerService.ledger(id));
    }

    @GetMapping("/{id}/events")
    public R<List<EventItemVO>> events(@PathVariable Long id,
                                       @RequestParam(value = "limit", defaultValue = "50") int limit) {
        return R.ok(eventLogService.recent(id, Math.max(1, Math.min(limit, 200))));
    }
}
