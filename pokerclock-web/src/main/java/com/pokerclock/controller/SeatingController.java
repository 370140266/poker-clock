package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.SeatDrawRequest;
import com.pokerclock.model.dto.SeatMoveRequest;
import com.pokerclock.model.vo.SeatBalanceMoveVO;
import com.pokerclock.model.vo.SeatingVO;
import com.pokerclock.service.SeatService;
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
@RequestMapping("/api/tournaments/{id}/seating")
public class SeatingController {

    private final SeatService seatService;

    public SeatingController(SeatService seatService) {
        this.seatService = seatService;
    }

    @GetMapping
    public R<SeatingVO> seating(@PathVariable Long id) {
        return R.ok(seatService.seating(id));
    }

    @PostMapping("/draw")
    public R<SeatingVO> draw(@PathVariable Long id, @Valid @RequestBody(required = false) SeatDrawRequest request) {
        return R.ok(seatService.draw(id, request));
    }

    @GetMapping("/balance")
    public R<List<SeatBalanceMoveVO>> balance(@PathVariable Long id) {
        return R.ok(seatService.balanceSuggestions(id));
    }

    @PostMapping("/balance/apply")
    public R<SeatingVO> applyBalance(@PathVariable Long id) {
        return R.ok(seatService.applyBalance(id));
    }

    @PutMapping("/entries/{entryId}")
    public R<SeatingVO> move(@PathVariable Long id, @PathVariable Long entryId,
                             @Valid @RequestBody SeatMoveRequest request) {
        return R.ok(seatService.move(id, entryId, request));
    }
}
