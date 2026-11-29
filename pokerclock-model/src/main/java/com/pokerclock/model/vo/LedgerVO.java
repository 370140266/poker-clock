package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class LedgerVO {

    private Long tournamentId;
    private String tournamentName;

    private Long prizePoolCents;
    private Long bountyPoolCents;
    private Long feeTotalCents;
    private Long foodTotalCents;
    private Long refundTotalCents;
    private Long totalChargesCents;
    private Long totalAwardsCents;
    private Boolean balanced;

    private List<LedgerItemVO> entries = new ArrayList<LedgerItemVO>();
    private List<LedgerPlayerRowVO> players = new ArrayList<LedgerPlayerRowVO>();
    private List<TransferVO> transfers = new ArrayList<TransferVO>();
}
