package com.yubi.bondengine;

import com.yubi.bondengine.api.PricingService;
import com.yubi.bondengine.api.RequestMapper;
import com.yubi.bondengine.api.ResponseMapper;
import com.yubi.bondengine.batch.BatchPricingEngine;
import com.yubi.bondengine.batch.CachingScheduleProvider;
import com.yubi.bondengine.batch.RequestPricer;
import com.yubi.bondengine.schedule.CashFlowScheduleGenerator;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class EngineConfiguration {

    @Bean
    CachingScheduleProvider scheduleCache(@Value("${bond-engine.cache.maximum-schedules}") long maximumSchedules) {
        return new CachingScheduleProvider(new CashFlowScheduleGenerator(), maximumSchedules);
    }

    @Bean
    RequestPricer requestPricer(CachingScheduleProvider scheduleCache) {
        return new RequestPricer(scheduleCache);
    }

    @Bean(destroyMethod = "close")
    BatchPricingEngine batchPricingEngine(@Value("${bond-engine.batch.parallelism}") int parallelism,
                                          @Value("${bond-engine.batch.queue-capacity}") int queueCapacity) {
        int threads = parallelism > 0 ? parallelism : Runtime.getRuntime().availableProcessors();
        return new BatchPricingEngine(threads, queueCapacity);
    }

    @Bean
    PricingService pricingService(Validator validator, RequestPricer requestPricer, BatchPricingEngine engine) {
        return new PricingService(validator, new RequestMapper(), new ResponseMapper(), requestPricer, engine);
    }
}
