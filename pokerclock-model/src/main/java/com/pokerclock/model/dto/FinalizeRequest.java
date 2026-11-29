package com.pokerclock.model.dto;

import lombok.Data;

import java.util.List;

@Data
public class FinalizeRequest {

    /** 仍在场选手按名次从 1 开始的 entryId 顺序，可选 */
    private List<Long> finishOrder;

    /** 按名次自定义奖金，需恰好等于奖池，可选 */
    private List<PayoutOverride> payouts;

    @Data
    public static class PayoutOverride {
        private Integer rank;
        private Long amountCents;
    }
}
