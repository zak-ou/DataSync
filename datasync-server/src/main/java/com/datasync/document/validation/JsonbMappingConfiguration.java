package com.datasync.document.validation;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hibernate.type.format.jackson.JacksonJsonFormatMapper;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class JsonbMappingConfiguration {
    @Bean
    HibernatePropertiesCustomizer preciseJsonbNumbers(ObjectMapper mapper) {
        var jsonbMapper = mapper.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        return properties -> properties.put("hibernate.type.json_format_mapper", new JacksonJsonFormatMapper(jsonbMapper));
    }
}
