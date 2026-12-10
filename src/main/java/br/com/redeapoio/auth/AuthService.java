package br.com.redeapoio.auth;

import br.com.redeapoio.profissional.ProfissionalDtos;
import br.com.redeapoio.profissional.ProfissionalService;
import br.com.redeapoio.security.JwtService;
import br.com.redeapoio.usuaria.Usuaria;
import br.com.redeapoio.usuaria.UsuariaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class AuthService {
    private static final String MENSAGEM_RECUPERACAO_GENERICA =
        "Se existir uma conta com este e-mail, enviaremos as instruções de recuperação.";
    private static final Pattern LETRA = Pattern.compile("[a-zA-Z]");
    private static final Pattern DIGITO = Pattern.compile("\\d");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UsuariaRepository repository;
    private final TokenRecuperacaoSenhaRepository resetTokens;
    private final PasswordResetRateLimiter rateLimiter;
    private final PasswordResetMailService mailService;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final ProfissionalService profissionais;
    private final long expirationMinutes;
    private final long resetExpirationMinutes;

    public AuthService(
        UsuariaRepository repository,
        TokenRecuperacaoSenhaRepository resetTokens,
        PasswordResetRateLimiter rateLimiter,
        PasswordResetMailService mailService,
        PasswordEncoder encoder,
        AuthenticationManager authenticationManager,
        JwtService jwtService,
        ProfissionalService profissionais,
        @Value("${app.jwt.expiration-minutes:60}") long expirationMinutes,
        @Value("${app.password-reset.expiration-minutes:30}") long resetExpirationMinutes
    ) {
        this.repository = repository;
        this.resetTokens = resetTokens;
        this.rateLimiter = rateLimiter;
        this.mailService = mailService;
        this.encoder = encoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.profissionais = profissionais;
        this.expirationMinutes = expirationMinutes;
        this.resetExpirationMinutes = Math.max(1, resetExpirationMinutes);
    }

    @Transactional
    public AuthDtos.AuthResponse cadastrar(AuthDtos.CadastroRequest request) {
        String email = request.email().trim().toLowerCase();
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Já existe uma conta com este e-mail.");
        }
        Usuaria nova = new Usuaria(email, encoder.encode(request.senha()), request.cidadeUf());
        nova.setNome(request.nome().trim());
        Usuaria usuaria = repository.save(nova);
        return response(usuaria);
    }

    @Transactional
    public AuthDtos.CadastroVoluntariaResponse cadastrarVoluntaria(AuthDtos.CadastroVoluntariaRequest request) {
        String email = request.email().trim().toLowerCase();
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Já existe uma conta com este e-mail.");
        }
        Usuaria nova = new Usuaria(email, encoder.encode(request.senha()), request.cidadeUf());
        nova.setNome(request.nome().trim());
        nova.tornarVoluntaria();
        Usuaria usuaria = repository.save(nova);
        var perfil = profissionais.criarParaUsuaria(usuaria, new ProfissionalDtos.Request(null,
            request.registroProfissional().trim(), null, request.cidadeUf(), null, request.telefone(), request.area(),
            null, null, null, null, null, null));
        return new AuthDtos.CadastroVoluntariaResponse(response(usuaria), perfil);
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.senha()));
        Usuaria usuaria = repository.findByEmailIgnoreCase(email)
            .orElseThrow(() -> new IllegalArgumentException("Credenciais inválidas."));
        return response(usuaria);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UsuariaResponse me(String emailAutenticado) {
        var usuaria = repository.findByEmailIgnoreCase(emailAutenticado)
            .orElseThrow(() -> new IllegalArgumentException("Usuária não encontrada."));
        return usuariaResponse(usuaria);
    }

    @Transactional
    public AuthDtos.UsuariaResponse atualizarMe(AuthDtos.AtualizarUsuariaRequest request, String emailAutenticado) {
        var usuaria = repository.findByEmailIgnoreCase(emailAutenticado)
            .orElseThrow(() -> new IllegalArgumentException("Usuária não encontrada."));
        usuaria.setCidadeUf(request.cidadeUf());
        repository.save(usuaria);
        return usuariaResponse(usuaria);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse refresh(String emailAutenticado) {
        var usuaria = repository.findByEmailIgnoreCase(emailAutenticado)
            .orElseThrow(() -> new IllegalArgumentException("Usuária não encontrada."));
        return response(usuaria);
    }

    @Transactional
    public AuthDtos.MensagemResponse alterarSenha(AuthDtos.AlterarSenhaRequest request, String emailAutenticado) {
        validarForcaSenha(request.novaSenha());
        var usuaria = repository.findByEmailIgnoreCase(emailAutenticado)
            .orElseThrow(() -> new IllegalArgumentException("Usuária não encontrada."));
        if (!encoder.matches(request.senhaAtual(), usuaria.getSenhaHash())) {
            throw new IllegalArgumentException("Senha atual incorreta.");
        }
        usuaria.setSenhaHash(encoder.encode(request.novaSenha()));
        repository.save(usuaria);
        return new AuthDtos.MensagemResponse("Senha atualizada com sucesso.");
    }

    @Transactional
    public AuthDtos.MensagemResponse solicitarRecuperacaoSenha(AuthDtos.RecuperarSenhaRequest request, String clientIp) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        rateLimiter.checkAndRecord(clientIp, email);

        repository.bloquearPorEmail(email).ifPresent(usuaria -> {
            Instant agora = Instant.now();
            var ativos = resetTokens.findByUsuariaIdAndUsadoEmIsNull(usuaria.getId());
            if (!ativos.isEmpty()) {
                ativos.forEach(t -> t.marcarComoUsado(agora));
                resetTokens.saveAll(ativos);
            }

            String rawToken = gerarTokenSeguro();
            String hash = sha256Hex(rawToken);
            Instant expiraEm = agora.plus(resetExpirationMinutes, ChronoUnit.MINUTES);
            resetTokens.save(new TokenRecuperacaoSenha(usuaria, hash, expiraEm));

            mailService.sendResetEmail(usuaria.getEmail(), usuaria.getNome(), rawToken);
        });

        return new AuthDtos.MensagemResponse(MENSAGEM_RECUPERACAO_GENERICA);
    }

    @Transactional
    public AuthDtos.MensagemResponse redefinirSenha(AuthDtos.RedefinirSenhaRequest request) {
        validarForcaSenha(request.novaSenha());
        String hash = sha256Hex(request.token().trim());
        Usuaria usuaria = resetTokens.buscarUsuariaIdPorHash(hash)
            .flatMap(repository::bloquearPorId)
            .orElseThrow(AuthService::tokenInvalido);

        Instant agora = Instant.now();
        TokenRecuperacaoSenha token = resetTokens.findByTokenHash(hash)
            .filter(t -> t.isValido(agora))
            .orElseThrow(AuthService::tokenInvalido);

        usuaria.setSenhaHash(encoder.encode(request.novaSenha()));
        repository.save(usuaria);

        token.marcarComoUsado(agora);
        resetTokens.save(token);

        return new AuthDtos.MensagemResponse("Senha redefinida com sucesso.");
    }

    private static IllegalArgumentException tokenInvalido() {
        return new IllegalArgumentException("Link de redefinição inválido, expirado ou já utilizado.");
    }

    private void validarForcaSenha(String senha) {
        if (senha == null || senha.length() < 8 || !LETRA.matcher(senha).find() || !DIGITO.matcher(senha).find()) {
            throw new IllegalArgumentException("A nova senha precisa ter pelo menos 8 caracteres, com letras e números.");
        }
    }

    private String gerarTokenSeguro() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível.", e);
        }
    }

    private AuthDtos.AuthResponse response(Usuaria usuaria) {
        var principal = org.springframework.security.core.userdetails.User
            .withUsername(usuaria.getEmail()).password(usuaria.getSenhaHash()).roles(usuaria.getRole()).build();
        return new AuthDtos.AuthResponse(jwtService.generateToken(principal), "Bearer", expirationMinutes,
            usuariaResponse(usuaria));
    }

    private AuthDtos.UsuariaResponse usuariaResponse(Usuaria usuaria) {
        return new AuthDtos.UsuariaResponse(usuaria.getId(), usuaria.getNome(), usuaria.getEmail(),
            usuaria.getCidadeUf(), usuaria.getRole(), usuaria.getCriadoEm());
    }
}
