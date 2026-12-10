package br.com.redeapoio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RodaConversaIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;

    @Test
    void fluxoCompletoRodaConversaApoioDenunciaRiscoEModeracao() throws Exception {
        // 1. Lista as 4 rodas
        mvc.perform(get("/api/v1/rodas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(4));

        // 2. Bloqueia PII no servidor
        mvc.perform(post("/api/v1/rodas/acolhimento/mensagens")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "apelido", "Brisa",
                    "texto", "Me liga no (81) 98888-7777"
                ))))
            .andExpect(status().isBadRequest());

        // 3. Publica mensagem anônima, reage com apoio e denuncia
        MvcResult msgRes = mvc.perform(post("/api/v1/rodas/acolhimento/mensagens")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "apelido", "Brisa",
                    "texto", "Hoje consegui pedir orientação e me senti acolhida."
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.mensagem.autora").value("Brisa"))
            .andReturn();
        String msgId = objectMapper.readTree(msgRes.getResponse().getContentAsString())
            .get("mensagem").get("id").asText();

        mvc.perform(post("/api/v1/rodas/mensagens/" + msgId + "/apoiar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.apoios").value(1));

        MvcResult denRes = mvc.perform(post("/api/v1/rodas/mensagens/" + msgId + "/denunciar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("motivo", "Pedido de contato pessoal"))))
            .andExpect(status().isCreated())
            .andReturn();
        String denunciaId = objectMapper.readTree(denRes.getResponse().getContentAsString()).get("id").asText();

        // 4. Mensagem com sinal de risco gera resposta automática e alerta
        MvcResult riscoRes = mvc.perform(post("/api/v1/rodas/acolhimento/mensagens")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "apelido", "Lótus",
                    "texto", "Socorro, estou em perigo agora"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.sinalRisco").value("PERIGO_AGORA"))
            .andExpect(jsonPath("$.respostaAutomatica.moderacao").value(true))
            .andReturn();
        String riscoMsgId = objectMapper.readTree(riscoRes.getResponse().getContentAsString())
            .get("mensagem").get("id").asText();

        // 5. Voluntária modera: consulta painel, decide denúncia, acompanha risco, responde e alterna turno
        String volEmail = "mod-" + UUID.randomUUID() + "@teste.elas.org";
        MvcResult volRes = mvc.perform(post("/api/v1/auth/cadastro-voluntaria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "nome", "Dra. Paula Moderadora",
                    "email", volEmail,
                    "senha", "SenhaMod123",
                    "telefone", "(81) 99999-2222",
                    "area", "PSICOLOGIA",
                    "registroProfissional", "CRP 02/99887",
                    "cidadeUf", "Recife, PE"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        String volToken = objectMapper.readTree(volRes.getResponse().getContentAsString())
            .get("auth").get("token").asText();

        MvcResult painelRes = mvc.perform(get("/api/v1/rodas/moderacao")
                .header("Authorization", "Bearer " + volToken))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode painelJson = objectMapper.readTree(painelRes.getResponse().getContentAsString());
        assertThat(painelJson.get("turnos").size()).isGreaterThanOrEqualTo(5);
        String turnoId = painelJson.get("turnos").get(0).get("id").asText();

        mvc.perform(post("/api/v1/rodas/moderacao/denuncias/" + denunciaId + "/decisao")
                .header("Authorization", "Bearer " + volToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decisao", "REMOVER"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decisao").value("REMOVER"));

        mvc.perform(post("/api/v1/rodas/moderacao/alertas/" + riscoMsgId + "/acompanhado")
                .header("Authorization", "Bearer " + volToken))
            .andExpect(status().isNoContent());

        mvc.perform(delete("/api/v1/rodas/moderacao/mensagens/" + riscoMsgId)
                .header("Authorization", "Bearer " + volToken))
            .andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/rodas/acolhimento/moderacao/responder")
                .header("Authorization", "Bearer " + volToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("texto", "A moderação está presente na roda."))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.moderacao").value(true));

        mvc.perform(post("/api/v1/rodas/moderacao/turnos/" + turnoId + "/alternar")
                .header("Authorization", "Bearer " + volToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.minha").value(true));
    }
}
