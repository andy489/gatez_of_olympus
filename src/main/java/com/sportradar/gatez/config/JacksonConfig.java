package com.sportradar.gatez.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> {
            builder.indentOutput(true);
            builder.failOnUnknownProperties(false);
            builder.serializationInclusion(JsonInclude.Include.NON_ABSENT);
        };
    }

    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();

        // BaseDto polymorphism is driven entirely by its @JsonTypeInfo/@JsonSubTypes annotations
        // ("type" discriminator). The former custom BaseDtoDeserializer sniffed fields, covered only
        // five of the nine subtypes, and fell through to a bare BaseDto for the rest; it has been
        // removed (see BaseDtoRoundTripTest, which gates the annotation path for all nine subtypes).
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        mapper.setSerializationInclusion(JsonInclude.Include.NON_ABSENT);
        mapper.findAndRegisterModules();

        return mapper;
    }
}
