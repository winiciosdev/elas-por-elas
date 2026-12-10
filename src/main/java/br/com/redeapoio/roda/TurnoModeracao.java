package br.com.redeapoio.roda;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "turno_moderacao")
public class TurnoModeracao {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "dia_semana", nullable = false, length = 30)
    private String diaSemana;

    @Column(nullable = false, length = 40)
    private String horario;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false)
    private int vagas = 2;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "turno_moderacao_inscricao", joinColumns = @JoinColumn(name = "turno_id"))
    @Column(name = "usuaria_email", nullable = false, length = 255)
    private Set<String> moderadoras = new HashSet<>();

    protected TurnoModeracao() {}

    public UUID getId() { return id; }
    public String getDiaSemana() { return diaSemana; }
    public String getHorario() { return horario; }
    public int getOrdem() { return ordem; }
    public int getVagas() { return vagas; }
    public Set<String> getModeradoras() { return moderadoras; }

    public boolean alternarParticipacao(String email) {
        String normalizado = email.trim().toLowerCase();
        if (moderadoras.contains(normalizado)) {
            moderadoras.remove(normalizado);
            return false;
        }
        if (moderadoras.size() >= vagas) {
            throw new IllegalArgumentException("Este turno já está completo.");
        }
        moderadoras.add(normalizado);
        return true;
    }
}
