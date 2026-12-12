package io.github.brolka.paymentapp.auth;

import io.github.brolka.paymentapp.TestcontainersConfiguration;
import io.github.brolka.paymentapp.user.RegisterRequestDto;
import io.github.brolka.paymentapp.user.RegisterResponseDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.jwt.secret=tIvTQ+TKmNxDEKOvMbxv9eNLkkbnMjXxfffbPTZuRUI=")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class AuthFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void registerLoginAndGetCurrentUserReturnsUserData() throws Exception {
        String email = "firstLastName@example.com";
        String password = "secret_password";

        // register
        RegisterRequestDto registerRequest = new RegisterRequestDto("firstName", "lastName", email, "+48123456789", password, null);

        MvcResult registerResult = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        RegisterResponseDto registered = jsonMapper.readValue(registerResult.getResponse().getContentAsString(), RegisterResponseDto.class);

        assertThat(registered.account().currency()).isEqualTo("PLN");

        // login
        LoginRequestDto loginRequest = new LoginRequestDto(email, password);

        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();

        LoginResponseDto loginResponse = jsonMapper.readValue(loginResult.getResponse().getContentAsString(), LoginResponseDto.class);

        // get current user with the real token
        mockMvc.perform(get("/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginResponse.accessToken()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(registered.user().id()))
                .andExpect(jsonPath("$.firstName").value("firstName"))
                .andExpect(jsonPath("$.lastName").value("lastName"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phoneNumber").value("+48123456789"))
                .andExpect(jsonPath("$.length()").value(6));
    }
}
