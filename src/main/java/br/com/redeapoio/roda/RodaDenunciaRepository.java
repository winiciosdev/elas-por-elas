package br.com.redeapoio.roda;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RodaDenunciaRepository extends JpaRepository<RodaDenuncia, UUID> {
    List<RodaDenuncia> findAllByOrderByCriadoEmDesc();
}
