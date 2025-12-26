package com.resumen.nomina.domain.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.index.Indexed;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

@Setter
@Getter
@Document(collection = "CompensacionesSemana")
public class CompensacionSemanal {

    @Id
    private String _id;

    // Identificadores únicos
    @Indexed(unique = true)
    private String semana; // "2025-34"

    private Integer anio;
    private Integer numeroSemana;

    // Datos de compensación nacional (todos los negocios)
    private Double totalCompensacionNacional;
    private Integer totalRegistros;
    private Integer cantidadNegocios;
    private Integer cantidadPuestos;

    // Comparación con semana anterior
    private String semanaAnterior;
    private Double totalSemanaAnterior;
    private Double diferenciaPesos;
    private Double variacionPorcentual;

    // Estadísticas históricas (para líneas de confianza)
    private Double mediaHistorica;
    private Double desviacionEstandar;
    private Double lineaSuperior1DS;
    private Double lineaInferior1DS;
    private Double lineaSuperior15DS;
    private Double lineaInferior15DS;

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
    private String tipoCalculo;
    private String versionCalculo;
    private Boolean esUltimaSemana; // Flag para identificar la semana más reciente

    // ===== CONSTRUCTORES =====
    public CompensacionSemanal() {
        setFechaCalculo(LocalDateTime.now());
        this.tipoCalculo = "AUTOMATICO";
        this.versionCalculo = "1.0";
        this.esUltimaSemana = false;
    }

    public CompensacionSemanal(String semana, Integer anio, Integer numeroSemana,
                               Double totalCompensacionNacional, Integer totalRegistros,
                               Integer cantidadNegocios, Integer cantidadPuestos, String usuario) {
        this();
        this.semana = semana;
        this.anio = anio;
        this.numeroSemana = numeroSemana;
        this.totalCompensacionNacional = totalCompensacionNacional;
        this.totalRegistros = totalRegistros;
        this.cantidadNegocios = cantidadNegocios;
        this.cantidadPuestos = cantidadPuestos;
        this.usuarioCalculo = usuario;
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
        return "CompensacionSemanal{" +
                "semana='" + semana + '\'' +
                ", totalCompensacionNacional=" + totalCompensacionNacional +
                ", diferenciaPesos=" + diferenciaPesos +
                ", variacionPorcentual=" + variacionPorcentual +
                ", fechaCalculo=" + getFechaCalculo() +
                '}';
    }
}