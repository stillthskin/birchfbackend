package com.birch.site.utills.services;

import com.birch.site.otp.model.dtos.response.OtpDto;
import com.birch.site.utills.models.ApplicationProperties;
import com.birch.site.utills.models.WelcomeEmailTemplateDto;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.Nullable;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.MessageListenerContainer;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

@Service
@Slf4j
@RequiredArgsConstructor
@Data
public class EmailService {


    @Value("${spring.application.name}")
    private String brandName;

    private final JavaMailSender mailSender;
    private final ApplicationProperties applicationProperties;



    @Bean
    public MessageListenerContainer otpSmsMessageListenerContainer(
            RabbitAdmin rabbitAdmin,
            ObjectMapper objectMapper,
            ConnectionFactory connectionFactory) {

        String queueName = "otp_email_queue";

        rabbitAdmin.declareQueue(new Queue(queueName, true));

        SimpleMessageListenerContainer container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(queueName);
        container.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        container.setConcurrentConsumers(5);
        container.setMaxConcurrentConsumers(10);
        container.setPrefetchCount(10);
        container.setMessageListener(otpEmailChannelAwareListener(objectMapper));

        return container;
    }



    private ChannelAwareMessageListener otpEmailChannelAwareListener(ObjectMapper objectMapper) {
        return (message, channel) -> {
            long deliveryTag = message.getMessageProperties().getDeliveryTag();
            try {
                String body = new String(message.getBody(), StandardCharsets.UTF_8);

                OtpDto otpEvent = objectMapper.readValue(body, OtpDto.class);

                handleOtpEmail(otpEvent);
                log.info("OTP email has been sent from queue to: {}", otpEvent.getEmail());

                if (channel != null && channel.isOpen()) {
                    channel.basicAck(deliveryTag, false);
                }
            } catch (Exception e) {
                log.error("Failed to process OTP SMS message", e);
                // Optionally NACK the message or requeue
                channel.basicNack(deliveryTag, false, false); // false = don't requeue
            }
        };
    }



    @Bean
    public MessageListenerContainer resetPasswordOtpMessageListenerContainer(
            RabbitAdmin rabbitAdmin,
            ObjectMapper objectMapper,
            ConnectionFactory connectionFactory) {

        String queueName = "reset_otp_email_queue";

        rabbitAdmin.declareQueue(new Queue(queueName, true));

        SimpleMessageListenerContainer container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(queueName);
        container.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        container.setConcurrentConsumers(5);
        container.setMaxConcurrentConsumers(10);
        container.setPrefetchCount(10);
        container.setMessageListener(passwordResetOtpEmailChannelAwareListener(objectMapper));

        return container;
    }



    private ChannelAwareMessageListener passwordResetOtpEmailChannelAwareListener(ObjectMapper objectMapper) {
        return (message, channel) -> {
            long deliveryTag = message.getMessageProperties().getDeliveryTag();
            try {
                String body = new String(message.getBody(), StandardCharsets.UTF_8);

                OtpDto otpEvent = objectMapper.readValue(body, OtpDto.class);

                handleResetPasswordOtpEmail(otpEvent);
                log.info("psswd reset OTP email has been sent from queue to: {}", otpEvent.getEmail());

                if (channel != null && channel.isOpen()) {
                    channel.basicAck(deliveryTag, false);
                }
            } catch (Exception e) {
                log.error("Failed to process OTP SMS message", e);
                // Optionally NACK the message or requeue
                channel.basicNack(deliveryTag, false, false); // false = don't requeue
            }
        };
    }



    @Bean
    public MessageListenerContainer welcomeEmailMessageListenerContainer(
            RabbitAdmin rabbitAdmin,
            ObjectMapper objectMapper,
            ConnectionFactory connectionFactory) {

        String queueName = "welcome_new_user_email_queue";

        rabbitAdmin.declareQueue(new Queue(queueName, true));

        SimpleMessageListenerContainer container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(queueName);
        container.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        container.setConcurrentConsumers(5);
        container.setMaxConcurrentConsumers(10);
        container.setPrefetchCount(10);
        container.setMessageListener(welcomeEmailChannelAwareListener(objectMapper));

        return container;
    }



    private ChannelAwareMessageListener welcomeEmailChannelAwareListener(ObjectMapper objectMapper) {
        return (message, channel) -> {
            long deliveryTag = message.getMessageProperties().getDeliveryTag();
            try {
                String body = new String(message.getBody(), StandardCharsets.UTF_8);

                WelcomeEmailTemplateDto emailEvent = objectMapper.readValue(body, WelcomeEmailTemplateDto.class);

                sendWelcomeWithTempPassword(emailEvent.getEmail(), emailEvent.getFirstName(), emailEvent.getPassword());
                log.info("Welcome email has been sent from queue to: {}", emailEvent.getEmail());

                if (channel != null && channel.isOpen()) {
                    channel.basicAck(deliveryTag, false);
                }
            } catch (Exception e) {
                log.error("Failed to process email message", e);
                // Optionally NACK the message or requeue
                channel.basicNack(deliveryTag, false, false); // false = don't requeue
            }
        };
    }



    public void send(String to, String subject, String html) throws UnsupportedEncodingException, MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
        helper.setFrom(new InternetAddress(applicationProperties.getSenderEmail(), "BIRCH USER"));
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(html, true);
        mailSender.send(message);
    }



    public void sendWelcomeWithTempPassword(String to, @Nullable String firstName, String tempPassword) throws MessagingException, UnsupportedEncodingException {
        if (to == null || to.isBlank()) {
            log.warn("Recipient email address is null or blank. Skipping email.");
            return;
        }

        if (tempPassword == null || tempPassword.isBlank()) {
            log.warn("Temporary password is null or blank. Skipping email.");
            return;
        }

        String subject = "Welcome to " + brandName + " – Your first-time password";
        String displayName = (firstName == null || firstName.isBlank()) ? "there" : firstName.trim();

        String html = """
                <div style="font-family: Inter,Arial,sans-serif; max-width:640px; margin:auto; border:1px solid #e5e7eb; border-radius:12px; overflow:hidden">
                  <div style="background:#0f172a; color:#fff; padding:16px 20px; font-weight:600">%s</div>
                  <div style="padding:28px">
                    <h2 style="margin:0 0 8px; color:#0f172a; font-size:20px;">Hi %s, welcome aboard!</h2>
                    <p style="margin:0 0 14px; color:#334155;">An account has been created for you on <strong>%s</strong>.</p>
                    <p style="margin:0 0 6px; color:#334155;">Use this first-time password to sign in:</p>
                    <div style="text-align:center; margin:18px 0 22px">
                      <span style="display:inline-block; font-size:22px; font-weight:700; color:#0f172a; background:#f1f5f9; padding:12px 18px; border-radius:8px; letter-spacing:1px;">%s</span>
                    </div>
                    <p style="margin:0 0 14px; color:#334155;">You'll be asked to set a new password after your first login.</p>
                    <p style="margin:0; color:#64748b; font-size:12px;">If you weren’t expecting this email, you can safely ignore it.</p>
                  </div>
                  <div style="background:#f8fafc; color:#94a3b8; font-size:12px; padding:14px 20px; text-align:center;">
                    © %d %s
                  </div>
                </div>
                """.formatted(brandName, displayName, brandName, tempPassword,
                java.time.Year.now().getValue(), brandName);


        this.send(to, subject, html);
        log.info("Sent welcome email to {}", to);

    }



    public void handleOtpEmail(@NotNull OtpDto otpEvent) throws MessagingException, UnsupportedEncodingException {
        String subject = brandName + " – Your One-Time Password (OTP)";
        String displayName = (otpEvent.getFirstName() == null || otpEvent.getFirstName().isBlank()) ? "there" : otpEvent.getFirstName().trim();

        String html = (
                """
                        <div style="font-family: Inter,Arial,sans-serif; max-width:640px; margin:auto; border:1px solid #e5e7eb; border-radius:12px; overflow:hidden">
                          <div style="background:#0f172a; color:#fff; padding:16px 20px; font-weight:600">%s</div>
                          <div style="padding:28px">
                            <h2 style="margin:0 0 8px; color:#0f172a; font-size:20px;">Hi %s,</h2>
                            <p style="margin:0 0 14px; color:#334155;">Your One-Time Password (OTP) for <strong>%s</strong> is:</p>
                            <div style="text-align:center; margin:18px 0 22px">
                              <span style="display:inline-block; font-size:24px; font-weight:700; color:#0f172a; background:#f1f5f9; padding:12px 24px; border-radius:8px; letter-spacing:2px;">%s</span>
                            </div>
                            <p style="margin:0 0 14px; color:#334155;">This OTP is valid for a limited time and should not be shared with anyone.</p>
                            <p style="margin:0; color:#64748b; font-size:12px;">If you didn't request this OTP, you can ignore this email safely.</p>
                          </div>
                          <div style="background:#f8fafc; color:#94a3b8; font-size:12px; padding:14px 20px; text-align:center;">
                            © %d %s
                          </div>
                        </div>
                        """
        ).formatted(
                brandName,
                displayName,
                brandName,
                otpEvent.getOtp(),
                java.time.Year.now().getValue(),
                brandName
        );


        log.info("OTP sent To  {}", displayName);

        this.send(
                otpEvent.getEmail(),
                subject,
                html
        );
    }



    public void handleResetPasswordOtpEmail(@NotNull OtpDto otpEvent)
            throws MessagingException, UnsupportedEncodingException {

        String subject = brandName + " – Your One-Time Password (OTP)";
        String displayName = (otpEvent.getFirstName() == null || otpEvent.getFirstName().isBlank())
                ? "there"
                : otpEvent.getFirstName().trim();

        int expiryMinutes = 5; // Fixed expiry time

        String html = """
                <div style="font-family: Inter, Arial, sans-serif; max-width:640px; margin:auto; border:1px solid #e5e7eb; border-radius:12px; overflow:hidden;">
                  <div style="background:#0f172a; color:#fff; padding:16px 20px; font-weight:600;">
                    %s
                  </div>
                  <div style="padding:28px;">
                    <h2 style="margin:0 0 8px; color:#0f172a; font-size:20px;">Hi %s,</h2>
                    <p style="margin:0 0 14px; color:#334155;">
                      You requested to reset your password for <strong>%s</strong>.
                      Your One-Time Password (OTP) is:
                    </p>
                    <div style="text-align:center; margin:18px 0 22px;">
                      <span style="display:inline-block; font-size:24px; font-weight:700; color:#0f172a; background:#f1f5f9; padding:12px 24px; border-radius:8px; letter-spacing:2px;">
                        %s
                      </span>
                    </div>
                    <p style="margin:0 0 14px; color:#334155;">
                      This OTP will expire in <strong>%d minutes</strong>. Please use it promptly to complete your password reset.
                    </p>
                    <p style="margin:0; color:#64748b; font-size:12px;">
                      If you didn’t request this reset, please ignore this email.
                    </p>
                  </div>
                  <div style="background:#f8fafc; color:#94a3b8; font-size:12px; padding:14px 20px; text-align:center;">
                    © %d %s
                  </div>
                </div>
                """.formatted(
                brandName,
                displayName,
                brandName,
                otpEvent.getOtp(),
                expiryMinutes,
                java.time.Year.now().getValue(),
                brandName
        );

        log.info("OTP email sent to {}", otpEvent.getEmail());

        this.send(
                otpEvent.getEmail(),
                subject,
                html
        );
    }

}


