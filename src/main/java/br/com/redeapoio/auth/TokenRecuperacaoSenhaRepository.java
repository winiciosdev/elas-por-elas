package br.com.redeapoio.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TokenRecuperacaoSenhaRepository extends JpaRepository<TokenRecuperacaoSenha, UUID> {
    Optional<TokenRecuperacaoSenha> findByTokenHash(String tokenHash);
    @Query("select t.usuaria.id from TokenRecuperacaoSenha t where t.tokenHash = :tokenHash")
    Optional<UUID> buscarUsuariaIdPorHash(String tokenHash);

    List<TokenRecuperacaoSenha> findByUsuariaIdAndUsadoEmIsNull(UUID usuariaId);
}
