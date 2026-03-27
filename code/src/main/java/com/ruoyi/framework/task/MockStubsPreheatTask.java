package com.ruoyi.framework.task;

import com.ruoyi.system.service.IExamService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MockStubsPreheatTask {

    private final IExamService examService;

    @Scheduled(cron = "0 30 2 * * ?")
    public void preheatMockStubs() {
        log.info("[模考存根预热任务] 开始执行...");
        try {
            examService.preheatMockStubs();
            log.info("[模考存根预热任务] 执行完成");
        } catch (Exception e) {
            log.error("[模考存根预热任务] 执行异常", e);
        }
    }
}

