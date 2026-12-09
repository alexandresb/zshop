package com.zshop.paymentprocessing.web;

import com.zshop.paymentprocessing.application.PaymentProcessingFacade;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

//utilise la configuration d'entrée @SpringBootApplication
@WebMvcTest(PaymentProcessingController.class)//chargement du contrôleur
public class PaymentProcessingControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentProcessingFacade paymentProcessingFacade;

    @ParameterizedTest
    //valeurs passés en argument à chaque invocation de la méthode de test
    @ValueSource(strings = {
            "{}",
            "{\"status\":\"DECLINED\"}",
            "{\"status\":\"DECLINED\",\"reason\":\"\"}",
            "{\"status\":\"DECLINED\",\"reason\":\"   \"}"
    })
    void invalidWebhookReturnsBadRequest(String jsonBody) throws Exception {
        mockMvc.perform(post("/payments/{paymentId}/webhook", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isBadRequest());//on attend une réponse 400
        //la façade ne doit pas être appelée
        verifyNoInteractions(paymentProcessingFacade);
    }

    @Test
    void authorizedWebhookWithoutReasonIsAccepted() throws Exception {
        mockMvc.perform(post("/payments/{paymentId}/webhook", 1L)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                                {
                                  "status": "AUTHORIZED"
                                }
                         """))
                .andExpect(status().isNoContent());
        //on vérifie que le contrôleur appelle (le mock de) la façade.
        verify(paymentProcessingFacade).authorizePayment(1L);

    }



    }
