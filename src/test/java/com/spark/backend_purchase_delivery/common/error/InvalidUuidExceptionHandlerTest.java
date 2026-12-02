package com.spark.backend_purchase_delivery.common.error;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InvalidUuidExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void invalidTradeIdReturnsErrorResponse() throws Exception {
        mockMvc.perform(get("/api/v1/orders/not-a-uuid")
                        .header("X-Member-UUID", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value(4002))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다"));
    }

    @Test
    void invalidMemberHeaderReturnsErrorResponse() throws Exception {
        mockMvc.perform(get("/api/v1/orders")
                        .header("X-Member-UUID", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value(4002))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다"));
    }
}
