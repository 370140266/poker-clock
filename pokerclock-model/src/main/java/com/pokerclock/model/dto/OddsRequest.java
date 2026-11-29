package com.pokerclock.model.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class OddsRequest {

    /** 玩家显示名称，第一个是 Hero */
    private List<String> names = new ArrayList<String>();

    /** 例如 ["As","Ah"]，可为空表示随机 */
    private List<String> hero = new ArrayList<String>();

    /** 每个对手的底牌，可留空表示随机手牌 */
    private List<List<String>> villains = new ArrayList<List<String>>();

    /** 公共牌 0-5 张 */
    private List<String> board = new ArrayList<String>();

    /** 已知死牌 */
    private List<String> dead = new ArrayList<String>();

    private Integer iterations;
}
