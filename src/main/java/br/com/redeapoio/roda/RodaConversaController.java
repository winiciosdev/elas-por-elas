package br.com.redeapoio.roda;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rodas")
@Tag(name = "Roda de Conversa", description = "Salas temáticas anônimas, proteção anti-PII, moderação e escala de turnos.")
public class RodaConversaController {
    private final RodaConversaService service;

    public RodaConversaController(RodaConversaService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar rodas e mensagens recentes", description = "Retorna as 4 rodas temáticas e suas mensagens ativas.")
    public List<RodaConversaDtos.RodaResponse> listarRodas() {
        return service.listarRodas();
    }

    @PostMapping("/{slug}/mensagens")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Publicar mensagem anônima", description = "Publica mensagem na roda com validação anti-PII e detecção de sinais de risco.")
    public RodaConversaDtos.NovaMensagemResponse publicar(
        @PathVariable String slug,
        @Valid @RequestBody RodaConversaDtos.NovaMensagemRequest request
    ) {
        return service.publicarMensagem(slug, request);
    }

    @PostMapping("/mensagens/{id}/apoiar")
    @Operation(summary = "Reagir com apoio a uma mensagem", description = "Incrementa o contador de apoios da mensagem.")
    public RodaConversaDtos.MensagemResponse apoiar(@PathVariable UUID id) {
        return service.apoiarMensagem(id);
    }

    @PostMapping("/mensagens/{id}/denunciar")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Denunciar mensagem à moderação", description = "Envia a mensagem para a fila de revisão das voluntárias moderadoras.")
    public RodaConversaDtos.DenunciaResponse denunciar(
        @PathVariable UUID id,
        @Valid @RequestBody RodaConversaDtos.DenunciaRequest request
    ) {
        return service.denunciarMensagem(id, request);
    }

    @GetMapping("/moderacao")
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Consultar painel de moderação", description = "Lista alertas de risco ativos, fila de denúncias e turnos semanais.")
    public RodaConversaDtos.ModeracaoPainelResponse painelModeracao(Authentication auth) {
        return service.painelModeracao(auth.getName());
    }

    @PostMapping("/moderacao/denuncias/{id}/decisao")
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Registrar decisão de moderação", description = "Remove, bloqueia ou mantém uma mensagem denunciada.")
    public RodaConversaDtos.DenunciaResponse decidir(
        @PathVariable UUID id,
        @Valid @RequestBody RodaConversaDtos.DecisaoRequest request,
        Authentication auth
    ) {
        return service.decidirDenuncia(id, request, auth.getName());
    }

    @PostMapping("/moderacao/alertas/{mensagemId}/acompanhado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Marcar alerta de risco como acompanhado", description = "Sinaliza que a moderação já está acompanhando a situação na roda.")
    public void marcarAcompanhado(@PathVariable UUID mensagemId) {
        service.marcarRiscoAcompanhado(mensagemId);
    }

    @DeleteMapping("/moderacao/mensagens/{mensagemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Remover mensagem diretamente na roda", description = "Remove uma mensagem ativa diretamente durante a moderação ao vivo.")
    public void removerMensagem(@PathVariable UUID mensagemId) {
        service.removerMensagemModeracao(mensagemId);
    }

    @PostMapping("/{slug}/moderacao/responder")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Responder na roda como Moderação", description = "Publica mensagem oficial da Moderação Elas por Elas na sala selecionada.")
    public RodaConversaDtos.MensagemResponse responderModeracao(
        @PathVariable String slug,
        @Valid @RequestBody RodaConversaDtos.RespostaModeracaoRequest request
    ) {
        return service.responderComoModeracao(slug, request);
    }

    @PostMapping("/moderacao/turnos/{turnoId}/alternar")
    @PreAuthorize("hasAnyRole('VOLUNTARIA', 'ADMIN')")
    @Operation(summary = "Assumir ou sair de turno de moderação", description = "Alterna a inscrição da voluntária autenticada no turno selecionado.")
    public RodaConversaDtos.TurnoResponse alternarTurno(@PathVariable UUID turnoId, Authentication auth) {
        return service.alternarTurno(turnoId, auth.getName());
    }
}
