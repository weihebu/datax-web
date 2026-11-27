package com.wugui.datax.admin.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 文档配置
 * Created by jwk on 2019/07/05.
 */
@Configuration
@ConditionalOnWebApplication
public class SwaggerConfig {

    @Bean
    public OpenAPI createRestApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("DataX Web Api Docs")
                        .description("DataX Web Api Docs")
                        .version("4.0.0"));
    }

}
