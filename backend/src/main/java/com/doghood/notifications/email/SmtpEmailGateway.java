package com.doghood.notifications.email;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * SMTP transport backed by Spring Mail. Configure spring.mail.* for the chosen
 * provider; local development uses Mailpit on localhost:1025.
 */
@Component
public class SmtpEmailGateway implements EmailGateway {

    private final JavaMailSender mailSender;
    private final String from;
    private final String fromName;

    public SmtpEmailGateway(
            JavaMailSender mailSender,
            @Value("${doghood.mail.from:no-reply@doghood.example}") String from,
            @Value("${doghood.mail.from-name:Doghood}") String fromName
    ) {
        this.mailSender = mailSender;
        this.from = from;
        this.fromName = fromName;
    }

    @Override
    public void send(String to, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, false);
            mailSender.send(message);
        } catch (Exception exception) {
            // Do not include recipient, subject or body in the error message.
            throw new IllegalStateException("Email delivery failed", exception);
        }
    }
}
