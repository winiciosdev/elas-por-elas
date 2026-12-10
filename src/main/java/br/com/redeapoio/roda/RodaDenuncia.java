package br.com.redeapoio.roda;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "roda_denuncia")
public class RodaDenuncia {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "mensagem_id", nullable = false)
    private RodaMensagem mensagem;

    @Column(nullable = false, length = 120)
    private String motivo;

    @Column(length = 30)
    private String decisao;

    @Column(name = "decidido_por", length = 255)
    private String decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm = Instant.now();

    protected RodaDenuncia() {}

    public RodaDenuncia(RodaMensagem mensagem, String motivo) {
        this.mensagem = mensagem;
        this.motivo = motivo;
    }

    public UUID getId() { return id; }
    public RodaMensagem getMensagem() { return mensagem; }
    public String getMotivo() { return motivo; }
    public String getDecisao() { return decisao; }
    public String getDecididoPor() { return decididoPor; }
    public Instant getDecididoEm() { return decididoEm; }
    public Instant getCriadoEm() { return criadoEm; }

    public void registrarDecisao(String decisao, String moderadoraEmail) {
        this.decisao = decisao;
        this.decididoPor = moderadoraEmail;
        this.decididoEm = Instant.now();
    }
}
