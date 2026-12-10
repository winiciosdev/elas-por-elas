package br.com.redeapoio.auth;

import br.com.redeapoio.usuaria.Usuaria;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "token_recuperacao_senha")
public class TokenRecuperacaoSenha {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuaria_id", nullable = false)
    private Usuaria usuaria;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "usado_em")
    private Instant usadoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm = Instant.now();

    protected TokenRecuperacaoSenha() {}

    public TokenRecuperacaoSenha(Usuaria usuaria, String tokenHash, Instant expiraEm) {
        this.usuaria = usuaria;
        this.tokenHash = tokenHash;
        this.expiraEm = expiraEm;
    }

    public UUID getId() { return id; }
    public Usuaria getUsuaria() { return usuaria; }
    public String getTokenHash() { return tokenHash; }
    public Instant getExpiraEm() { return expiraEm; }
    public Instant getUsadoEm() { return usadoEm; }
    public Instant getCriadoEm() { return criadoEm; }

    public boolean isValido(Instant agora) {
        return usadoEm == null && expiraEm.isAfter(agora);
    }

    public void marcarComoUsado(Instant agora) {
        this.usadoEm = agora;
    }
}
