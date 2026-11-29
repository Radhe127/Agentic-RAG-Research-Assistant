package com.radhe.springweb.portfolio;

import com.radhe.springweb.config.SecurityConfig;
import com.radhe.springweb.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PortfolioChatController.class, properties = {
        "app.portfolio-chat.enabled=true", "app.portfolio-chat.allowed-origins=https://portfolio.example"
})
@Import({SecurityConfig.class, PortfolioKnowledge.class, PortfolioChatControllerTest.ChatConfiguration.class})
class PortfolioChatControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean ChatModel model;
    @MockitoBean JwtService jwtService;
    @MockitoBean UserDetailsService userDetailsService;

    @Test
    void answersAnAnonymousFollowUpUsingTheRelevantProjectNotes() throws Exception {
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Spring Security uses JWT."))))
        );

        mvc.perform(post("/api/portfolio/chat")
                        .header("Origin", "https://portfolio.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How is it secured?","previousQuestion":"How does Land Registry work?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://portfolio.example"))
                .andExpect(jsonPath("$.answer").value("Spring Security uses JWT."))
                .andExpect(jsonPath("$.projectIds[0]").value("land-registry"));

        verify(model).call(argThat((Prompt prompt) ->
                prompt.getSystemMessage().getText().contains("role-based access")
                && !prompt.getSystemMessage().getText().contains("scorecard")
                && prompt.getUserMessage().getText().contains("Previous visitor question: How does Land Registry work?")));
    }

    @Test
    void groundsProfileQuestionsInPublicFacts() throws Exception {
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("He studies computer science."))))
        );

        mvc.perform(post("/api/portfolio/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"Where does Radheshyam study?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectIds").isEmpty());

        verify(model).call(argThat((Prompt prompt) ->
                prompt.getSystemMessage().getText().contains("United Institute of Technology, Prayagraj")
                && prompt.getSystemMessage().getText().contains("Codveda Technologies")));
    }

    @Test
    void keepsExistingChatRoutesProtectedAndRejectsBlankQuestions() throws Exception {
        mvc.perform(get("/api/chat/sessions")).andExpect(status().isForbidden());
        mvc.perform(post("/api/chat/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/portfolio/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void permitsBrowserPreflightForTheConfiguredPortfolioOrigin() throws Exception {
        mvc.perform(options("/api/portfolio/chat")
                        .header("Origin", "https://portfolio.example")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://portfolio.example"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

        mvc.perform(options("/api/chat/send")
                        .header("Origin", "https://portfolio.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration
    static class ChatConfiguration {
        @Bean
        ChatClient.Builder chatClientBuilder(ChatModel model) {
            return ChatClient.builder(model);
        }
    }
}
