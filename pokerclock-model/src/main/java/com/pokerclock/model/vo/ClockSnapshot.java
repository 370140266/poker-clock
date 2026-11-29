package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ClockSnapshot {

    private Long tournamentId;
    private String tournamentName;
    private String tournamentStatus;
    private String currencySymbol;

    private String timerStatus;
    private Integer version;
    private Long serverNow;

    private Long levelId;
    private Integer levelOrder;
    private Integer levelCount;
    private Boolean isBreak;
    private String levelLabel;
    private Integer smallBlind;
    private Integer bigBlind;
    private Integer ante;
    private Integer durationSeconds;

    private Long remainingMs;
    private Long levelEndsAt;
    private Long overtimeMs;
    private Long elapsedMs;
    private Boolean autoAdvance;

    private Integer playersActive;
    private Integer entriesTotal;
    private Long totalChips;
    private Long avgStack;

    private Long buyInCents;
    private Long bountyCents;
    private Long prizePoolCents;
    private Long bountyPoolCents;
    private Integer paidPlaces;
    private List<PayoutRowVO> payouts = new ArrayList<PayoutRowVO>();

    private Boolean registrationClosed;
    private LevelVO nextLevel;
    private List<EventItemVO> recentEvents = new ArrayList<EventItemVO>();
}
