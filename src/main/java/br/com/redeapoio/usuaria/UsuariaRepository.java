package br.com.redeapoio.usuaria;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.UUID;

public interface UsuariaRepository extends JpaRepository<Usuaria, UUID> {
    Optional<Usuaria> findByEmailIgnoreCase(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuaria u where u.id = :id")
    Optional<Usuaria> bloquearPorId(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuaria u where lower(u.email) = lower(:email)")
    Optional<Usuaria> bloquearPorEmail(String email);

    boolean existsByEmailIgnoreCase(String email);
}
