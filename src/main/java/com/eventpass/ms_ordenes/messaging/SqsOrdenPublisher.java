package com.eventpass.ms_ordenes.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.eventpass.ms_ordenes.dto.OrdenResponse;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

/**
 * Productor de la cola de emision: envia la orden a Amazon SQS y la Lambda la consume.
 * Las credenciales salen del rol de la EC2 (no se guardan en el codigo ni en variables).
 */
@Component
@ConditionalOnProperty(name = "app.sqs.enabled", havingValue = "true")
public class SqsOrdenPublisher implements OrdenPublisher {

    private static final Logger log = LoggerFactory.getLogger(SqsOrdenPublisher.class);

    private final SqsClient sqs;
    private final String queueUrl;

    public SqsOrdenPublisher(@Value("${sqs.queue.url}") String queueUrl,
            @Value("${aws.region:us-east-1}") String region) {
        this.queueUrl = queueUrl;
        this.sqs = SqsClient.builder().region(Region.of(region)).build();
    }

    @Override
    public void publicar(OrdenResponse orden) {
        // Solo son numeros, asi que el JSON no necesita escapado
        String mensaje = """
                {"ordenId":%d,"eventoId":%d,"tipoEntradaId":%d,"cantidad":%d}"""
                .formatted(orden.id(), orden.eventoId(), orden.tipoEntradaId(), orden.cantidad());

        String messageId = sqs.sendMessage(r -> r.queueUrl(queueUrl).messageBody(mensaje)).messageId();
        log.info("Orden {} enviada a SQS (messageId={})", orden.id(), messageId);
    }
}
