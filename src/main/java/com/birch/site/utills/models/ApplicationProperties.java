package com.birch.site.utills.models;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
@Getter
@Setter
public class ApplicationProperties {



    @Value("${rabbitmq.exchange.name}")
    private String mq_exchange;
    @Value("${rabbitmq.routing.key}")
    private String mq_key;
    @Value("${spring.mail.username}")
    private String senderEmail;
    @Value("${spring.mail.password}")
    private String senderPassword;
    @Value("${spring.mail.port}")
    private String senderPort;
    @Value("${file.upload-dir}")
    private String uploadDir;


}

