package com.birch.site.config.rabbitmq;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableRabbit
public class RabbitMQConfig {

    @Value("${spring.rabbitmq.host}")
    private String rabbitmqHost;

    @Value("${spring.rabbitmq.username}")
    private String rabbitmqUsername;

    @Value("${spring.rabbitmq.password}")
    private String rabbitmqPassword;

    @Value("${spring.rabbitmq.port}")
    private String rabbitmqPort;



    @Bean
    public ConnectionFactory connectionFactory() {
        CachingConnectionFactory connectionFactory = new CachingConnectionFactory(rabbitmqHost);
        connectionFactory.setUsername(rabbitmqUsername);
        connectionFactory.setPassword(rabbitmqPassword);
        connectionFactory.setPort(Integer.parseInt(rabbitmqPort));
        return connectionFactory;
    }



    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setConcurrentConsumers(10); // Adjusted to 5
        factory.setMaxConcurrentConsumers(20); // Adjusted to 10
        factory.setReceiveTimeout(120000L);
        factory.setStartConsumerMinInterval(120000L); // Increased timeout to 2 minutes
        factory.setMessageConverter(new Jackson2JsonMessageConverter());
        factory.setTaskExecutor(rabbitListenerTaskExecutor());
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        return factory;
    }



    @Bean
    public ThreadPoolTaskExecutor rabbitListenerTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(100);
        executor.setMaxPoolSize(200);
        executor.setQueueCapacity(50); // Reduce queue capacity
        executor.setKeepAliveSeconds(3500);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setThreadNamePrefix("RabbitMQ-");
        executor.initialize();
        return executor;
    }



    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }



    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }


    //To do: Implement Dead Letter
    /*
    * @Bean
    public Queue queues(UtilsService utilsService) {
    String smGateId = utilsService.getSysParameter("SMART_GATE_ID").getJspValue();
    if (StringUtils.isEmpty(smGateId)) throw new RuntimeException("SMART_GATE_ID not found");

    String queueName = "OUT_ETIMS_QUEUE_" + smGateId;
    return QueueBuilder.durable(queueName)
        .withArgument("x-dead-letter-exchange", "dlx")
        .withArgument("x-dead-letter-routing-key", queueName + ".dlq")
        .build();
}

    * */

    public static final String OTP_QUEUE = "otp_sms_queue";

    @Bean
    public Queue otpQueue() {
        return new Queue(OTP_QUEUE, true);
    }

}