package com.resumen.nomina.presentation.controller;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
public class HealthCheckController {

    @Autowired
    private MongoTemplate mongoTemplate;

    @GetMapping("/db-info")
    public Map<String, Object> getDatabaseInfo() {
        Map<String, Object> info = new HashMap<>();

        try {
            // Obtener nombre de la base de datos
            String dbName = mongoTemplate.getDb().getName();

            // Obtener nombres de las colecciones
            var collections = mongoTemplate.getCollectionNames();

            // Contar documentos en una colección (ejemplo)
            long count = mongoTemplate.getCollection("datosNomina").countDocuments();

            info.put("status", "CONNECTED");
            info.put("database", dbName);
            info.put("collections", collections);
            info.put("sampleCollectionCount", count);
            info.put("environment", "AWS DocumentDB - DEV");

        } catch (Exception e) {
            info.put("status", "ERROR");
            info.put("error", e.getMessage());
        }

        return info;
    }
}