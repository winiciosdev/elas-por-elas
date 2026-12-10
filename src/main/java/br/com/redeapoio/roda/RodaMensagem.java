package br.com.redeapoio.roda;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "roda_mensagem")
public class RodaMensagem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "roda_slug", nullable = false, length = 40)
    private String rodaSlug;

    @Column(name = "autora_apelido", nullable = false, length = 60)
    private String autoraApelido;

    @Column(nullable = false)
    private boolean moderacao;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String texto;

    @Column(nullable = false)
    private int apoios;

    @Column(name = "sinal_risco", length = 30)
    private String sinalRisco;

    @Column(name = "risco_acompanhado", nullable = false)
    private boolean riscoAcompanhado;

    @Column(nullable = false)
    private boolean removida;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm = Instant.now();

    protected RodaMensagem() {}

    public RodaMensagem(String rodaSlug, String autoraApelido, boolean moderacao, String texto, String sinalRisco) {
        this.rodaSlug = rodaSlug;
        this.autoraApelido = autoraApelido;
        this.moderacao = moderacao;
        this.texto = texto;
        this.sinalRisco = sinalRisco;
    }

    public UUID getId() { return id; }
    public String getRodaSlug() { return rodaSlug; }
    public String getAutoraApelido() { return autoraApelido; }
    public boolean isModeracao() { return moderacao; }
    public String getTexto() { return texto; }
    public int getApoios() { return apoios; }
    public String getSinalRisco() { return sinalRisco; }
    public boolean isRiscoAcompanhado() { return riscoAcompanhado; }
    public boolean isRemovida() { return removida; }
    public Instant getCriadoEm() { return criadoEm; }

    public void incrementarApoio() { this.apoios += 1; }
    public void marcarRemovida() { this.removida = true; }
    public void marcarRiscoAcompanhado() { this.riscoAcompanhado = true; }
}
