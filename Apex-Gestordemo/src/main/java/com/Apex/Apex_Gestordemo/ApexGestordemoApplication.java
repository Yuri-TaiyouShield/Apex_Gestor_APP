package com.Apex.Apex_Gestordemo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {
        "com.apexgestor",
        "com.Apex.Apex_Gestordemo",
        "Controller",
        "Service",
        "Repository",
        "Model",
        "DTO"
})
@EntityScan({"com.apexgestor", "Model"})
@EnableJpaRepositories({"com.apexgestor", "Repository"})
@EnableScheduling
@EnableCaching
public class ApexGestordemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApexGestordemoApplication.class, args);
    }
}
