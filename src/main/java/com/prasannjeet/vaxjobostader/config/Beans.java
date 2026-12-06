package com.prasannjeet.vaxjobostader.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prasannjeet.vaxjobostader.jpa.HouseRepository;
import com.prasannjeet.vaxjobostader.jpa.UserSelectedHomesRepository;
import com.prasannjeet.vaxjobostader.service.SlackService;
import com.prasannjeet.vaxjobostader.service.SlackServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@RequiredArgsConstructor
public class Beans {

    private final HouseRepository houseRepository;
    private final UserSelectedHomesRepository userSelectedHomesRepository;
    private final AppConfig appConfig;

    @Bean
    public SlackService lastUpdatedService() {
        return new SlackServiceImpl(houseRepository, userSelectedHomesRepository, appConfig);
    }

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }

    /** Single thread for the sync jobs: list sync and detail ticks never overlap. */
    @Bean
    @Primary
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler s = new ThreadPoolTaskScheduler();
        s.setPoolSize(1);
        s.setThreadNamePrefix("house-detail-");
        s.setWaitForTasksToCompleteOnShutdown(true);
        s.setAwaitTerminationSeconds(30);
        return s;
    }

    /**
     * Separate thread for the stall monitor, so a sync job stuck on the shared
     * thread cannot also silence the alert about it.
     */
    @Bean
    public TaskScheduler alertScheduler() {
        ThreadPoolTaskScheduler s = new ThreadPoolTaskScheduler();
        s.setPoolSize(1);
        s.setThreadNamePrefix("alerts-");
        return s;
    }
}
