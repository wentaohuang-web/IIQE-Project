package com.ruoyi;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.ruoyi.system.mapper")
@EnableAsync
@EnableScheduling
public class IiqeAdminApplication {
    public static void main(String[] args) {
        SpringApplication.run(IiqeAdminApplication.class, args);
    }
}
