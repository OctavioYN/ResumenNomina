package com.resumen.nomina.infrastructure.configurations;

import org.json.JSONObject;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;
import software.amazon.awssdk.regions.Region;
import org.springframework.stereotype.Component;

@Component
public class SystemsManagerConfiguration {

    public JSONObject readParameter(String parameterName) {
        try {
            // Usar región por defecto (detecta automáticamente de credenciales AWS)
            String region = System.getenv("AWS_REGION");
            if (region == null || region.isEmpty()) {
                region = "us-east-1"; // Región por defecto
            }

            System.out.println("📖 Leyendo parámetro SSM: " + parameterName);
            System.out.println("🌍 Usando región AWS: " + region);

            try (SsmClient ssmClient = SsmClient.builder()
                    .region(Region.of(region))
                    .build()) {

                GetParameterRequest request = GetParameterRequest.builder()
                        .name(parameterName)
                        .withDecryption(true)
                        .build();

                GetParameterResponse response = ssmClient.getParameter(request);
                String parameterValue = response.parameter().value();

                System.out.println("✅ Parámetro leído correctamente");

                return new JSONObject(parameterValue);
            }

        } catch (Exception e) {
            System.err.println("❌ Error leyendo SSM Parameter: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("No se pudo leer parámetro: " + parameterName, e);
        }
    }
}