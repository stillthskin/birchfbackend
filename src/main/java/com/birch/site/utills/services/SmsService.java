package com.birch.site.utills.services;

import com.birch.site.otp.model.dtos.response.OtpDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
@Slf4j
public class SmsService {

    private static final String OTP_SMS_QUEUE = "otp_sms_queue";

    private final ObjectMapper objectMapper;


    public SmsService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }


    /**
     * RabbitMQ OTP SMS Consumer
     */
    @RabbitListener(
            queues = OTP_SMS_QUEUE,
            containerFactory = "rabbitListenerContainerFactory"
    )
    public void processOtpSms(
            Message message,
            Channel channel
    ) {

        long deliveryTag =
                message.getMessageProperties().getDeliveryTag();

        try {

            String body = new String(
                    message.getBody(),
                    StandardCharsets.UTF_8
            );


            log.info("Received OTP SMS message: {}", body);


            OtpDto otpEvent =
                    objectMapper.readValue(body, OtpDto.class);


            log.info(
                    "Processing OTP SMS for phone: {}",
                    otpEvent.getPhone()
            );


            handleOtpSms(otpEvent);


            // Acknowledge successful processing
            channel.basicAck(
                    deliveryTag,
                    false
            );


        } catch (Exception e) {

            log.error(
                    "Failed processing OTP SMS message",
                    e
            );

            try {

                // Reject message and do not requeue
                channel.basicNack(
                        deliveryTag,
                        false,
                        false
                );

            } catch (Exception nackException) {

                log.error(
                        "Failed sending RabbitMQ NACK",
                        nackException
                );
            }
        }
    }


    /**
     * Send OTP SMS
     */
    public void handleOtpSms(OtpDto otpEvent) {

        sendSms(
                otpEvent.getPhone(),
                "Your OTP is: " + otpEvent.getOtp()
        );
    }


    /**
     * SMS Gateway Integration
     */
    public void sendSms(
            String to,
            String message
    ) {

        String sender = "Ndovu Pay";


        try {

            String encodedMessage =
                    URLEncoder.encode(
                            message,
                            StandardCharsets.UTF_8.toString()
                    );


            String sendSmsUrl =
                    "https://click.weiserstamm.com/api/PushSMS"
                            + "?mobile="
                            + URLEncoder.encode(
                            to,
                            StandardCharsets.UTF_8
                    )
                            + "&shortcode="
                            + URLEncoder.encode(
                            sender,
                            StandardCharsets.UTF_8
                    )
                            + "&username=spaotp_api_user"
                            + "&password=65RopdFIS-H47lNv4kg@-Lw5nrS-m5d5enP"
                            + "&message="
                            + encodedMessage;


            URI uri = new URI(sendSmsUrl);


            try (
                    CloseableHttpClient client =
                            HttpClientBuilder
                                    .create()
                                    .build();

                    CloseableHttpResponse response =
                            client.execute(
                                    new HttpPost(uri)
                            );

                    InputStream input =
                            response.getEntity()
                                    .getContent()
            ) {

                String responseBody =
                        IOUtils.toString(
                                input,
                                StandardCharsets.UTF_8
                        );


                log.info(
                        "SMS Gateway Response: {}",
                        responseBody
                );
            }


        } catch (Exception e) {

            log.error(
                    "SMS Sending Error: {}",
                    e.getMessage(),
                    e
            );
        }
    }
}