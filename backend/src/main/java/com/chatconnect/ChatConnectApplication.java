package com.chatconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ChatConnectApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatConnectApplication.class, args);
    }
}
