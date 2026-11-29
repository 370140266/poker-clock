package com.pokerclock.model.vo;

import com.pokerclock.model.entity.Tournament;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class TournamentDetailVO {

    private Tournament tournament;
    private String structureName;
    private String payoutTemplateName;
    private List<LevelVO> levels = new ArrayList<LevelVO>();
    private ClockSnapshot clock;
}
