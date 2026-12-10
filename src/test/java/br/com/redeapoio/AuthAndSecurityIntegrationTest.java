package br.com.redeapoio;

import br.com.redeapoio.auth.AuthService;
import br.com.redeapoio.auth.PasswordResetRateLimiter;
import br.com.redeapoio.auth.TokenRecuperacaoSenha;
import br.com.redeapoio.auth.TokenRecuperacaoSenhaRepository;
import br.com.redeapoio.usuaria.Usuaria;
import br.com.redeapoio.usuaria.UsuariaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.mail.host=localhost",
    "app.password-reset.rate-limit-max=3",
    "app.password-reset.rate-limit-window-minutes=15",
    "app.password-reset.base-url=http://127.0.0.1:5500"
})
class AuthAndSecurityIntegrationTest {

    @TestConfiguration
    static class CapturingMailConfig {
        @Bean
        @Primary
        CapturingMailSender capturingMailSender() {
            return new CapturingMailSender();
        }
    }

    static class CapturingMailSender implements JavaMailSender {
        final List<SimpleMailMessage> sent = new CopyOnWriteArrayList<>();

        void clear() { sent.clear(); }

        @Override public void send(SimpleMailMessage simpleMessage) throws MailException { sent.add(simpleMessage); }
        @Override public void send(SimpleMailMessage... simpleMessages) throws MailException {
            for (SimpleMailMessage m : simpleMessages) sent.add(m);
        }
        @Override public MimeMessage createMimeMessage() { throw new UnsupportedOperationException(); }
        @Override public MimeMessage createMimeMessage(InputStream contentStream) { throw new UnsupportedOperationException(); }
        @Override public void send(MimeMessage mimeMessage) {}
        @Override public void send(MimeMessage... mimeMessages) {}
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired CapturingMailSender mailSender;
    @Autowired PasswordResetRateLimiter rateLimiter;
    @Autowired UsuariaRepository usuariaRepository;
    @Autowired TokenRecuperacaoSenhaRepository resetTokenRepository;

    @BeforeEach
    void setUp() {
        mailSender.clear();
        rateLimiter.clear();
    }

    @Test
    void recuperacaoDeSenhaGeraLinkUnicoEnviaEmailBloqueiaReusoEExpirado() throws Exception {
        String email = "reset-" + UUID.randomUUID() + "@teste.elas.org";
        cadastrarUsuaria("Maria Teste", email, "SenhaInicial1");

        // 1. E-mail desconhecido recebe exatamente a mesma mensagem pública sem enviar e-mail
        MvcResult unknownRes = mvc.perform(post("/api/v1/auth/recuperar-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .with(request -> { request.setRemoteAddr("10.0.0.1"); return request; })
                .content(objectMapper.writeValueAsString(Map.of("email", "nao-existe-" + UUID.randomUUID() + "@teste.elas.org"))))
            .andExpect(status().isOk())
            .andReturn();
        String unknownMsg = objectMapper.readTree(unknownRes.getResponse().getContentAsString()).get("mensagem").asText();
        assertThat(mailSender.sent).isEmpty();

        // 2. E-mail cadastrado recebe a mesma mensagem pública e dispara e-mail com link
        MvcResult knownRes = mvc.perform(post("/api/v1/auth/recuperar-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .with(request -> { request.setRemoteAddr("10.0.0.2"); return request; })
                .content(objectMapper.writeValueAsString(Map.of("email", email))))
            .andExpect(status().isOk())
            .andReturn();
        String knownMsg = objectMapper.readTree(knownRes.getResponse().getContentAsString()).get("mensagem").asText();
        assertThat(knownMsg).isEqualTo(unknownMsg);
        assertThat(mailSender.sent).hasSize(1);

        String body = mailSender.sent.get(0).getText();
        assertThat(body).contains("http://127.0.0.1:5500/html/redefinir-senha.html?token=");
        String rawToken = extrairTokenDoEmail(body);
        assertThat(rawToken).hasSizeGreaterThanOrEqualTo(32);

        // Verifica que o banco guarda somente o hash SHA-256, nunca o token em texto puro
        assertThat(resetTokenRepository.findByTokenHash(rawToken)).isEmpty();
        assertThat(resetTokenRepository.findByTokenHash(AuthService.sha256Hex(rawToken))).isPresent();

        // Duas solicitações simultâneas podem consumir o token apenas uma vez.
        String novaSenhaJson = objectMapper.writeValueAsString(
            Map.of("token", rawToken, "novaSenha", "NovaSenha2026"));
        var largada = new CyclicBarrier(2);
        Callable<Integer> redefinir = () -> {
            largada.await(5, TimeUnit.SECONDS);
            return mvc.perform(post("/api/v1/auth/redefinir-senha")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(novaSenhaJson))
                .andReturn().getResponse().getStatus();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(redefinir);
            var segunda = executor.submit(redefinir);
            assertThat(List.of(primeira.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 400);
        }

        // 4. Senha antiga falha e senha nova entra
        mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", "SenhaInicial1"))))
            .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", "NovaSenha2026"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty());

        // 5. Reutilização do mesmo token deve falhar (uso único)
        mvc.perform(post("/api/v1/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken, "novaSenha", "OutraSenha2026"))))
            .andExpect(status().isBadRequest());

        // 6. Token expirado deve falhar
        Usuaria usuaria = usuariaRepository.findByEmailIgnoreCase(email).orElseThrow();
        String expiredRaw = "token-expirado-" + UUID.randomUUID();
        resetTokenRepository.save(new TokenRecuperacaoSenha(
            usuaria,
            AuthService.sha256Hex(expiredRaw),
            Instant.now().minus(5, ChronoUnit.MINUTES)
        ));
        mvc.perform(post("/api/v1/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", expiredRaw, "novaSenha", "SenhaDepois99"))))
            .andExpect(status().isBadRequest());
    }

    @Test
    void recuperacaoDeSenhaAplicaRateLimit429() throws Exception {
        String email = "ratelimit-" + UUID.randomUUID() + "@teste.elas.org";
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/auth/recuperar-senha")
                    .contentType(MediaType.APPLICATION_JSON)
                    .with(request -> { request.setRemoteAddr("10.0.0.99"); return request; })
                    .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/auth/recuperar-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .with(request -> { request.setRemoteAddr("10.0.0.99"); return request; })
                .content(objectMapper.writeValueAsString(Map.of("email", email))))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void trocaDeSenhaAutenticadaERenovacaoDeSessaoFuncionam() throws Exception {
        String email = "troca-" + UUID.randomUUID() + "@teste.elas.org";
        String token = cadastrarUsuaria("Carla Silva", email, "SenhaAtual1");

        // Senha atual incorreta retorna 400
        mvc.perform(post("/api/v1/auth/alterar-senha")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("senhaAtual", "Errada123", "novaSenha", "NovaSenha2"))))
            .andExpect(status().isBadRequest());

        // Troca válida
        mvc.perform(post("/api/v1/auth/alterar-senha")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("senhaAtual", "SenhaAtual1", "novaSenha", "NovaSenha2"))))
            .andExpect(status().isOk());

        // Renovação de sessão gera token válido
        MvcResult refreshRes = mvc.perform(post("/api/v1/auth/refresh")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();
        String refreshedToken = objectMapper.readTree(refreshRes.getResponse().getContentAsString()).get("token").asText();

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + refreshedToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void permissoesDeAdminEModeracaoSaoAplicadasPorPerfil() throws Exception {
        String userToken = cadastrarUsuaria("Usuaria Comum", "user-" + UUID.randomUUID() + "@teste.elas.org", "SenhaForte1");

        String volEmail = "vol-" + UUID.randomUUID() + "@teste.elas.org";
        MvcResult volRes = mvc.perform(post("/api/v1/auth/cadastro-voluntaria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "nome", "Dra. Julia Teste",
                    "email", volEmail,
                    "senha", "SenhaForte1",
                    "telefone", "(81) 99999-1111",
                    "area", "PSICOLOGIA",
                    "registroProfissional", "CRP 02/12345",
                    "cidadeUf", "Recife, PE"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode volJson = objectMapper.readTree(volRes.getResponse().getContentAsString());
        String volToken = volJson.get("auth").get("token").asText();
        String profId = volJson.get("perfil").get("id").asText();

        String adminEmail = "admin-" + UUID.randomUUID() + "@teste.elas.org";
        cadastrarUsuaria("Admin Teste", adminEmail, "SenhaAdmin1");
        Usuaria adminEntity = usuariaRepository.findByEmailIgnoreCase(adminEmail).orElseThrow();
        var field = Usuaria.class.getDeclaredField("role");
        field.setAccessible(true);
        field.set(adminEntity, "ADMIN");
        usuariaRepository.save(adminEntity);
        String adminToken = login(adminEmail, "SenhaAdmin1");

        // Anônimo -> 401
        mvc.perform(get("/api/v1/profissionais/pendentes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/rodas/moderacao")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized());

        // USER -> 403 em admin e moderação
        mvc.perform(get("/api/v1/profissionais/pendentes").header("Authorization", "Bearer " + userToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/rodas/moderacao").header("Authorization", "Bearer " + userToken))
            .andExpect(status().isForbidden());

        // VOLUNTARIA -> 403 em admin, 200 em moderação
        mvc.perform(get("/api/v1/profissionais/pendentes").header("Authorization", "Bearer " + volToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/rodas/moderacao").header("Authorization", "Bearer " + volToken))
            .andExpect(status().isOk());

        // ADMIN -> lista pendentes e aprova voluntária
        mvc.perform(get("/api/v1/profissionais/pendentes").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.id=='" + profId + "')]").exists());

        mvc.perform(post("/api/v1/profissionais/" + profId + "/verificacao")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APROVADA"));
    }

    private String cadastrarUsuaria(String nome, String email, String senha) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/auth/cadastro")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "nome", nome,
                    "email", email,
                    "senha", senha,
                    "cidadeUf", "Recife, PE"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String login(String email, String senha) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", senha))))
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String extrairTokenDoEmail(String texto) {
        Matcher m = Pattern.compile("token=([^\\s]+)").matcher(texto);
        assertThat(m.find()).isTrue();
        return URLDecoder.decode(m.group(1), StandardCharsets.UTF_8);
    }
}
