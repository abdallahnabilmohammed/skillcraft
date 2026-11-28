package com.skillcraft.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI skillCraftOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SkillCraft LMS API")
                        .version("v1")
                        .description("RESTful backend API for the SkillCraft Gamified Learning Management System."));
    }
}
