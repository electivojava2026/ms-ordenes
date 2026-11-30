package com.eventpass.ms_ordenes;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.eventpass.ms_ordenes.client.EventoClient;
import com.eventpass.ms_ordenes.client.TicketClient;
import com.eventpass.ms_ordenes.dto.OrdenResponse;
import com.eventpass.ms_ordenes.dto.TicketResponse;
import com.eventpass.ms_ordenes.messaging.OrdenPublisher;
import com.eventpass.ms_ordenes.security.JwtService;

/** Solo POST / manda la orden a la cola; /comprar (sincrona) no debe publicar nada. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrdenPublicacionTest {

    private static final String BODY = "{\"eventoId\":1,\"tipoEntradaId\":1,\"cantidad\":2}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private OrdenPublisher ordenPublisher;

    @MockitoBean
    private TicketClient ticketClient;

    @MockitoBean
    private EventoClient eventoClient;

    private String bearerUser() {
        return "Bearer " + jwtService.generateToken("user@eventpass.com", "USER");
    }

    @Test
    void crearPublicaLaOrdenUnaSolaVez() throws Exception {
        mockMvc.perform(post("/api/v1/ordenes")
                .header("Authorization", bearerUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isCreated());

        verify(ordenPublisher, times(1)).publicar(any(OrdenResponse.class));
    }

    @Test
    void comprarNoPublicaEnLaCola() throws Exception {
        when(ticketClient.generar(anyLong(), anyLong(), any()))
                .thenReturn(new TicketResponse(1L, "TKT-TEST0001", 1L, 1L, "GENERADO", null));

        mockMvc.perform(post("/api/v1/ordenes/comprar")
                .header("Authorization", bearerUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isCreated());

        verify(ordenPublisher, never()).publicar(any());
    }
}
