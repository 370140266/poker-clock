package com.pokerclock.model.vo;

import com.pokerclock.model.entity.BlindLevel;
import com.pokerclock.model.entity.BlindStructure;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class BlindStructureVO {

    private BlindStructure structure;
    private List<BlindLevel> levels = new ArrayList<BlindLevel>();
}
