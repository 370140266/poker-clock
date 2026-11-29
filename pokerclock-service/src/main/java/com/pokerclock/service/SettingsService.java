package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.model.entity.AppSetting;
import com.pokerclock.service.mapper.AppSettingMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SettingsService {

    public static final String CLUB_NAME = "clubName";
    public static final String CURRENCY_SYMBOL = "currencySymbol";
    public static final String PUBLIC_BASE_URL = "publicBaseUrl";
    public static final String DEFAULT_BUY_IN = "defaultBuyInCents";
    public static final String DEFAULT_FEE = "defaultFeeCents";
    public static final String DEFAULT_BOUNTY = "defaultBountyCents";
    public static final String DEFAULT_ADD_ON = "defaultAddOnCents";
    public static final String DEFAULT_ADD_ON_CHIPS = "defaultAddOnChips";
    public static final String DEFAULT_STARTING_STACK = "defaultStartingStack";
    public static final String DEFAULT_TABLE_COUNT = "defaultTableCount";
    public static final String DEFAULT_SEATS_PER_TABLE = "defaultSeatsPerTable";
    public static final String DEFAULT_LATE_ENTRY_LEVEL = "defaultLateEntryUntilLevel";
    public static final String DEFAULT_MAX_REENTRIES = "defaultMaxReentries";
    public static final String DEFAULT_REBUY_LEVEL = "defaultRebuyUntilLevel";
    public static final String DEFAULT_ADDON_LEVEL = "defaultAddonUntilLevel";

    private static final Set<String> ALLOWED_KEYS = new LinkedHashSet<String>(Arrays.asList(
            CLUB_NAME, CURRENCY_SYMBOL, PUBLIC_BASE_URL, DEFAULT_BUY_IN, DEFAULT_FEE, DEFAULT_BOUNTY,
            DEFAULT_ADD_ON, DEFAULT_ADD_ON_CHIPS, DEFAULT_STARTING_STACK,
            DEFAULT_TABLE_COUNT, DEFAULT_SEATS_PER_TABLE, DEFAULT_LATE_ENTRY_LEVEL,
            DEFAULT_MAX_REENTRIES, DEFAULT_REBUY_LEVEL, DEFAULT_ADDON_LEVEL
    ));

    private final AppSettingMapper appSettingMapper;

    public SettingsService(AppSettingMapper appSettingMapper) {
        this.appSettingMapper = appSettingMapper;
    }

    public Map<String, String> defaults() {
        Map<String, String> map = new LinkedHashMap<String, String>();
        map.put(CLUB_NAME, "PokerClock 俱乐部");
        map.put(CURRENCY_SYMBOL, "¥");
        map.put(PUBLIC_BASE_URL, "");
        map.put(DEFAULT_BUY_IN, "10000");
        map.put(DEFAULT_FEE, "0");
        map.put(DEFAULT_BOUNTY, "0");
        map.put(DEFAULT_ADD_ON, "5000");
        map.put(DEFAULT_ADD_ON_CHIPS, "5000");
        map.put(DEFAULT_STARTING_STACK, "10000");
        map.put(DEFAULT_TABLE_COUNT, "2");
        map.put(DEFAULT_SEATS_PER_TABLE, "9");
        map.put(DEFAULT_LATE_ENTRY_LEVEL, "6");
        map.put(DEFAULT_MAX_REENTRIES, "2");
        map.put(DEFAULT_REBUY_LEVEL, "8");
        map.put(DEFAULT_ADDON_LEVEL, "6");
        return map;
    }

    public Map<String, String> getAll() {
        Map<String, String> result = defaults();
        List<AppSetting> list = appSettingMapper.selectList(new QueryWrapper<AppSetting>().orderByAsc("setting_key"));
        for (AppSetting setting : list) {
            result.put(setting.getSettingKey(), setting.getSettingValue());
        }
        return result;
    }

    public Map<String, String> getPublic() {
        Map<String, String> all = getAll();
        Map<String, String> pub = new LinkedHashMap<String, String>();
        pub.put(CLUB_NAME, all.get(CLUB_NAME));
        pub.put(CURRENCY_SYMBOL, all.get(CURRENCY_SYMBOL));
        return pub;
    }

    public String get(String key, String defaultValue) {
        AppSetting setting = appSettingMapper.selectById(key);
        return setting == null || setting.getSettingValue() == null ? defaultValue : setting.getSettingValue();
    }

    public long getLong(String key, long defaultValue) {
        try {
            return Long.parseLong(get(key, String.valueOf(defaultValue)).trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }

    public int getInt(String key, int defaultValue) {
        return (int) getLong(key, defaultValue);
    }

    @Transactional
    public Map<String, String> update(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return getAll();
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (!ALLOWED_KEYS.contains(entry.getKey())) {
                throw com.pokerclock.common.exception.BizException.badRequest("未知设置项: " + entry.getKey());
            }
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            AppSetting setting = appSettingMapper.selectById(entry.getKey());
            if (setting == null) {
                setting = new AppSetting();
                setting.setSettingKey(entry.getKey());
                setting.setSettingValue(value);
                appSettingMapper.insert(setting);
            } else {
                setting.setSettingValue(value);
                appSettingMapper.updateById(setting);
            }
        }
        return getAll();
    }

    @Transactional
    public void putIfAbsent(String key, String value) {
        if (appSettingMapper.selectById(key) == null) {
            AppSetting setting = new AppSetting();
            setting.setSettingKey(key);
            setting.setSettingValue(value);
            appSettingMapper.insert(setting);
        }
    }
}
