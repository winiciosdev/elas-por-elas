package br.com.redeapoio.roda;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TurnoModeracaoRepository extends JpaRepository<TurnoModeracao, UUID> {
    List<TurnoModeracao> findAllByOrderByOrdemAsc();
}
