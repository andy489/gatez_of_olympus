package com.sportradar.gatez;

import com.sportradar.gatez.config.AppUiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppUiProperties.class)
public class GatezOfOlympusServer {

    public static void main(String[] args) {
        SpringApplication.run(GatezOfOlympusServer.class, args);
    }
}
