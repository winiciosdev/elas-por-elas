package br.com.redeapoio.roda;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RodaConversaDtos {
    private RodaConversaDtos() {}

    public record MensagemResponse(
        UUID id,
        String rodaSlug,
        String autora,
        boolean moderacao,
        String texto,
        int apoios,
        String sinalRisco,
        boolean riscoAcompanhado,
        Instant criadoEm
    ) {}

    public record RodaResponse(
        String slug,
        String nome,
        String descricao,
        String corHex,
        List<MensagemResponse> mensagens
    ) {}

    public record NovaMensagemRequest(
        @NotBlank @Size(min = 2, max = 60) String apelido,
        @NotBlank @Size(max = 1000) String texto
    ) {}

    public record NovaMensagemResponse(
        MensagemResponse mensagem,
        MensagemResponse respostaAutomatica,
        String sinalRisco
    ) {}

    public record DenunciaRequest(
        @NotBlank @Size(max = 120) String motivo
    ) {}

    public record DenunciaResponse(
        UUID id,
        UUID mensagemId,
        String rodaSlug,
        String rodaNome,
        String apelido,
        String motivo,
        String texto,
        String decisao,
        Instant criadoEm
    ) {}

    public record DecisaoRequest(
        @NotBlank @Pattern(regexp = "REMOVER|BLOQUEAR|MANTER") String decisao
    ) {}

    public record AlertaRiscoResponse(
        UUID mensagemId,
        String rodaSlug,
        String rodaNome,
        String sinalRisco,
        String texto,
        Instant criadoEm
    ) {}

    public record TurnoResponse(
        UUID id,
        String diaSemana,
        String horario,
        int vagas,
        int ocupadas,
        boolean minha
    ) {}

    public record RespostaModeracaoRequest(
        @NotBlank @Size(max = 1000) String texto
    ) {}

    public record ModeracaoPainelResponse(
        List<AlertaRiscoResponse> alertasRisco,
        List<DenunciaResponse> denuncias,
        List<TurnoResponse> turnos
    ) {}
}
