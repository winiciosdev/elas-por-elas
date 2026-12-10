package br.com.redeapoio.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class PasswordResetMailService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String baseUrl;
    private final String mailFrom;
    private final long expirationMinutes;
    private final String mailHost;

    public PasswordResetMailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        @Value("${app.password-reset.base-url:http://127.0.0.1:5500}") String baseUrl,
        @Value("${app.password-reset.mail-from:nao-responder@elasporelas.org.br}") String mailFrom,
        @Value("${app.password-reset.expiration-minutes:30}") long expirationMinutes,
        @Value("${spring.mail.host:}") String mailHost
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.mailFrom = mailFrom;
        this.expirationMinutes = expirationMinutes;
        this.mailHost = mailHost;
    }

    public String buildResetLink(String rawToken) {
        String encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        return baseUrl + "/html/redefinir-senha.html?token=" + encoded;
    }

    public void sendResetEmail(String recipientEmail, String recipientName, String rawToken) {
        String resetLink = buildResetLink(rawToken);
        JavaMailSender sender = mailSenderProvider.getIfAvailable();

        if (sender == null || mailHost == null || mailHost.isBlank()) {
            log.warn(
                "SMTP não configurado (MAIL_HOST vazio); e-mail de redefinição não foi enviado para {}.",
                recipientEmail
            );
            return;
        }

        String saudacao = (recipientName != null && !recipientName.isBlank())
            ? "Olá, " + recipientName.trim().split("\\s+")[0] + ","
            : "Olá,";

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(recipientEmail);
        message.setSubject("Redefinição de senha — Elas por Elas");
        message.setText(
            saudacao + "\n\n"
            + "Recebemos um pedido para redefinir a senha da sua conta no Elas por Elas.\n\n"
            + "Acesse o link abaixo (válido por " + expirationMinutes + " minutos e de uso único):\n"
            + resetLink + "\n\n"
            + "Se estiver usando o aplicativo mobile, você também pode informar o código abaixo na tela de redefinição:\n"
            + rawToken + "\n\n"
            + "Se você não fez esta solicitação, ignore este e-mail com segurança.\n\n"
            + "Equipe Elas por Elas"
        );
        sender.send(message);
    }
}
