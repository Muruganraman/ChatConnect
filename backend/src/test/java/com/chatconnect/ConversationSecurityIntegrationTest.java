package com.chatconnect;

import com.chatconnect.dto.auth.RegisterRequest;
import com.chatconnect.dto.conversation.CreateConversationRequest;
import com.chatconnect.dto.message.SendMessageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConversationSecurityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private record RegisteredUser(long id, String token) {
    }

    private RegisteredUser register(String username, String email, String mobile) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, email, mobile, "SecurePass!123")
                        )))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return new RegisteredUser(
                root.path("data").path("user").path("id").asLong(),
                root.path("data").path("accessToken").asText()
        );
    }

    @Test
    void enforcesPrivateOneToOneAccessAndBlockingAndDeletion() throws Exception {
        RegisteredUser userA = register("user_a", "a@test.com", "+15552000001");
        RegisteredUser userB = register("user_b", "b@test.com", "+15552000002");
        RegisteredUser userC = register("user_c", "c@test.com", "+15552000003");

        // Search finds User B
        mockMvc.perform(get("/api/users/search")
                        .param("query", "user_b")
                        .header("Authorization", "Bearer " + userA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].username").value("user_b"));

        // A starts conversation with B
        MvcResult convAResult = mockMvc.perform(post("/api/conversations")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateConversationRequest(userB.id()))))
                .andExpect(status().isOk())
                .andReturn();
        long convIdA = objectMapper.readTree(convAResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // B initiating with A returns the SAME conversation (no duplicate)
        MvcResult convBResult = mockMvc.perform(post("/api/conversations")
                        .header("Authorization", "Bearer " + userB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateConversationRequest(userA.id()))))
                .andExpect(status().isOk())
                .andReturn();
        long convIdB = objectMapper.readTree(convBResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertEquals(convIdA, convIdB);

        // A sends a private message
        MvcResult sendResult = mockMvc.perform(post("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("Private hello B", "c-1"))))
                .andExpect(status().isCreated())
                .andReturn();
        long messageId = objectMapper.readTree(sendResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // B can read it
        mockMvc.perform(get("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].content").value("Private hello B"));

        // C (unauthorized third user) is DENIED everywhere
        mockMvc.perform(get("/api/conversations/" + convIdA)
                        .header("Authorization", "Bearer " + userC.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userC.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userC.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("Intruder!", null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/messages/" + messageId)
                        .header("Authorization", "Bearer " + userC.token()))
                .andExpect(status().isForbidden());

        // B cannot delete A's message
        mockMvc.perform(delete("/api/messages/" + messageId)
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isForbidden());

        // B blocks A -> sending fails with 403
        mockMvc.perform(post("/api/users/" + userA.id() + "/block")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("Should fail", null))))
                .andExpect(status().isForbidden());

        // B unblocks A -> sending works again
        mockMvc.perform(delete("/api/users/" + userA.id() + "/block")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/conversations/" + convIdA + "/messages")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("After unblock", null))))
                .andExpect(status().isCreated());

        // A deletes own message
        mockMvc.perform(delete("/api/messages/" + messageId)
                        .header("Authorization", "Bearer " + userA.token()))
                .andExpect(status().isOk());
    }
}
