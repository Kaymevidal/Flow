package io.github.kaymevidal.flow;

import java.util.List;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/** Refuses values of the wrong JSON type, which Jackson would otherwise convert: 5 to "5", or "0" to 0. */
@Configuration(proxyBeanMethods = false)
public class JsonConfiguration {

    @Bean
    JsonMapperBuilderCustomizer strictTypes() {
        return mapper -> mapper
                .withCoercionConfig(LogicalType.Textual, text -> List.of(CoercionInputShape.Integer,
                        CoercionInputShape.Float, CoercionInputShape.Boolean)
                        .forEach(shape -> text.setCoercion(shape, CoercionAction.Fail)))
                .withCoercionConfig(LogicalType.Float, number -> List.of(CoercionInputShape.String,
                        CoercionInputShape.EmptyString).forEach(
                                shape -> number.setCoercion(shape, CoercionAction.Fail)));
    }
}
