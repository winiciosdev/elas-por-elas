package br.com.redeapoio.roda;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RodaMensagemRepository extends JpaRepository<RodaMensagem, UUID> {
    List<RodaMensagem> findByRodaSlugAndRemovidaFalseOrderByCriadoEmAsc(String rodaSlug);
    List<RodaMensagem> findBySinalRiscoIsNotNullAndRiscoAcompanhadoFalseAndRemovidaFalseOrderByCriadoEmDesc();
}
