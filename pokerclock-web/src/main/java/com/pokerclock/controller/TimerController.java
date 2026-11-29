package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.TimerActionRequest;
import com.pokerclock.model.vo.ClockSnapshot;
import com.pokerclock.service.TimerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{id}/timer")
public class TimerController {

    private final TimerService timerService;

    public TimerController(TimerService timerService) {
        this.timerService = timerService;
    }

    @GetMapping
    public R<ClockSnapshot> snapshot(@PathVariable Long id) {
        return R.ok(timerService.snapshot(id));
    }

    @PostMapping("/start")
    public R<ClockSnapshot> start(@PathVariable Long id,
                                  @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.start(id, request));
    }

    @PostMapping("/resume")
    public R<ClockSnapshot> resume(@PathVariable Long id,
                                   @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.resume(id, request));
    }

    @PostMapping("/pause")
    public R<ClockSnapshot> pause(@PathVariable Long id,
                                  @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.pause(id, request));
    }

    @PostMapping("/next")
    public R<ClockSnapshot> next(@PathVariable Long id,
                                 @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.next(id, request));
    }

    @PostMapping("/previous")
    public R<ClockSnapshot> previous(@PathVariable Long id,
                                     @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.previous(id, request));
    }

    @PostMapping("/reset")
    public R<ClockSnapshot> reset(@PathVariable Long id,
                                  @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.reset(id, request));
    }

    @PostMapping("/add-time")
    public R<ClockSnapshot> addTime(@PathVariable Long id,
                                    @RequestBody(required = false) TimerActionRequest request) {
        return R.ok(timerService.addTime(id, request));
    }

    @PostMapping("/auto-advance")
    public R<ClockSnapshot> autoAdvance(@PathVariable Long id,
                                        @RequestBody TimerActionRequest request) {
        return R.ok(timerService.setAutoAdvance(id, request));
    }
}
