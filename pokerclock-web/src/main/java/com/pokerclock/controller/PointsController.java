package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.PointsAdjustRequest;
import com.pokerclock.model.dto.PointsUserSaveRequest;
import com.pokerclock.model.vo.PointTransactionVO;
import com.pokerclock.model.vo.PointUserVO;
import com.pokerclock.service.PointsService;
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
@RequestMapping("/api/points")
public class PointsController {

    private final PointsService pointsService;

    public PointsController(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @GetMapping("/users")
    public R<List<PointUserVO>> list(@RequestParam(value = "keyword", required = false) String keyword) {
        return R.ok(pointsService.listUsers(keyword));
    }

    @PostMapping("/users")
    public R<PointUserVO> create(@Valid @RequestBody PointsUserSaveRequest request) {
        return R.ok(pointsService.createUser(request));
    }

    @PutMapping("/users/{id}")
    public R<PointUserVO> update(@PathVariable Long id, @Valid @RequestBody PointsUserSaveRequest request) {
        return R.ok(pointsService.updateUser(id, request));
    }

    @PostMapping("/users/{id}/adjust")
    public R<PointUserVO> adjust(@PathVariable Long id, @Valid @RequestBody PointsAdjustRequest request) {
        return R.ok(pointsService.adjust(id, request));
    }

    @GetMapping("/users/{id}/transactions")
    public R<List<PointTransactionVO>> transactions(@PathVariable Long id) {
        return R.ok(pointsService.transactions(id));
    }
}
