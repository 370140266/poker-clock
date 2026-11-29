package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.IcmRequest;
import com.pokerclock.model.dto.OddsRequest;
import com.pokerclock.model.dto.SidePotRequest;
import com.pokerclock.model.vo.IcmResultVO;
import com.pokerclock.model.vo.OddsResultVO;
import com.pokerclock.model.vo.SidePotResultVO;
import com.pokerclock.service.ToolsService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tools")
public class ToolsController {

    private final ToolsService toolsService;

    public ToolsController(ToolsService toolsService) {
        this.toolsService = toolsService;
    }

    @PostMapping("/odds")
    public R<OddsResultVO> odds(@RequestBody OddsRequest request) {
        return R.ok(toolsService.odds(request));
    }

    @PostMapping("/side-pots")
    public R<SidePotResultVO> sidePots(@RequestBody SidePotRequest request) {
        return R.ok(toolsService.sidePots(request));
    }

    @PostMapping("/icm")
    public R<IcmResultVO> icm(@RequestBody IcmRequest request) {
        return R.ok(toolsService.icm(request));
    }

    @PostMapping("/chop")
    public R<IcmResultVO> chop(@RequestBody IcmRequest request) {
        return R.ok(toolsService.chop(request));
    }
}
