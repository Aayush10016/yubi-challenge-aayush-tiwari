package io.yubi.service;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Unavailable estimates on abstention are JSON null, never quoted NaN or invalid JSON numbers. */
@Configuration
public class FiniteNumbers {
  @Bean
  public Jackson2ObjectMapperBuilderCustomizer finiteNumberCustomizer() {
    JsonSerializer<Double> serializer =
        new JsonSerializer<>() {
          @Override
          public void serialize(Double value, JsonGenerator generator, SerializerProvider provider)
              throws IOException {
            if (value == null || !Double.isFinite(value)) generator.writeNull();
            else generator.writeNumber(value);
          }
        };
    return builder -> {
      builder.serializerByType(Double.class, serializer);
      builder.serializerByType(double.class, serializer);
    };
  }
}
