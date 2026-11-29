package com.pokerclock.service;

import com.pokerclock.model.dto.IcmRequest;
import com.pokerclock.model.dto.OddsRequest;
import com.pokerclock.model.dto.SidePotRequest;
import com.pokerclock.model.vo.IcmResultVO;
import com.pokerclock.model.vo.OddsResultVO;
import com.pokerclock.model.vo.SidePotResultVO;
import com.pokerclock.service.calculator.EquityCalculator;
import com.pokerclock.service.calculator.IcmCalculator;
import com.pokerclock.service.calculator.SidePotCalculator;
import org.springframework.stereotype.Service;

@Service
public class ToolsService {

    private final EquityCalculator equityCalculator = new EquityCalculator();
    private final SidePotCalculator sidePotCalculator = new SidePotCalculator();
    private final IcmCalculator icmCalculator = new IcmCalculator();

    public OddsResultVO odds(OddsRequest request) {
        return equityCalculator.calculate(request);
    }

    public SidePotResultVO sidePots(SidePotRequest request) {
        return sidePotCalculator.calculate(request);
    }

    public IcmResultVO icm(IcmRequest request) {
        return icmCalculator.calculate(request);
    }

    public IcmResultVO chop(IcmRequest request) {
        return icmCalculator.calculate(request);
    }
}
