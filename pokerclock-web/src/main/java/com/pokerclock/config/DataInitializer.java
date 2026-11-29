package com.pokerclock.config;

import com.pokerclock.service.SeedDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SeedDataService seedDataService;

    public DataInitializer(SeedDataService seedDataService) {
        this.seedDataService = seedDataService;
    }

    @Override
    public void run(String... args) {
        seedDataService.ensureSeedData();
        log.info("PokerClock 初始化完成：默认设置、盲注模板与奖励模板已就绪");
    }
}
