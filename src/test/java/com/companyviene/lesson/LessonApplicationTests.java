package com.companyviene.lesson;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:test")
@AutoConfigureMockMvc
@Transactional
class LessonApplicationTests {
    @Autowired MockMvc mvc;
    MockHttpSession session;

    @BeforeEach
    void login() throws Exception {
        session = new MockHttpSession();
        mvc.perform(post("/api/session").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/reset").session(session)).andExpect(status().isOk());
    }

    ResultActions add(String street, String postal) throws Exception {
        return mvc.perform(post("/api/addresses").session(session).contentType("application/json")
            .content("""
                {"street":"%s","city":"Liège","postalCode":"%s","country":"BE"}
                """.formatted(street, postal)));
    }

    @Test
    void validationAndLimit() throws Exception {
        add("Rue A", "12345").andExpect(status().isBadRequest()).andExpect(jsonPath("$.field").value("postalCode"));
        add("Rue A", "4000").andExpect(status().isOk()).andExpect(jsonPath("$[0].primary").value(true));
        add(" rue   a ", "4000").andExpect(status().isConflict());
        for (int i=1; i<5; i++) add("Rue " + i, "4000").andExpect(status().isOk());
        add("Rue B", "4000").andExpect(status().isConflict());
    }

    @Test
    void sessionAndFailure() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/profile").session(session).header("X-Demo","500"))
            .andExpect(status().isInternalServerError());
        mvc.perform(get("/api/profile").session(session)).andExpect(jsonPath("$.birthday").value("2001-06-15"));
        mvc.perform(get("/api/profile").session(session).header("X-Demo","401"))
            .andExpect(status().isUnauthorized());
        org.junit.jupiter.api.Assertions.assertTrue(session.isInvalid());
    }
}
