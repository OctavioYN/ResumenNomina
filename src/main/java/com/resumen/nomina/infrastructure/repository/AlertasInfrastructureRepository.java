package com.resumen.nomina.infrastructure.repository;

import com.mongodb.client.AggregateIterable;
import com.mongodb.client.MongoCollection;
import com.resumen.nomina.domain.model.ConfiguracionAlertas;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.stream.Collectors;

@Repository
public class AlertasInfrastructureRepository {

    private static final Logger log = LoggerFactory.getLogger(AlertasInfrastructureRepository.class);
    private final MongoTemplate mongoTemplate;

    @Autowired
    public AlertasInfrastructureRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * SISTEMA 1: Z-Score con configuración dinámica (SIN $facet ni $stdDevPop)
     * Calcula estadísticas en Java
     */
    public List<Document> calcularAlertasZScore(String periodoActual, String sucursal,
                                                Integer negocio, ConfiguracionAlertas config) {
        log.info("Calculando alertas Z-Score con configuración: periodosMin={}, umbralCritico={}",
                config.getPeriodosMinimosHistoricos(), config.getUmbralCritico());

        MongoCollection<Document> collection = mongoTemplate.getDb()
                .getCollection("IndicadoresCalculados");

        try {
            // PASO 1: Obtener valores históricos agrupados por clave
            Map<String, List<Double>> valoresHistoricos = obtenerValoresHistoricos(
                    collection, periodoActual, sucursal, negocio, config);

            // PASO 2: Calcular estadísticas en Java (media, desviación)
            Map<String, EstadisticasCalculadas> estadisticasCalculadas = calcularEstadisticasEnJava(valoresHistoricos);

            // PASO 3: Obtener datos actuales
            List<Document> datosActuales = obtenerDatosActuales(
                    collection, periodoActual, sucursal, negocio, config);

            // PASO 4: Combinar y calcular Z-Score
            List<Document> resultado = combinarYCalcularZScore(
                    datosActuales, estadisticasCalculadas, config);

            log.info("Pipeline Z-Score ejecutado exitosamente. Resultados: {}", resultado.size());
            return resultado;

        } catch (Exception e) {
            log.error("Error ejecutando pipeline Z-Score: {}", e.getMessage(), e);
            throw new RuntimeException("Error en agregación MongoDB: " + e.getMessage(), e);
        }
    }

    /**
     * Obtener valores históricos sin usar $stdDevPop
     */
    private Map<String, List<Double>> obtenerValoresHistoricos(MongoCollection<Document> collection,
                                                               String periodoActual, String sucursal,
                                                               Integer negocio, ConfiguracionAlertas config) {
        List<Document> pipeline = Arrays.asList(
                new Document("$match", buildMatchFilter(periodoActual, sucursal, negocio, config, true)),
                new Document("$group", new Document("_id", new Document()
                        .append("puesto", "$fcDetalle5")
                        .append("indicador", "$fcDetalle6")
                        .append("conceptoDetalle", "$conceptoDetalle")
                        .append("sucursal", "$sucursal")
                        .append("negocio", "$negocio"))
                        .append("variaciones", new Document("$push", "$variacion"))
                        .append("cantidadPeriodos", new Document("$sum", 1)))
        );

        AggregateIterable<Document> result = collection.aggregate(pipeline);
        Map<String, List<Double>> valoresHistoricos = new HashMap<>();

        for (Document doc : result) {
            try {
                String clave = generarClaveEstadistica(doc);
                List<Object> variaciones = (List<Object>) doc.get("variaciones");
                List<Double> valores = variaciones.stream()
                        .map(this::toDouble)
                        .collect(Collectors.toList());

                valoresHistoricos.put(clave, valores);
            } catch (Exception e) {
                log.warn("Error procesando valores históricos: {}", e.getMessage());
            }
        }

        log.debug("Valores históricos obtenidos: {}", valoresHistoricos.size());
        return valoresHistoricos;
    }

    /**
     * Calcular media y desviación en Java
     */
    private Map<String, EstadisticasCalculadas> calcularEstadisticasEnJava(
            Map<String, List<Double>> valoresHistoricos) {

        Map<String, EstadisticasCalculadas> estadisticas = new HashMap<>();

        for (Map.Entry<String, List<Double>> entry : valoresHistoricos.entrySet()) {
            List<Double> valores = entry.getValue();

            if (valores == null || valores.isEmpty()) {
                continue;
            }

            // Calcular media
            double suma = 0.0;
            int contador = 0;
            for (Double valor : valores) {
                if (valor != null) {
                    suma += valor;
                    contador++;
                }
            }
            double media = contador > 0 ? suma / contador : 0.0;

            // Calcular desviación estándar (población)
            double varianza = 0.0;
            for (Double valor : valores) {
                if (valor != null) {
                    double diferencia = valor - media;
                    varianza += diferencia * diferencia;
                }
            }
            double desviacionEstandar = contador > 0 ? Math.sqrt(varianza / contador) : 0.0;

            EstadisticasCalculadas stats = new EstadisticasCalculadas(media, desviacionEstandar, contador);
            estadisticas.put(entry.getKey(), stats);
        }

        log.debug("Estadísticas calculadas en Java: {}", estadisticas.size());
        return estadisticas;
    }

    /**
     * Obtener datos actuales
     */
    private List<Document> obtenerDatosActuales(MongoCollection<Document> collection,
                                                String periodoActual, String sucursal,
                                                Integer negocio, ConfiguracionAlertas config) {
        List<Document> pipeline = Arrays.asList(
                new Document("$match", buildMatchFilter(periodoActual, sucursal, negocio, config, false)),
                new Document("$match", new Document("periodoActual", periodoActual))
        );

        AggregateIterable<Document> result = collection.aggregate(pipeline);
        List<Document> datos = new ArrayList<>();

        for (Document doc : result) {
            datos.add(doc);
        }

        log.debug("Datos actuales obtenidos: {}", datos.size());
        return datos;
    }

    /**
     * Combinar datos y calcular Z-Score
     */
    private List<Document> combinarYCalcularZScore(List<Document> datosActuales,
                                                   Map<String, EstadisticasCalculadas> estadisticasCalculadas,
                                                   ConfiguracionAlertas config) {
        List<Document> resultado = new ArrayList<>();

        for (Document actual : datosActuales) {
            try {
                String clave = generarClaveActual(actual);
                EstadisticasCalculadas estadistica = estadisticasCalculadas.get(clave);

                // Crear documento de resultado
                Document doc = new Document("_id", 0)
                        .append("puesto", trim(actual.getString("fcDetalle5")))
                        .append("indicador", trim(actual.getString("fcDetalle6")))
                        .append("conceptoDetalle", actual.get("conceptoDetalle"))
                        .append("sucursal", trim(actual.getString("sucursal")))
                        .append("negocio", actual.get("negocio"));

                Double variacionVsSA = toDouble(actual.get("variacion"));
                Double variacionMedia = 0.0;
                Double desviacionEstandar = 0.0;
                int cantidadPeriodos = 0;

                if (estadistica != null) {
                    variacionMedia = estadistica.getMedia();
                    desviacionEstandar = estadistica.getDesviacionEstandar();
                    cantidadPeriodos = estadistica.getCantidad();
                }

                // Calcular Z-Score
                Double zScore = 0.0;
                if (desviacionEstandar != null && desviacionEstandar > 0) {
                    zScore = (variacionVsSA - variacionMedia) / desviacionEstandar;
                }

                Double limiteInferior = variacionMedia - (config.getNivelConfianzaArima() * desviacionEstandar);
                Double limiteSuperior = variacionMedia + (config.getNivelConfianzaArima() * desviacionEstandar);
                Boolean fueraDeRango = variacionVsSA < limiteInferior || variacionVsSA > limiteSuperior;

                // Determinar severidad
                String severidad = "NORMAL";
                double zScoreAbs = Math.abs(zScore);
                if (zScoreAbs >= config.getUmbralCritico().doubleValue()) {
                    severidad = "CRITICA";
                } else if (zScoreAbs >= config.getUmbralAlto().doubleValue()) {
                    severidad = "ALTA";
                } else if (zScoreAbs >= config.getUmbralModerado().doubleValue()) {
                    severidad = "MODERADA";
                }

                // Agregar campos al documento
                doc.append("periodoActual", actual.get("periodoActual"))
                        .append("variacionVsSA", redondear(variacionVsSA, 2))
                        .append("variacionMedia", redondear(variacionMedia, 2))
                        .append("desviacionEstandar", redondear(desviacionEstandar, 2))
                        .append("limiteInferior", redondear(limiteInferior, 2))
                        .append("limiteSuperior", redondear(limiteSuperior, 2))
                        .append("zScore", redondear(zScore, 4))
                        .append("zScoreAbs", redondear(zScoreAbs, 4))
                        .append("fueraDeRango", fueraDeRango)
                        .append("cantidadPeriodosHistoricos", cantidadPeriodos)
                        .append("severidad", severidad);

                // Filtrar por períodos mínimos
                if (cantidadPeriodos >= config.getPeriodosMinimosHistoricos()) {
                    resultado.add(doc);
                }

            } catch (Exception e) {
                log.warn("Error procesando documento: {}", e.getMessage());
            }
        }

        // Ordenar resultado
        resultado.sort((a, b) -> {
            Double zScoreA = Math.abs(toDouble(a.get("zScoreAbs")));
            Double zScoreB = Math.abs(toDouble(b.get("zScoreAbs")));
            int cmp = zScoreB.compareTo(zScoreA);
            if (cmp == 0) {
                String puestoA = a.getString("puesto");
                String puestoB = b.getString("puesto");
                return puestoA.compareTo(puestoB);
            }
            return cmp;
        });

        return resultado;
    }

    /**
     * SISTEMA 2: ARIMA (adaptado para DocumentDB sin $stdDevPop)
     */
    public List<Document> calcularAlertasARIMA(String periodoActual, String sucursal,
                                               Integer negocio, ConfiguracionAlertas config) {
        log.info("Calculando alertas ARIMA con configuración: nivelConfianza={}, periodosRobusto={}",
                config.getNivelConfianzaArima(), config.getPeriodosModeloRobusto());

        MongoCollection<Document> collection = mongoTemplate.getDb()
                .getCollection("IndicadoresCalculados");

        List<Document> pipeline = Arrays.asList(
                new Document("$match", buildMatchFilter(periodoActual, sucursal, negocio, config, false)),

                new Document("$group", new Document("_id", new Document()
                        .append("puesto", "$fcDetalle5")
                        .append("indicador", "$fcDetalle6")
                        .append("conceptoDetalle", "$conceptoDetalle")
                        .append("sucursal", "$sucursal")
                        .append("negocio", "$negocio"))
                        .append("valores", new Document("$push", new Document()
                                .append("periodo", "$periodoActual")
                                .append("valor", new Document("$toDouble", "$valorActual"))))
                        .append("cantidadPeriodos", new Document("$sum", 1))
                ),

                new Document("$addFields", new Document("valoresOrdenados",
                        new Document("$sortArray", new Document()
                                .append("input", "$valores")
                                .append("sortBy", new Document("periodo", 1)))
                )),

                new Document("$addFields", new Document()
                        .append("valorActual", new Document("$last", "$valoresOrdenados"))
                        .append("tamanoArray", new Document("$size", "$valoresOrdenados"))
                ),

                new Document("$addFields", new Document("valoresHistoricos",
                        new Document("$slice", Arrays.asList(
                                "$valoresOrdenados",
                                0,
                                new Document("$subtract", Arrays.asList("$tamanoArray", 1))
                        ))
                )),

                new Document("$addFields", new Document()
                        .append("mediaHistorica", new Document("$avg", "$valoresHistoricos.valor"))
                        .append("desviacionHistorica", new Document("$stdDevPop", "$valoresHistoricos.valor"))
                ),

                new Document("$addFields", new Document()
                        .append("factorAjuste", new Document("$sqrt",
                                new Document("$add", Arrays.asList(
                                        1,
                                        new Document("$divide", Arrays.asList(1, "$cantidadPeriodos"))
                                ))
                        ))
                ),

                new Document("$addFields", new Document()
                        .append("rangoPrediccion", new Document("$multiply", Arrays.asList(
                                config.getNivelConfianzaArima(),
                                "$desviacionHistorica",
                                "$factorAjuste"
                        )))
                ),

                new Document("$project", new Document("_id", 0)
                        .append("puesto", new Document("$trim", new Document("input", "$_id.puesto")))
                        .append("indicador", new Document("$trim", new Document("input", "$_id.indicador")))
                        .append("conceptoDetalle", "$_id.conceptoDetalle")
                        .append("sucursal", new Document("$trim", new Document("input", "$_id.sucursal")))
                        .append("negocio", "$_id.negocio")
                        .append("periodoActual", "$valorActual.periodo")
                        .append("observacionReal", new Document("$toDouble", "$valorActual.valor"))
                        .append("limiteInferior", new Document("$toDouble",
                                new Document("$subtract", Arrays.asList("$mediaHistorica", "$rangoPrediccion"))))
                        .append("limiteSuperior", new Document("$toDouble",
                                new Document("$add", Arrays.asList("$mediaHistorica", "$rangoPrediccion"))))
                        .append("rangoPrediccion", new Document("$toDouble", "$rangoPrediccion"))
                        .append("fueraDeRango", new Document("$or", Arrays.asList(
                                new Document("$lt", Arrays.asList("$valorActual.valor",
                                        new Document("$subtract", Arrays.asList("$mediaHistorica", "$rangoPrediccion")))),
                                new Document("$gt", Arrays.asList("$valorActual.valor",
                                        new Document("$add", Arrays.asList("$mediaHistorica", "$rangoPrediccion"))))
                        )))
                        .append("cantidadPeriodosHistoricos", "$cantidadPeriodos")
                        .append("modeloRobusto", new Document("$gte", Arrays.asList(
                                "$cantidadPeriodos", config.getPeriodosModeloRobusto())))
                ),

                new Document("$addFields", new Document()
                        .append("variacionFueraDelRango", new Document("$toDouble",
                                new Document("$cond", Arrays.asList(
                                        "$fueraDeRango",
                                        new Document("$multiply", Arrays.asList(
                                                new Document("$cond", Arrays.asList(
                                                        new Document("$gt", Arrays.asList("$observacionReal", "$limiteSuperior")),
                                                        new Document("$divide", Arrays.asList(
                                                                new Document("$subtract", Arrays.asList("$observacionReal", "$limiteSuperior")),
                                                                "$limiteSuperior"
                                                        )),
                                                        new Document("$divide", Arrays.asList(
                                                                new Document("$subtract", Arrays.asList("$limiteInferior", "$observacionReal")),
                                                                "$limiteInferior"
                                                        ))
                                                )),
                                                100
                                        )),
                                        0
                                ))))
                        .append("direccionDesviacion", new Document("$cond", Arrays.asList(
                                "$fueraDeRango",
                                new Document("$cond", Arrays.asList(
                                        new Document("$gt", Arrays.asList("$observacionReal", "$limiteSuperior")),
                                        "SUPERIOR",
                                        "INFERIOR"
                                )),
                                "NORMAL"
                        )))
                ),

                new Document("$match", new Document("cantidadPeriodosHistoricos",
                        new Document("$gte", config.getPeriodosMinimosHistoricos()))),

                new Document("$sort", new Document()
                        .append("variacionFueraDelRango", -1)
                        .append("puesto", 1))
        );

        return ejecutarPipelineConRedondeo(collection, pipeline);
    }

    // ===== MÉTODOS AUXILIARES =====

    private Document buildMatchFilter(String periodoActual, String sucursal, Integer negocio,
                                      ConfiguracionAlertas config, boolean excluirActual) {
        Document match = new Document();

        if (excluirActual) {
            match.append("periodoActual", new Document("$ne", periodoActual));
        }

        if (sucursal != null && !sucursal.trim().isEmpty() && !"TODAS".equalsIgnoreCase(sucursal)) {
            match.append("sucursal", new Document("$regex", ".*" + sucursal.trim() + ".*")
                    .append("$options", "i"));
        }

        if (negocio != null && negocio > 0) {
            match.append("negocio", negocio);
        }

        if (config.getConceptosExcluidos() != null && !config.getConceptosExcluidos().isEmpty()) {
            match.append("conceptoDetalle", new Document("$nin", config.getConceptosExcluidos()));
        }

        if (config.getNegociosExcluidos() != null && !config.getNegociosExcluidos().isEmpty()) {
            match.append("negocio", new Document("$nin", config.getNegociosExcluidos()));
        }

        if (config.getPuestosExcluidos() != null && !config.getPuestosExcluidos().isEmpty()) {
            match.append("puesto", new Document("$nin", config.getPuestosExcluidos()));
        }

        return match;
    }

    private String generarClaveEstadistica(Document doc) {
        Document id = (Document) doc.get("_id");
        return String.format("%s|%s|%s|%s|%s",
                trim(id.getString("puesto")),
                trim(id.getString("indicador")),
                id.get("conceptoDetalle"),
                trim(id.getString("sucursal")),
                id.get("negocio"));
    }

    private String generarClaveActual(Document doc) {
        return String.format("%s|%s|%s|%s|%s",
                trim(doc.getString("fcDetalle5")),
                trim(doc.getString("fcDetalle6")),
                doc.get("conceptoDetalle"),
                trim(doc.getString("sucursal")),
                doc.get("negocio"));
    }

    private List<Document> ejecutarPipelineConRedondeo(MongoCollection<Document> collection, List<Document> pipeline) {
        try {
            AggregateIterable<Document> result = collection.aggregate(pipeline);
            List<Document> results = new ArrayList<>();

            for (Document doc : result) {
                redondearDocumento(doc);
                results.add(doc);
            }

            log.info("Pipeline ejecutado exitosamente. Resultados: {}", results.size());
            return results;
        } catch (Exception e) {
            log.error("Error ejecutando pipeline: {}", e.getMessage(), e);
            throw new RuntimeException("Error en agregación MongoDB: " + e.getMessage(), e);
        }
    }

    private void redondearDocumento(Document doc) {
        if (doc == null) return;
        for (String key : doc.keySet()) {
            Object value = doc.get(key);
            if (value instanceof Double) {
                doc.put(key, redondear((Double) value, 2));
            } else if (value instanceof Document) {
                redondearDocumento((Document) value);
            } else if (value instanceof List) {
                redondearLista((List<?>) value);
            }
        }
    }

    private void redondearLista(List<?> lista) {
        if (lista == null) return;
        for (int i = 0; i < lista.size(); i++) {
            Object item = lista.get(i);
            if (item instanceof Document) {
                redondearDocumento((Document) item);
            }
        }
    }

    private Double toDouble(Object obj) {
        if (obj == null) return 0.0;
        if (obj instanceof Double) return (Double) obj;
        if (obj instanceof Integer) return ((Integer) obj).doubleValue();
        if (obj instanceof Long) return ((Long) obj).doubleValue();
        if (obj instanceof String) {
            try {
                return Double.parseDouble((String) obj);
            } catch (NumberFormatException e) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private double redondear(double valor, int decimales) {
        if (Double.isNaN(valor) || Double.isInfinite(valor)) {
            return 0.0;
        }
        double multiplicador = Math.pow(10, decimales);
        return Math.round(valor * multiplicador) / multiplicador;
    }

    private String trim(String str) {
        return str != null ? str.trim() : "";
    }

    /**
     * Clase interna para almacenar estadísticas calculadas
     */
    private static class EstadisticasCalculadas {
        private final double media;
        private final double desviacionEstandar;
        private final int cantidad;

        public EstadisticasCalculadas(double media, double desviacionEstandar, int cantidad) {
            this.media = media;
            this.desviacionEstandar = desviacionEstandar;
            this.cantidad = cantidad;
        }

        public double getMedia() {
            return media;
        }

        public double getDesviacionEstandar() {
            return desviacionEstandar;
        }

        public int getCantidad() {
            return cantidad;
        }
    }
}