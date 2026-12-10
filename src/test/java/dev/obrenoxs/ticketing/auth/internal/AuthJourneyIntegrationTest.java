package dev.obrenoxs.ticketing.auth.internal;

import com.jayway.jsonpath.JsonPath;
import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.auth.internal.service.EmailVerificationNotifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AuthJourneyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    EmailVerificationNotifier notifier;

    private String postJson(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getContentAsString();
    }

    private int postForStatus(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void shouldCompleteTheWholeLifecycleOfAnAccount() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String password = "password-123";

        // 1. cadastro: resposta generica, e o e-mail "sai" com o link
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ana","email":"%s","password":"%s","cpf":"%s"}
                                """.formatted(email, password, TestCpfs.random())))
                .andExpect(status().isAccepted());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(eq(email), any(), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + 6);

        // 2. confirmacao do e-mail
        mvc.perform(get("/auth/verify-email").param("token", token))
                .andExpect(status().isOk());

        // 3. login: devolve os dois tokens
        String login = postJson("/auth/login", """
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
        String access = JsonPath.read(login, "$.accessToken");
        String refresh = JsonPath.read(login, "$.refreshToken");

        // 4. o access token abre uma rota protegida
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("BUYER"));

        // 5. renovacao: o par novo funciona
        String renewed = postJson("/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(refresh));
        String newAccess = JsonPath.read(renewed, "$.accessToken");
        String newRefresh = JsonPath.read(renewed, "$.refreshToken");
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());

        // 6. reutilizar o refresh ANTIGO e tratado como roubo: 401 e a familia inteira cai
        assertThat(postForStatus("/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(refresh)))
                .isEqualTo(401);
        assertThat(postForStatus("/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(newRefresh)))
                .isEqualTo(401);

        // 7. novo login, logout, e o refresh deixa de valer
        String again = postJson("/auth/login", """
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
        String lastRefresh = JsonPath.read(again, "$.refreshToken");
        assertThat(postForStatus("/auth/logout", "{\"refreshToken\":\"%s\"}".formatted(lastRefresh)))
                .isEqualTo(204);
        assertThat(postForStatus("/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(lastRefresh)))
                .isEqualTo(401);
    }
}