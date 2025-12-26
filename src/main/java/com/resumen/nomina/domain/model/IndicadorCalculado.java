package com.resumen.nomina.domain.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

@Setter
@Getter
@Document(collection = "IndicadoresCalculados")
public class IndicadorCalculado {

    @Id
    private String _id;

    // Datos del indicador
    private Integer puesto;
    private String sucursal;
    private String fcDetalle5;
    private String fcDetalle6;
    private Integer negocio;
    private Integer conceptoDetalle;

    // Periodos y valores
    private String periodoAnterior;
    private Double valorAnterior;
    private String periodoActual;
    private Double valorActual;

    // Cálculos
    private Double diferencia;
    private Double variacion;

    // ===== FECHA DE CÁLCULO - SOLUCIÓN PARA SPRING BOOT 2.7.14 =====
    // En MongoDB se guarda como fechaCalculoMs (Long timestamp)
    @Field(name = "fechaCalculoMs")
    private Long fechaCalculoMs;

    // En memoria usamos LocalDateTime, pero NO se persiste en MongoDB
    @Transient
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime fechaCalculo;

    // ===== FIN FECHA DE CÁLCULO =====

    private String usuarioCalculo;
    private String versionCalculo;
    private String tipoCalculo; // "AUTOMATICO", "MANUAL", etc.

    // ===== CONSTRUCTORES =====
    public IndicadorCalculado() {
        setFechaCalculo(LocalDateTime.now());
        this.tipoCalculo = "AUTOMATICO";
        this.versionCalculo = "1.0";
    }

    public IndicadorCalculado(Integer puesto, String sucursal, String fcDetalle5, String fcDetalle6,
                              Integer negocio, Integer conceptoDetalle, String periodoAnterior,
                              Double valorAnterior, String periodoActual, Double valorActual,
                              Double diferencia, Double variacion) {
        this();
        this.puesto = puesto;
        this.sucursal = sucursal;
        this.fcDetalle5 = fcDetalle5;
        this.fcDetalle6 = fcDetalle6;
        this.negocio = negocio;
        this.conceptoDetalle = conceptoDetalle;
        this.periodoAnterior = periodoAnterior;
        this.valorAnterior = valorAnterior;
        this.periodoActual = periodoActual;
        this.valorActual = valorActual;
        this.diferencia = diferencia;
        this.variacion = variacion;
    }

    // ===== MÉTODOS DE CONVERSIÓN =====

    /**
     * Establece LocalDateTime y convierte a timestamp (ms) para MongoDB
     */
    public void setFechaCalculo(LocalDateTime fechaCalculo) {
        this.fechaCalculo = fechaCalculo;
        if (fechaCalculo != null) {
            this.fechaCalculoMs = fechaCalculo
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli();
        } else {
            this.fechaCalculoMs = null;
        }
    }

    /**
     * Obtiene LocalDateTime desde el timestamp almacenado
     */
    public LocalDateTime getFechaCalculo() {
        if (this.fechaCalculo != null) {
            return this.fechaCalculo;
        }
        if (this.fechaCalculoMs != null) {
            this.fechaCalculo = LocalDateTime.ofInstant(
                    new Date(this.fechaCalculoMs).toInstant(),
                    ZoneId.systemDefault()
            );
            return this.fechaCalculo;
        }
        return null;
    }

    @Override
    public String toString() {
        return "IndicadorCalculado{" +
                "puesto=" + puesto +
                ", sucursal='" + sucursal + '\'' +
                ", negocio=" + negocio +
                ", conceptoDetalle=" + conceptoDetalle +
                ", periodoAnterior='" + periodoAnterior + '\'' +
                ", periodoActual='" + periodoActual + '\'' +
                ", diferencia=" + diferencia +
                ", variacion=" + variacion +
                ", fechaCalculo=" + getFechaCalculo() +
                '}';
    }
}