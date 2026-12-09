package com.zshop.checkout.web;

import com.zshop.checkout.application.CheckoutFacade;
import com.zshop.checkout.application.StartCheckoutDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CheckoutController.class)
public class CheckoutControllerTests {

    private static final UUID CHECKOUT_ID =
            UUID.fromString("6e66f6fd-5d7f-4428-81d3-fac29ab1fa0a");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CheckoutFacade checkoutFacade;

    @Test
    void validRequestReturns202AndOnlyCheckoutId() throws Exception {
        //mock de l'appel de CheckoutFacade
        when(checkoutFacade.startCheckout(any(StartCheckoutDTO.class)))
                .thenReturn(CHECKOUT_ID);

        //test de la réponse d'une requête démarrant un checkout
        // la réponse doit indiquer un statut 202 et son corps doit contenir le checkout Id
        mockMvc.perform(post("/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("\"cust-001\"", "2", "2", "44.00")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.checkoutId").value(CHECKOUT_ID.toString()))
                .andExpect(jsonPath("$", aMapWithSize(1)));//on test que le json de réponse ne contient qu'une seule propriété

        //on vérifie juste qu'il y a eu invocation du mock de la facade
        verify(checkoutFacade).startCheckout(
                new StartCheckoutDTO("cust-001", 2L, 2, new BigDecimal("44.00")));

    }

    //test d'une réponse 400 retournée sans démarrage de la saga si la requête ne contient pas le corps attendu
    //pour exécuter plusieurs fois la méthode de test avec des jeux de données différents
    //le nom du test affiché correspond au premier argument du jeu de données
    @ParameterizedTest(name = "{0}")
    //méthode utilisée pour fournir le jeu de données passé en param
    @MethodSource("invalidRequests")
    void invalidRequestReturns400WithoutStartingSaga(String description, String json)
            throws Exception {

        mockMvc.perform(post("/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());

        //on vérifie que la façade n'a pas été appelée et donc la saga non démarrée
        verifyNoInteractions(checkoutFacade);
    }

    private static Stream<Arguments> invalidRequests() {
        return Stream.of(
                //nom du test, json généré pour la mauvaise requête
                Arguments.of("customerId null", request("null", "2", "2", "44.00")),
                Arguments.of("customerId vide", request("\"\"", "2", "2", "44.00")),
                Arguments.of("customerId blanc", request("\"   \"", "2", "2", "44.00")),
                Arguments.of("customerId > 255 caractères",
                        request("\"" + "x".repeat(256) + "\"", "2", "2", "44.00")),
                Arguments.of("itemId null", request("\"cust-001\"", "null", "2", "44.00")),
                Arguments.of("itemId non positif", request("\"cust-001\"", "0", "2", "44.00")),
                Arguments.of("quantity null", request("\"cust-001\"", "2", "null", "44.00")),
                Arguments.of("quantity est 0", request("\"cust-001\"", "2", "0", "44.00")),
                Arguments.of("quantity négatif", request("\"cust-001\"", "2", "-1", "44.00")),
                Arguments.of("totalAmount null", request("\"cust-001\"", "2", "2", "null")),
                Arguments.of("totalAmount  est 0", request("\"cust-001\"", "2", "2", "0")),
                Arguments.of("totalAmount négatif", request("\"cust-001\"", "2", "2", "-10.00")),
                Arguments.of("totalAmount > 2 décimales",
                        request("\"cust-001\"", "2", "2", "44.001")),
                Arguments.of("totalAmount > 17 chiffres entiers",
                        request("\"cust-001\"", "2", "2", "100000000000000000.00")),
                Arguments.of("JSON mal formé", "{not-json"),
                Arguments.of("corps absent", "")
        );
    }

    private static String request(String customerId, String itemId,
                                  String quantity, String totalAmount) {
        return """
                {
                  "customerId": %s,
                  "itemId": %s,
                  "quantity": %s,
                  "totalAmount": %s
                }
                """.formatted(customerId, itemId, quantity, totalAmount);
    }
}
