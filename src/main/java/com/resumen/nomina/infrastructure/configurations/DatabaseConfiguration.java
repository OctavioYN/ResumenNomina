package com.resumen.nomina.infrastructure.configurations;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.convert.DefaultDbRefResolver;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

@Slf4j
@Configuration

public class DatabaseConfiguration {
    @Value("${spring.data.mongodb.database}")
    private String database;

    @Value("${spring.data.mongodb.parameter}")
    private String parameter;

    @Bean
    public MongoMappingContext mongoMappingContext() {
        MongoMappingContext context = new MongoMappingContext();
        context.setAutoIndexCreation(true);
        return context;
    }

    @Bean
    public MongoTemplate mongoTemplate(MongoMappingContext mongoMappingContext) {
        SystemsManagerConfiguration reader = new SystemsManagerConfiguration();
        JSONObject json = reader.readParameter(parameter);

        String mongoUri = json.getString("documentdb.uri");
        String trustStorePath = json.getString("documentdb.ssl.truststore.path");
        String trustStorePassword = json.getString("documentdb.ssl.truststore.password");

        System.setProperty("javax.net.ssl.trustStore", "./" + trustStorePath);
        System.setProperty("javax.net.ssl.trustStorePassword", trustStorePassword);

        MongoClientSettings settings = MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(mongoUri))
                .applyToSslSettings(builder -> builder.enabled(true).invalidHostNameAllowed(true))
                .build();

        MongoClient mongoClient = MongoClients.create(settings);
        SimpleMongoClientDatabaseFactory factory = new SimpleMongoClientDatabaseFactory(mongoClient, database);

        MappingMongoConverter converter =
                new MappingMongoConverter(new DefaultDbRefResolver(factory), mongoMappingContext);

        return new MongoTemplate(factory, converter);
    }
}
