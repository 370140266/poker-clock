package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.vo.PublicPointsVO;
import com.pokerclock.service.PointsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/points")
public class PublicPointsController {

    private final PointsService pointsService;

    public PublicPointsController(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @GetMapping("/{token}")
    public R<PublicPointsVO> view(@PathVariable String token) {
        return R.ok(pointsService.publicView(token));
    }
}
