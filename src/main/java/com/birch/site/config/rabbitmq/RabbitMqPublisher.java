package com.birch.site.config.rabbitmq;

import com.birch.site.utills.models.ApplicationProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class RabbitMqPublisher {

    private final RabbitAdmin rabbitAdmin;

    private final ApplicationProperties applicationProperties;
    private final ObjectMapper objectMapper;



    public <T> void publishToOutQueue(T response, String outQueue) {
        try {
            if (response == null || StringUtils.isEmpty(outQueue)) {
                log.warn("Cannot publish null response or empty queue name. Response: {}, Queue: {}", response, outQueue);
                return;
            }

            log.info("Publishing object of type: {}", response.getClass().getName());
            log.info("Object content: {}", objectMapper.writeValueAsString(response));

            String mqExchange = outQueue + "_" + applicationProperties.getMq_exchange();
            String mqKey = outQueue + "_" + applicationProperties.getMq_key();

            log.debug("Publishing to exchange: {}, key: {}", mqExchange, mqKey);

            // Declare the exchange
            DirectExchange exchange = new DirectExchange(mqExchange);
            rabbitAdmin.declareExchange(exchange);

            Queue queue = new Queue(outQueue, true, false, false);
            try {
                rabbitAdmin.declareQueue(queue);
            } catch (Exception e) {
                log.warn("Queue declaration might have failed, continuing...", e);
            }

            // Declare the binding between the exchange and the queue
            Binding binding = BindingBuilder.bind(queue).to(exchange).with(mqKey);
            rabbitAdmin.declareBinding(binding);

            // Set the message converter and publish the message
            rabbitAdmin.getRabbitTemplate().setMessageConverter(new Jackson2JsonMessageConverter());
            rabbitAdmin.getRabbitTemplate().convertAndSend(mqExchange, mqKey, response);

            log.info("Successfully published message to queue: {}", outQueue);
        } catch (Exception e) {
            log.error("Failed to publish message to queue: {}. Error: {}", outQueue, e.getMessage(), e);
            throw new RuntimeException("Failed to publish message to queue: " + outQueue, e);
        }
    }


}