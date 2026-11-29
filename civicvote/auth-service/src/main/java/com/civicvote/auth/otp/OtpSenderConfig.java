package com.civicvote.auth.otp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Picks the OTP delivery channel at startup:
 *  - SMTP configured (MAIL_HOST set)  -> e-mail the code
 *  - otherwise                        -> development delivery: the code is only logged in masked form
 *                                        (and returned in the API response when OTP_DEV_MODE=true)
 */
@Configuration
public class OtpSenderConfig {

    private static final Logger log = LoggerFactory.getLogger(OtpSenderConfig.class);

    @Bean
    public OtpSender otpSender(ObjectProvider<JavaMailSender> mailSender,
                               org.springframework.core.env.Environment env) {
        JavaMailSender mail = mailSender.getIfAvailable();
        String host = env.getProperty("spring.mail.host", "");
        if (mail != null && !host.isBlank()) {
            String from = env.getProperty("spring.mail.username", "no-reply@civicvote.edu");
            log.info("OTP delivery: e-mail via {}", host);
            return (user, code, ttl) -> {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(from);
                msg.setTo(user.getEmail());
                msg.setSubject("Your CivicVote sign-in code");
                msg.setText("Hello " + user.getUsername() + ",\n\nYour one-time sign-in code is: " + code
                        + "\nIt expires in " + (ttl / 60) + " minutes. If you did not request it, ignore this e-mail.\n\n— CivicVote");
                mail.send(msg);
                return "email";
            };
        }
        log.warn("OTP delivery: no SMTP configured (MAIL_HOST) — using development delivery");
        return (user, code, ttl) -> {
            log.info("[OTP-DEV] one-time code generated for user #{} (code ends with ...{})", user.getId(), code.substring(4));
            return "dev";
        };
    }
}
