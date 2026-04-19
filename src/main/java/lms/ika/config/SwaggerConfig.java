package lms.ika.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {
    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("校园信息和知识管理助手 API")
                        .description("校园信息和知识管理助手的RESTful API文档")
                        .version("1.0.0")
                        .license(new License()
                                .name("Apache 2.0")
                                .url("http://springdoc.org")))
                .addSecurityItem(new SecurityRequirement().addList("CookieAuth"))
                .components(new io.swagger.v3.oas.models.Components()
                        .addSecuritySchemes("CookieAuth",
                                new SecurityScheme()
                                        .name("CookieAuth")
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("SESSION_ID")
                                        .description("登录后自动获取SESSION_ID，在此处粘贴即可自动携带")));
    }
}