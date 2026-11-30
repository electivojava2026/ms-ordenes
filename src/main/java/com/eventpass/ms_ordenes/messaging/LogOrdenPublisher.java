package com.eventpass.ms_ordenes.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.eventpass.ms_ordenes.dto.OrdenResponse;

/** Implementacion temporal: no envia nada a ninguna cola, solo deja registro en el log. */
@Component
@ConditionalOnProperty(name = "app.sqs.enabled", havingValue = "false", matchIfMissing = true)
public class LogOrdenPublisher implements OrdenPublisher {

    private static final Logger log = LoggerFactory.getLogger(LogOrdenPublisher.class);

    @Override
    public void publicar(OrdenResponse orden) {
        log.info("Orden {} pendiente de emision (evento={}, tipo={}, cantidad={})",
                orden.id(), orden.eventoId(), orden.tipoEntradaId(), orden.cantidad());
    }
}
