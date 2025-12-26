package com.resumen.nomina.infrastructure.configurations;


import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Logger;

/**
 * Configuración CRÍTICA para soportar LocalDateTime en MongoDB
 * Convierte automáticamente LocalDateTime ↔ Date
 */
@Configuration
public class MongoDBConverterConfiguration {

    private static final Logger logger = Logger.getLogger(MongoDBConverterConfiguration.class.getName());

    /**
     * Convierte LocalDateTime a Date (para guardar en MongoDB)
     */
    public static class LocalDateTimeToDateConverter implements Converter<LocalDateTime, Date> {
        @Override
        public Date convert(LocalDateTime source) {
            if (source == null) {
                return null;
            }
            Date result = Date.from(source.atZone(ZoneId.systemDefault()).toInstant());
            logger.info("✓ Convertiendo LocalDateTime -> Date: " + source + " -> " + result);
            return result;
        }
    }

    /**
     * Convierte Date a LocalDateTime (para leer de MongoDB)
     */
    public static class DateToLocalDateTimeConverter implements Converter<Date, LocalDateTime> {
        @Override
        public LocalDateTime convert(Date source) {
            if (source == null) {
                return null;
            }
            LocalDateTime result = source.toInstant()
                    .atZone(ZoneId.systemDefault())
                    .toLocalDateTime();
            logger.info("✓ Convirtiendo Date -> LocalDateTime: " + source + " -> " + result);
            return result;
        }
    }

    /**
     * BEAN CRÍTICO: Registra los convertidores en Spring Data MongoDB
     * Sin este bean, MongoDB no sabe cómo convertir LocalDateTime
     */
    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        logger.info("===== INICIALIZANDO CONVERTIDORES MONGODB =====");

        List<Converter<?, ?>> converters = new ArrayList<>();
        converters.add(new LocalDateTimeToDateConverter());
        converters.add(new DateToLocalDateTimeConverter());

        logger.info("✓ Registrados 2 convertidores: LocalDateTime<->Date");

        MongoCustomConversions conversions = new MongoCustomConversions(converters);
        logger.info("✓ MongoCustomConversions creado exitosamente");
        logger.info("===== CONVERTIDORES MONGODB LISTOS =====");

        return conversions;
    }
}