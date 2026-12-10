package br.com.redeapoio.roda;

import br.com.redeapoio.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class RodaConversaService {
    private record RodaMeta(String slug, String nome, String descricao, String corHex) {}

    private static final List<RodaMeta> RODAS = List.of(
        new RodaMeta("acolhimento", "Acolhimento", "Para chegar, se apresentar e desabafar.", "#7B4FC4"),
        new RodaMeta("recomecos", "Recomeços", "Vida nova, rotina nova, conquistas do dia a dia.", "#246B4C"),
        new RodaMeta("maternidade", "Mães", "Cuidar dos filhos enquanto cuida de si.", "#C2185B"),
        new RodaMeta("autoestima", "Autoestima", "Se reconhecer, se cuidar, se gostar.", "#B9553F")
    );

    private static final Map<String, RodaMeta> RODAS_POR_SLUG = Map.of(
        "acolhimento", RODAS.get(0),
        "recomecos", RODAS.get(1),
        "maternidade", RODAS.get(2),
        "autoestima", RODAS.get(3)
    );

    private static final List<Pattern> DADOS_PESSOAIS = List.of(
        Pattern.compile("\\(?\\b\\d{2}\\)?\\s?9?\\d{4}[-\\s]?\\d{4}\\b"),
        Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"),
        Pattern.compile("\\b(rua|r\\.|av\\.?|avenida|travessa|tv\\.|estrada|rodovia)\\s+\\S+", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}\\b")
    );

    private static final Pattern NUMEROS_LONGOS = Pattern.compile("\\d{4,}");
    private static final Pattern NOME_MODERACAO = Pattern.compile("modera", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERIGO_AGORA = Pattern.compile(
        "(estou em perigo|ele est[aá] aqui|vai me bater|me amea[cç]ou agora|socorro)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern RISCO_VIDA = Pattern.compile(
        "(me matar|suic[ií]d|tirar (a )?minha vida|n[aã]o quero mais viver|acabar com tudo|me machucar)",
        Pattern.CASE_INSENSITIVE
    );

    private final RodaMensagemRepository mensagens;
    private final RodaDenunciaRepository denuncias;
    private final TurnoModeracaoRepository turnos;

    public RodaConversaService(
        RodaMensagemRepository mensagens,
        RodaDenunciaRepository denuncias,
        TurnoModeracaoRepository turnos
    ) {
        this.mensagens = mensagens;
        this.denuncias = denuncias;
        this.turnos = turnos;
    }

    @Transactional(readOnly = true)
    public List<RodaConversaDtos.RodaResponse> listarRodas() {
        return RODAS.stream()
            .map(meta -> new RodaConversaDtos.RodaResponse(
                meta.slug(),
                meta.nome(),
                meta.descricao(),
                meta.corHex(),
                mensagens.findByRodaSlugAndRemovidaFalseOrderByCriadoEmAsc(meta.slug())
                    .stream().map(this::toMensagemDto).toList()
            ))
            .toList();
    }

    @Transactional
    public RodaConversaDtos.NovaMensagemResponse publicarMensagem(String slug, RodaConversaDtos.NovaMensagemRequest request) {
        validarSlug(slug);
        String apelido = request.apelido().trim();
        String texto = request.texto().trim();

        if (contemDadosPessoais(apelido) || NUMEROS_LONGOS.matcher(apelido).find() || NOME_MODERACAO.matcher(apelido).find()) {
            throw new IllegalArgumentException("Apelido inválido por segurança.");
        }
        if (contemDadosPessoais(texto)) {
            throw new IllegalArgumentException("Por segurança, não envie telefone, e-mail, CPF ou endereço na roda.");
        }

        String sinalRisco = detectarRisco(texto);
        RodaMensagem salva = mensagens.save(new RodaMensagem(slug, apelido, false, texto, sinalRisco));

        RodaMensagem respostaAuto = null;
        if ("PERIGO_AGORA".equals(sinalRisco)) {
            respostaAuto = mensagens.save(new RodaMensagem(
                slug,
                "Moderação",
                true,
                "Estamos aqui com você. Se estiver em perigo agora, ligue 190. Sua segurança vem primeiro.",
                null
            ));
        } else if ("RISCO_VIDA".equals(sinalRisco)) {
            respostaAuto = mensagens.save(new RodaMensagem(
                slug,
                "Moderação",
                true,
                "Obrigada por confiar na roda. O que você sente importa. Por favor, ligue 188 (CVV) agora: é gratuito e funciona 24h. Estamos aqui.",
                null
            ));
        }

        return new RodaConversaDtos.NovaMensagemResponse(
            toMensagemDto(salva),
            respostaAuto != null ? toMensagemDto(respostaAuto) : null,
            sinalRisco
        );
    }

    @Transactional
    public RodaConversaDtos.MensagemResponse apoiarMensagem(UUID mensagemId) {
        RodaMensagem msg = mensagens.findById(mensagemId)
            .filter(m -> !m.isRemovida())
            .orElseThrow(() -> new ResourceNotFoundException("Mensagem não encontrada."));
        msg.incrementarApoio();
        return toMensagemDto(mensagens.save(msg));
    }

    @Transactional
    public RodaConversaDtos.DenunciaResponse denunciarMensagem(UUID mensagemId, RodaConversaDtos.DenunciaRequest request) {
        RodaMensagem msg = mensagens.findById(mensagemId)
            .filter(m -> !m.isRemovida())
            .orElseThrow(() -> new ResourceNotFoundException("Mensagem não encontrada."));
        RodaDenuncia salva = denuncias.save(new RodaDenuncia(msg, request.motivo().trim()));
        return toDenunciaDto(salva);
    }

    @Transactional(readOnly = true)
    public RodaConversaDtos.ModeracaoPainelResponse painelModeracao(String emailModeradora) {
        String emailNorm = emailModeradora.trim().toLowerCase();
        var alertas = mensagens.findBySinalRiscoIsNotNullAndRiscoAcompanhadoFalseAndRemovidaFalseOrderByCriadoEmDesc()
            .stream()
            .map(m -> new RodaConversaDtos.AlertaRiscoResponse(
                m.getId(),
                m.getRodaSlug(),
                nomeRoda(m.getRodaSlug()),
                m.getSinalRisco(),
                "PERIGO_AGORA".equals(m.getSinalRisco())
                    ? "Uma mensagem com sinal de perigo imediato recebeu a orientação do 190. Acompanhe a conversa."
                    : "Uma mensagem com sinal de risco à vida recebeu a resposta automática com o 188 (CVV). Acompanhe a conversa com acolhimento.",
                m.getCriadoEm()
            ))
            .toList();

        var listaDenuncias = denuncias.findAllByOrderByCriadoEmDesc()
            .stream()
            .map(this::toDenunciaDto)
            .toList();

        var listaTurnos = turnos.findAllByOrderByOrdemAsc()
            .stream()
            .map(t -> toTurnoDto(t, emailNorm))
            .toList();

        return new RodaConversaDtos.ModeracaoPainelResponse(alertas, listaDenuncias, listaTurnos);
    }

    @Transactional
    public RodaConversaDtos.DenunciaResponse decidirDenuncia(UUID denunciaId, RodaConversaDtos.DecisaoRequest request, String emailModeradora) {
        RodaDenuncia denuncia = denuncias.findById(denunciaId)
            .orElseThrow(() -> new ResourceNotFoundException("Denúncia não encontrada."));
        denuncia.registrarDecisao(request.decisao(), emailModeradora);
        if ("REMOVER".equals(request.decisao()) || "BLOQUEAR".equals(request.decisao())) {
            denuncia.getMensagem().marcarRemovida();
            mensagens.save(denuncia.getMensagem());
        }
        return toDenunciaDto(denuncias.save(denuncia));
    }

    @Transactional
    public void marcarRiscoAcompanhado(UUID mensagemId) {
        RodaMensagem msg = mensagens.findById(mensagemId)
            .orElseThrow(() -> new ResourceNotFoundException("Mensagem não encontrada."));
        msg.marcarRiscoAcompanhado();
        mensagens.save(msg);
    }

    @Transactional
    public void removerMensagemModeracao(UUID mensagemId) {
        RodaMensagem msg = mensagens.findById(mensagemId)
            .orElseThrow(() -> new ResourceNotFoundException("Mensagem não encontrada."));
        msg.marcarRemovida();
        mensagens.save(msg);
    }

    @Transactional
    public RodaConversaDtos.MensagemResponse responderComoModeracao(String slug, RodaConversaDtos.RespostaModeracaoRequest request) {
        validarSlug(slug);
        RodaMensagem msg = mensagens.save(new RodaMensagem(slug, "Moderação", true, request.texto().trim(), null));
        return toMensagemDto(msg);
    }

    @Transactional
    public RodaConversaDtos.TurnoResponse alternarTurno(UUID turnoId, String emailModeradora) {
        TurnoModeracao turno = turnos.findById(turnoId)
            .orElseThrow(() -> new ResourceNotFoundException("Turno de moderação não encontrado."));
        turno.alternarParticipacao(emailModeradora);
        return toTurnoDto(turnos.save(turno), emailModeradora.trim().toLowerCase());
    }

    private void validarSlug(String slug) {
        if (!RODAS_POR_SLUG.containsKey(slug)) {
            throw new ResourceNotFoundException("Roda de conversa não encontrada.");
        }
    }

    private String nomeRoda(String slug) {
        RodaMeta meta = RODAS_POR_SLUG.get(slug);
        return meta != null ? meta.nome() : slug;
    }

    private boolean contemDadosPessoais(String texto) {
        return DADOS_PESSOAIS.stream().anyMatch(p -> p.matcher(texto).find());
    }

    private String detectarRisco(String texto) {
        if (PERIGO_AGORA.matcher(texto).find()) return "PERIGO_AGORA";
        if (RISCO_VIDA.matcher(texto).find()) return "RISCO_VIDA";
        return null;
    }

    private RodaConversaDtos.MensagemResponse toMensagemDto(RodaMensagem m) {
        return new RodaConversaDtos.MensagemResponse(
            m.getId(),
            m.getRodaSlug(),
            m.getAutoraApelido(),
            m.isModeracao(),
            m.getTexto(),
            m.getApoios(),
            m.getSinalRisco(),
            m.isRiscoAcompanhado(),
            m.getCriadoEm()
        );
    }

    private RodaConversaDtos.DenunciaResponse toDenunciaDto(RodaDenuncia d) {
        return new RodaConversaDtos.DenunciaResponse(
            d.getId(),
            d.getMensagem().getId(),
            d.getMensagem().getRodaSlug(),
            nomeRoda(d.getMensagem().getRodaSlug()),
            d.getMensagem().getAutoraApelido(),
            d.getMotivo(),
            d.getMensagem().getTexto(),
            d.getDecisao(),
            d.getCriadoEm()
        );
    }

    private RodaConversaDtos.TurnoResponse toTurnoDto(TurnoModeracao t, String emailNorm) {
        return new RodaConversaDtos.TurnoResponse(
            t.getId(),
            t.getDiaSemana(),
            t.getHorario(),
            t.getVagas(),
            t.getModeradoras().size(),
            t.getModeradoras().contains(emailNorm)
        );
    }
}
